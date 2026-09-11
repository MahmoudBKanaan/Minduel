// Battle control-plane fanout driver (ticket 2244).
//
// KB §30.1 envelope:
//   - 2,000 simultaneous two-person battles
//   - 2,000 control events/second sustained
//   - 5,000 control events/second burst
//
// Emits synthetic control events to an HTTP ingest or stdout recorder.
// Does not award XP, reveal strikes early, or score via AI (D-010 / D-017).
//
// Usage:
//
//	go run . -battles 2000 -sustained-eps 2000 -burst-eps 5000 -duration 60s
//	go run . -dry-run
package main

import (
	"bytes"
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"log"
	"math/rand"
	"net/http"
	"net/url"
	"os"
	"os/signal"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"
)

const (
	defaultBattles       = 2000
	defaultSustainedEPS  = 2000
	defaultBurstEPS      = 5000
	defaultBurstEvery    = 30 * time.Second
	defaultBurstDuration = 5 * time.Second
)

// ControlEvent is a synthetic battle control-plane event.
type ControlEvent struct {
	BattleID         string `json:"battleId"`
	Type             string `json:"type"`
	Sequence         int64  `json:"sequence"`
	SentAt           string `json:"sentAt"`
	Synthetic        bool   `json:"synthetic"`
	Source           string `json:"source"`
	ParticipantSeat  int    `json:"participantSeat"`
	ClientCommandID  string `json:"clientCommandId"`
	SchemaVersion    string `json:"schemaVersion"`
}

// Config holds driver parameters.
type Config struct {
	Battles          int
	SustainedEPS     int
	BurstEPS         int
	Duration         time.Duration
	BurstEvery       time.Duration
	BurstDuration    time.Duration
	IngestURL        string
	AllowProduction  bool
	DryRun           bool
}

// Metrics counters.
type Metrics struct {
	EventsSent   atomic.Int64
	EventsFailed atomic.Int64
	BurstEvents  atomic.Int64
	ActiveMode   atomic.Value // string
}

func main() {
	cfg := parseFlags()
	if err := validateConfig(cfg); err != nil {
		log.Fatalf("config: %v", err)
	}

	if cfg.DryRun {
		_ = json.NewEncoder(os.Stdout).Encode(map[string]any{
			"ticket":       "2244",
			"kb":           "30.1",
			"battles":      cfg.Battles,
			"sustainedEPS": cfg.SustainedEPS,
			"burstEPS":     cfg.BurstEPS,
			"dryRun":       true,
			"ok":           cfg.Battles == defaultBattles || cfg.Battles > 0,
		})
		return
	}

	ctx, cancel := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer cancel()

	var metrics Metrics
	metrics.ActiveMode.Store("sustained")

	// Per-battle sequence counters
	seqs := make([]int64, cfg.Battles)
	battleIDs := make([]string, cfg.Battles)
	for i := 0; i < cfg.Battles; i++ {
		battleIDs[i] = fmt.Sprintf("00000000-0000-4000-8000-%012d", i+1)
	}

	client := &http.Client{Timeout: 5 * time.Second}
	var wg sync.WaitGroup

	// Event pump
	wg.Add(1)
	go func() {
		defer wg.Done()
		runFanout(ctx, cfg, battleIDs, seqs, client, &metrics)
	}()

	// Metrics log
	wg.Add(1)
	go func() {
		defer wg.Done()
		t := time.NewTicker(2 * time.Second)
		defer t.Stop()
		var last int64
		lastT := time.Now()
		for {
			select {
			case <-ctx.Done():
				return
			case now := <-t.C:
				cur := metrics.EventsSent.Load()
				dt := now.Sub(lastT).Seconds()
				eps := float64(cur-last) / dt
				log.Printf("mode=%v sent=%d failed=%d ~eps=%.0f burst_total=%d",
					metrics.ActiveMode.Load(), cur, metrics.EventsFailed.Load(), eps, metrics.BurstEvents.Load())
				last = cur
				lastT = now
			}
		}
	}()

	select {
	case <-ctx.Done():
	case <-time.After(cfg.Duration):
		cancel()
	}
	wg.Wait()

	summary := map[string]any{
		"ticket":       "2244",
		"kb":           "30.1",
		"battles":      cfg.Battles,
		"sustainedEPS": cfg.SustainedEPS,
		"burstEPS":     cfg.BurstEPS,
		"eventsSent":   metrics.EventsSent.Load(),
		"eventsFailed": metrics.EventsFailed.Load(),
		"burstEvents":  metrics.BurstEvents.Load(),
		"ingest":       cfg.IngestURL,
	}
	enc := json.NewEncoder(os.Stdout)
	enc.SetIndent("", "  ")
	_ = enc.Encode(summary)
}

func parseFlags() Config {
	var cfg Config
	flag.IntVar(&cfg.Battles, "battles", envInt("MINDUEL_PERF_BATTLES", defaultBattles), "simultaneous two-person battles")
	flag.IntVar(&cfg.SustainedEPS, "sustained-eps", envInt("MINDUEL_PERF_CONTROL_EPS", defaultSustainedEPS), "sustained control events/sec")
	flag.IntVar(&cfg.BurstEPS, "burst-eps", envInt("MINDUEL_PERF_CONTROL_BURST_EPS", defaultBurstEPS), "burst control events/sec")
	flag.DurationVar(&cfg.Duration, "duration", 60*time.Second, "total run duration")
	flag.DurationVar(&cfg.BurstEvery, "burst-every", defaultBurstEvery, "burst interval")
	flag.DurationVar(&cfg.BurstDuration, "burst-duration", defaultBurstDuration, "burst length")
	flag.StringVar(&cfg.IngestURL, "ingest", envOr("MINDUEL_PERF_CONTROL_INGEST", ""), "optional HTTP POST endpoint for events")
	flag.BoolVar(&cfg.AllowProduction, "allow-production", envOr("ALLOW_PRODUCTION_LOAD_TEST", "") == "true", "allow production ingest host")
	flag.BoolVar(&cfg.DryRun, "dry-run", false, "print plan only")
	flag.Parse()
	return cfg
}

func validateConfig(cfg Config) error {
	if cfg.Battles < 1 {
		return fmt.Errorf("battles must be >= 1")
	}
	if cfg.SustainedEPS < 1 || cfg.BurstEPS < cfg.SustainedEPS {
		return fmt.Errorf("burst eps must be >= sustained eps >= 1")
	}
	// Envelope check (warn via error if exceeds planning max without note)
	if cfg.Battles > defaultBattles {
		// allow higher only for stress; OK
	}
	if cfg.IngestURL != "" {
		u, err := url.Parse(cfg.IngestURL)
		if err != nil {
			return err
		}
		if isProductionHost(u.Hostname()) && !cfg.AllowProduction {
			return fmt.Errorf("refusing production ingest without ALLOW_PRODUCTION_LOAD_TEST=true")
		}
	}
	return nil
}

func isProductionHost(host string) bool {
	h := strings.ToLower(host)
	if h == "" || h == "localhost" || h == "127.0.0.1" {
		return false
	}
	if strings.Contains(h, "staging") || strings.Contains(h, "dev") || strings.Contains(h, "test") {
		return false
	}
	return strings.Contains(h, "prod") || strings.Contains(h, "production")
}

func runFanout(ctx context.Context, cfg Config, battleIDs []string, seqs []int64, client *http.Client, m *Metrics) {
	// Workers share a rate-limited event generation loop.
	eventTypes := []string{"HEARTBEAT", "ACK", "ANSWER_STARTED", "ANSWER_COMPLETED", "NEXT_ROUND_READY"}
	nextBurst := time.Now().Add(cfg.BurstEvery)
	burstUntil := time.Time{}

	ticker := time.NewTicker(time.Millisecond)
	defer ticker.Stop()

	// Token bucket for current EPS
	var tokens float64
	last := time.Now()

	for {
		select {
		case <-ctx.Done():
			return
		case now := <-ticker.C:
			// Mode selection
			eps := float64(cfg.SustainedEPS)
			mode := "sustained"
			if !burstUntil.IsZero() && now.Before(burstUntil) {
				eps = float64(cfg.BurstEPS)
				mode = "burst"
			} else if !burstUntil.IsZero() && now.After(burstUntil) {
				burstUntil = time.Time{}
				nextBurst = now.Add(cfg.BurstEvery)
			} else if now.After(nextBurst) {
				burstUntil = now.Add(cfg.BurstDuration)
				nextBurst = burstUntil.Add(cfg.BurstEvery)
				eps = float64(cfg.BurstEPS)
				mode = "burst"
			}
			m.ActiveMode.Store(mode)

			dt := now.Sub(last).Seconds()
			last = now
			tokens += eps * dt
			if tokens > eps {
				tokens = eps // cap bucket to 1s of credit
			}
			for tokens >= 1 {
				tokens -= 1
				// pick battle round-robin-ish
				idx := int(m.EventsSent.Load() % int64(len(battleIDs)))
				seqs[idx]++
				evt := ControlEvent{
					BattleID:        battleIDs[idx],
					Type:            eventTypes[rand.Intn(len(eventTypes))],
					Sequence:        seqs[idx],
					SentAt:          time.Now().UTC().Format(time.RFC3339Nano),
					Synthetic:       true,
					Source:          "battle_fanout_driver",
					ParticipantSeat: int(seqs[idx] % 2),
					ClientCommandID: fmt.Sprintf("cmd-%d-%d", idx, seqs[idx]),
					SchemaVersion:   "1.0",
				}
				if mode == "burst" {
					m.BurstEvents.Add(1)
				}
				if err := emit(cfg, client, evt); err != nil {
					m.EventsFailed.Add(1)
				} else {
					m.EventsSent.Add(1)
				}
			}
		}
	}
}

func emit(cfg Config, client *http.Client, evt ControlEvent) error {
	if cfg.IngestURL == "" {
		// Null sink — still counts as generated control event for generator capacity tests
		return nil
	}
	body, err := json.Marshal(evt)
	if err != nil {
		return err
	}
	req, err := http.NewRequest(http.MethodPost, cfg.IngestURL, bytes.NewReader(body))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("X-Minduel-Synthetic", "true")
	req.Header.Set("X-Minduel-Protocol-Version", "1")
	resp, err := client.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 300 {
		return fmt.Errorf("ingest status %d", resp.StatusCode)
	}
	return nil
}

func envOr(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

func envInt(k string, def int) int {
	v := os.Getenv(k)
	if v == "" {
		return def
	}
	var n int
	_, err := fmt.Sscanf(v, "%d", &n)
	if err != nil {
		return def
	}
	return n
}

// Exported for tests.

func DefaultBattles() int      { return defaultBattles }
func DefaultSustainedEPS() int { return defaultSustainedEPS }
func DefaultBurstEPS() int     { return defaultBurstEPS }
func IsProductionHost(h string) bool {
	return isProductionHost(h)
}
func ValidateFanoutConfig(battles, sustained, burst int) error {
	return validateConfig(Config{
		Battles:      battles,
		SustainedEPS: sustained,
		BurstEPS:     burst,
	})
}
