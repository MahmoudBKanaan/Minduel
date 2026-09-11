// Package main is a dedicated WebSocket load client for Minduel (ticket 2241).
//
// Target envelope (KB §30.1): up to 20,000 concurrent authenticated application
// WebSocket connections with sequence ACKs, slow-consumer simulation and
// reconnect replay.
//
// Safety:
//   - Synthetic tokens from env only
//   - Refuses production hosts unless ALLOW_PRODUCTION_LOAD_TEST=true
//   - Does not upload audio or peer-score spam
//
// Usage:
//
//	go run . -url wss://api.staging.example/ws -connections 20000 -token-file tokens.txt
//	go run . -url ws://localhost:9000/ws -connections 100 -token env:MINDUEL_WS_TOKEN
package main

import (
	"bufio"
	"context"
	"crypto/tls"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"log"
	"math/rand"
	"net/http"
	"net/url"
	"os"
	"os/signal"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"

	"github.com/gorilla/websocket"
)

const (
	defaultProtocolVersion = "1"
	schemaVersion          = "1.0"
	maxDefaultConnections  = 20000
)

// ClientCommand is the Minduel WS command envelope (contracts/websocket).
type ClientCommand struct {
	SchemaVersion     string         `json:"schemaVersion"`
	ClientCommandID   string         `json:"clientCommandId"`
	Type              string         `json:"type"`
	BattleID          string         `json:"battleId"`
	ExpectedSequence  int64          `json:"expectedSequence"`
	SentAt            string         `json:"sentAt"`
	Payload           map[string]any `json:"payload"`
}

// ServerEvent is a minimal parse of server event frames.
type ServerEvent struct {
	Sequence int64          `json:"sequence"`
	Type     string         `json:"type"`
	Payload  map[string]any `json:"payload"`
}

// Config holds driver parameters.
type Config struct {
	URL                  string
	Connections          int
	TokenSource          string
	ProtocolVersion      string
	BattleID             string
	Duration             time.Duration
	Ramp                 time.Duration
	HeartbeatEvery       time.Duration
	SlowConsumerRatio    float64
	SlowConsumerDelay    time.Duration
	ReconnectRatio       float64
	ReadLimitBytes       int64
	InsecureSkipVerify   bool
	AllowProduction      bool
	MaxReconnectAttempts int
}

// Metrics are process-wide counters.
type Metrics struct {
	Connected       atomic.Int64
	ConnectFailed   atomic.Int64
	MessagesIn      atomic.Int64
	AcksSent        atomic.Int64
	HeartbeatsSent  atomic.Int64
	Reconnects      atomic.Int64
	ReplayRequests  atomic.Int64
	SlowConsumers   atomic.Int64
	Errors          atomic.Int64
	ClosedClean     atomic.Int64
}

func main() {
	cfg := parseFlags()
	if err := validateConfig(cfg); err != nil {
		log.Fatalf("config: %v", err)
	}

	tokens, err := loadTokens(cfg.TokenSource, cfg.Connections)
	if err != nil {
		log.Fatalf("tokens: %v", err)
	}

	ctx, cancel := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer cancel()

	var metrics Metrics
	var wg sync.WaitGroup

	// Stagger dials over ramp duration.
	perDial := cfg.Ramp / time.Duration(max(1, cfg.Connections))
	start := time.Now()

	for i := 0; i < cfg.Connections; i++ {
		wg.Add(1)
		token := tokens[i%len(tokens)]
		slow := rand.Float64() < cfg.SlowConsumerRatio
		reconnect := rand.Float64() < cfg.ReconnectRatio
		go func(id int, tok string, slowConsumer, doReconnect bool) {
			defer wg.Done()
			// Ramp delay
			delay := time.Duration(id) * perDial
			select {
			case <-ctx.Done():
				return
			case <-time.After(delay):
			}
			runConnection(ctx, cfg, id, tok, slowConsumer, doReconnect, &metrics)
		}(i, token, slow, reconnect)
	}

	// Metrics ticker
	done := make(chan struct{})
	go func() {
		t := time.NewTicker(5 * time.Second)
		defer t.Stop()
		for {
			select {
			case <-done:
				return
			case <-t.C:
				log.Printf("metrics connected=%d failed=%d in=%d acks=%d hb=%d reconnects=%d slow=%d err=%d",
					metrics.Connected.Load(),
					metrics.ConnectFailed.Load(),
					metrics.MessagesIn.Load(),
					metrics.AcksSent.Load(),
					metrics.HeartbeatsSent.Load(),
					metrics.Reconnects.Load(),
					metrics.SlowConsumers.Load(),
					metrics.Errors.Load(),
				)
			}
		}
	}()

	// Wait duration or signal
	select {
	case <-ctx.Done():
	case <-time.After(cfg.Duration):
		cancel()
	}
	wg.Wait()
	close(done)

	elapsed := time.Since(start)
	summary := map[string]any{
		"ticket":            "2241",
		"kb":                "30.1",
		"targetConnections": cfg.Connections,
		"elapsedSec":        elapsed.Seconds(),
		"connectedPeakHint": metrics.Connected.Load(),
		"connectFailed":     metrics.ConnectFailed.Load(),
		"messagesIn":        metrics.MessagesIn.Load(),
		"acksSent":          metrics.AcksSent.Load(),
		"heartbeatsSent":    metrics.HeartbeatsSent.Load(),
		"reconnects":        metrics.Reconnects.Load(),
		"replayRequests":    metrics.ReplayRequests.Load(),
		"slowConsumers":     metrics.SlowConsumers.Load(),
		"errors":            metrics.Errors.Load(),
		"closedClean":       metrics.ClosedClean.Load(),
		"urlHost":           hostOf(cfg.URL),
	}
	enc := json.NewEncoder(os.Stdout)
	enc.SetIndent("", "  ")
	_ = enc.Encode(summary)

	if metrics.ConnectFailed.Load() > int64(cfg.Connections)/2 {
		os.Exit(2)
	}
}

func parseFlags() Config {
	var cfg Config
	flag.StringVar(&cfg.URL, "url", envOr("MINDUEL_WS_BASE_URL", "ws://127.0.0.1:9000/ws"), "WebSocket base URL")
	flag.IntVar(&cfg.Connections, "connections", 100, "concurrent connections (envelope up to 20000)")
	flag.StringVar(&cfg.TokenSource, "token-file", envOr("MINDUEL_WS_TOKEN_FILE", "env:MINDUEL_WS_TOKEN"), "token file path or env:VAR")
	flag.StringVar(&cfg.ProtocolVersion, "protocol", envOr("MINDUEL_PROTOCOL_VERSION", defaultProtocolVersion), "protocol version header")
	flag.StringVar(&cfg.BattleID, "battle-id", envOr("MINDUEL_PERF_BATTLE_ID", "00000000-0000-4000-8000-0000000000b1"), "battle id for command envelope")
	flag.DurationVar(&cfg.Duration, "duration", 2*time.Minute, "hold duration after ramp")
	flag.DurationVar(&cfg.Ramp, "ramp", 30*time.Second, "connection ramp duration")
	flag.DurationVar(&cfg.HeartbeatEvery, "heartbeat", 15*time.Second, "heartbeat interval")
	flag.Float64Var(&cfg.SlowConsumerRatio, "slow-ratio", 0.05, "fraction of slow consumers")
	flag.DurationVar(&cfg.SlowConsumerDelay, "slow-delay", 250*time.Millisecond, "per-message delay for slow consumers")
	flag.Float64Var(&cfg.ReconnectRatio, "reconnect-ratio", 0.1, "fraction that force reconnect+replay once")
	flag.Int64Var(&cfg.ReadLimitBytes, "read-limit", 1<<20, "max frame size")
	flag.BoolVar(&cfg.InsecureSkipVerify, "insecure", false, "skip TLS verify (local only)")
	flag.BoolVar(&cfg.AllowProduction, "allow-production", envOr("ALLOW_PRODUCTION_LOAD_TEST", "") == "true", "allow production hosts")
	flag.IntVar(&cfg.MaxReconnectAttempts, "max-reconnect", 3, "reconnect attempts")
	flag.Parse()
	return cfg
}

func validateConfig(cfg Config) error {
	if cfg.Connections < 1 {
		return errors.New("connections must be >= 1")
	}
	if cfg.Connections > maxDefaultConnections {
		return fmt.Errorf("connections %d exceeds launch envelope %d (raise only with capacity ADR)", cfg.Connections, maxDefaultConnections)
	}
	u, err := url.Parse(cfg.URL)
	if err != nil {
		return err
	}
	if u.Scheme != "ws" && u.Scheme != "wss" {
		return fmt.Errorf("url scheme must be ws or wss")
	}
	if isProductionHost(u.Hostname()) && !cfg.AllowProduction {
		return errors.New("refusing production WebSocket target without ALLOW_PRODUCTION_LOAD_TEST=true")
	}
	if cfg.SlowConsumerRatio < 0 || cfg.SlowConsumerRatio > 1 {
		return errors.New("slow-ratio must be in [0,1]")
	}
	return nil
}

func isProductionHost(host string) bool {
	h := strings.ToLower(host)
	if h == "localhost" || h == "127.0.0.1" || strings.HasSuffix(h, ".local") {
		return false
	}
	if strings.Contains(h, "staging") || strings.Contains(h, "dev") || strings.Contains(h, "test") || strings.Contains(h, "sandbox") {
		return false
	}
	if strings.Contains(h, "prod") || strings.Contains(h, "production") {
		return true
	}
	return false
}

func loadTokens(source string, n int) ([]string, error) {
	if strings.HasPrefix(source, "env:") {
		key := strings.TrimPrefix(source, "env:")
		v := strings.TrimSpace(os.Getenv(key))
		if v == "" {
			// Dev fallback: synthetic opaque tokens (not JWTs) for structural local runs.
			out := make([]string, n)
			for i := 0; i < n; i++ {
				out[i] = fmt.Sprintf("syn.test.ws.token.%d", i)
			}
			return out, nil
		}
		// Comma-separated or single token reused
		parts := strings.Split(v, ",")
		if len(parts) == 1 {
			out := make([]string, n)
			for i := 0; i < n; i++ {
				out[i] = parts[0]
			}
			return out, nil
		}
		return parts, nil
	}
	f, err := os.Open(source)
	if err != nil {
		// Fallback synthetic when file missing in unit/dev
		if os.IsNotExist(err) {
			out := make([]string, n)
			for i := 0; i < n; i++ {
				out[i] = fmt.Sprintf("syn.test.ws.token.%d", i)
			}
			return out, nil
		}
		return nil, err
	}
	defer f.Close()
	var tokens []string
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		line := strings.TrimSpace(sc.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		tokens = append(tokens, line)
	}
	if err := sc.Err(); err != nil {
		return nil, err
	}
	if len(tokens) == 0 {
		return nil, errors.New("token file empty")
	}
	return tokens, nil
}

func runConnection(ctx context.Context, cfg Config, id int, token string, slow, doReconnect bool, m *Metrics) {
	if slow {
		m.SlowConsumers.Add(1)
	}
	lastSeq, err := sessionLoop(ctx, cfg, id, token, slow, 0, m)
	if err != nil && !errors.Is(err, context.Canceled) {
		m.Errors.Add(1)
	}
	if !doReconnect || ctx.Err() != nil {
		return
	}
	// Reconnect with sequence replay (afterSequence = lastSeq)
	for attempt := 1; attempt <= cfg.MaxReconnectAttempts; attempt++ {
		if ctx.Err() != nil {
			return
		}
		m.Reconnects.Add(1)
		m.ReplayRequests.Add(1)
		_, err = sessionLoop(ctx, cfg, id, token, slow, lastSeq, m)
		if err == nil || errors.Is(err, context.Canceled) {
			return
		}
		m.Errors.Add(1)
		time.Sleep(time.Duration(attempt) * 200 * time.Millisecond)
	}
}

func sessionLoop(ctx context.Context, cfg Config, id int, token string, slow bool, afterSequence int64, m *Metrics) (int64, error) {
	dialer := websocket.Dialer{
		Proxy:            http.ProxyFromEnvironment,
		HandshakeTimeout: 15 * time.Second,
		TLSClientConfig:  &tls.Config{InsecureSkipVerify: cfg.InsecureSkipVerify}, //nolint:gosec // local/dev opt-in only
	}

	u, err := url.Parse(cfg.URL)
	if err != nil {
		m.ConnectFailed.Add(1)
		return afterSequence, err
	}
	q := u.Query()
	if afterSequence > 0 {
		q.Set("afterSequence", strconv.FormatInt(afterSequence, 10))
		q.Set("replay", "true")
	}
	q.Set("protocol", cfg.ProtocolVersion)
	u.RawQuery = q.Encode()

	hdr := http.Header{}
	hdr.Set("Authorization", "Bearer "+token)
	hdr.Set("X-Minduel-Protocol-Version", cfg.ProtocolVersion)
	hdr.Set("X-Correlation-Id", fmt.Sprintf("perf-ws-%d-%d", id, time.Now().UnixNano()))
	if afterSequence > 0 {
		hdr.Set("X-Minduel-After-Sequence", strconv.FormatInt(afterSequence, 10))
	}

	conn, resp, err := dialer.DialContext(ctx, u.String(), hdr)
	if err != nil {
		m.ConnectFailed.Add(1)
		if resp != nil {
			_ = resp.Body.Close()
		}
		return afterSequence, err
	}
	defer conn.Close()
	m.Connected.Add(1)
	defer m.Connected.Add(-1)

	conn.SetReadLimit(cfg.ReadLimitBytes)
	_ = conn.SetReadDeadline(time.Now().Add(60 * time.Second))
	conn.SetPongHandler(func(string) error {
		_ = conn.SetReadDeadline(time.Now().Add(60 * time.Second))
		return nil
	})

	var expectedSeq int64 = afterSequence
	var lastReceived int64 = afterSequence
	var mu sync.Mutex

	// Reader
	readErr := make(chan error, 1)
	go func() {
		for {
			_, data, err := conn.ReadMessage()
			if err != nil {
				readErr <- err
				return
			}
			m.MessagesIn.Add(1)
			if slow && cfg.SlowConsumerDelay > 0 {
				time.Sleep(cfg.SlowConsumerDelay)
			}
			var evt ServerEvent
			if json.Unmarshal(data, &evt) == nil && evt.Sequence >= 0 {
				mu.Lock()
				if evt.Sequence > lastReceived {
					lastReceived = evt.Sequence
				}
				if evt.Sequence > expectedSeq {
					expectedSeq = evt.Sequence
				}
				ack := buildAck(cfg.BattleID, expectedSeq, lastReceived)
				mu.Unlock()
				if err := conn.WriteJSON(ack); err != nil {
					readErr <- err
					return
				}
				m.AcksSent.Add(1)
			}
			_ = conn.SetReadDeadline(time.Now().Add(60 * time.Second))
		}
	}()

	// Initial heartbeat + optional replay notice
	mu.Lock()
	hb := buildHeartbeat(cfg.BattleID, expectedSeq, lastReceived, reconnecting(afterSequence))
	mu.Unlock()
	if err := conn.WriteJSON(hb); err != nil {
		return lastReceived, err
	}
	m.HeartbeatsSent.Add(1)

	ticker := time.NewTicker(cfg.HeartbeatEvery)
	defer ticker.Stop()

	for {
		select {
		case <-ctx.Done():
			_ = conn.WriteMessage(websocket.CloseMessage, websocket.FormatCloseMessage(websocket.CloseNormalClosure, "done"))
			m.ClosedClean.Add(1)
			return lastReceived, context.Canceled
		case err := <-readErr:
			return lastReceived, err
		case <-ticker.C:
			mu.Lock()
			cmd := buildHeartbeat(cfg.BattleID, expectedSeq, lastReceived, "ACTIVE")
			mu.Unlock()
			if err := conn.WriteJSON(cmd); err != nil {
				return lastReceived, err
			}
			m.HeartbeatsSent.Add(1)
		}
	}
}

func reconnecting(after int64) string {
	if after > 0 {
		return "RECONNECTING"
	}
	return "ACTIVE"
}

func buildHeartbeat(battleID string, expected, last int64, state string) ClientCommand {
	return ClientCommand{
		SchemaVersion:    schemaVersion,
		ClientCommandID:  newUUID(),
		Type:             "HEARTBEAT",
		BattleID:         battleID,
		ExpectedSequence: expected,
		SentAt:           time.Now().UTC().Format(time.RFC3339Nano),
		Payload: map[string]any{
			"lastReceivedSequence": last,
			"clientState":          state,
		},
	}
}

func buildAck(battleID string, expected, ackSeq int64) ClientCommand {
	return ClientCommand{
		SchemaVersion:    schemaVersion,
		ClientCommandID:  newUUID(),
		Type:             "ACK",
		BattleID:         battleID,
		ExpectedSequence: expected,
		SentAt:           time.Now().UTC().Format(time.RFC3339Nano),
		Payload: map[string]any{
			"acknowledgedSequence": ackSeq,
		},
	}
}

func newUUID() string {
	// Simple RFC4122-ish random UUID without external deps.
	var b [16]byte
	_, _ = rand.Read(b[:])
	b[6] = (b[6] & 0x0f) | 0x40
	b[8] = (b[8] & 0x3f) | 0x80
	return fmt.Sprintf("%x-%x-%x-%x-%x", b[0:4], b[4:6], b[6:8], b[8:10], b[10:16])
}

func envOr(key, def string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return def
}

func hostOf(raw string) string {
	u, err := url.Parse(raw)
	if err != nil {
		return ""
	}
	return u.Hostname()
}

func max(a, b int) int {
	if a > b {
		return a
	}
	return b
}

// Exported helpers for unit tests in the same package (via _test.go).

// IsProductionHost exported for tests.
func IsProductionHost(host string) bool { return isProductionHost(host) }

// BuildAckForTest exported for tests.
func BuildAckForTest(battleID string, expected, ackSeq int64) ClientCommand {
	return buildAck(battleID, expected, ackSeq)
}

// BuildHeartbeatForTest exported for tests.
func BuildHeartbeatForTest(battleID string, expected, last int64, state string) ClientCommand {
	return buildHeartbeat(battleID, expected, last, state)
}

// ValidateConnectionsLimit ensures envelope cap.
func ValidateConnectionsLimit(n int) error {
	if n < 1 || n > maxDefaultConnections {
		return fmt.Errorf("connections out of range 1..%d", maxDefaultConnections)
	}
	return nil
}
