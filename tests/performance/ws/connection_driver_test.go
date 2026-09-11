package main

import (
	"encoding/json"
	"testing"
)

func TestIsProductionHost(t *testing.T) {
	cases := []struct {
		host string
		want bool
	}{
		{"localhost", false},
		{"127.0.0.1", false},
		{"api.staging.minduel.example", false},
		{"api.dev.example", false},
		{"api.prod.minduel.example", true},
		{"production.example.com", true},
	}
	for _, tc := range cases {
		if got := IsProductionHost(tc.host); got != tc.want {
			t.Fatalf("host %s: got %v want %v", tc.host, got, tc.want)
		}
	}
}

func TestValidateConnectionsLimit(t *testing.T) {
	if err := ValidateConnectionsLimit(20000); err != nil {
		t.Fatal(err)
	}
	if err := ValidateConnectionsLimit(20001); err == nil {
		t.Fatal("expected error for >20000")
	}
	if err := ValidateConnectionsLimit(0); err == nil {
		t.Fatal("expected error for 0")
	}
}

func TestBuildAckAndHeartbeatEnvelope(t *testing.T) {
	ack := BuildAckForTest("00000000-0000-4000-8000-0000000000b1", 5, 4)
	if ack.Type != "ACK" {
		t.Fatalf("type %s", ack.Type)
	}
	if ack.ExpectedSequence != 5 {
		t.Fatalf("expectedSequence %d", ack.ExpectedSequence)
	}
	if ack.SchemaVersion != schemaVersion {
		t.Fatalf("schema %s", ack.SchemaVersion)
	}
	raw, err := json.Marshal(ack)
	if err != nil {
		t.Fatal(err)
	}
	var m map[string]any
	if err := json.Unmarshal(raw, &m); err != nil {
		t.Fatal(err)
	}
	if m["type"] != "ACK" {
		t.Fatalf("json type %v", m["type"])
	}

	hb := BuildHeartbeatForTest("00000000-0000-4000-8000-0000000000b1", 0, 0, "RECONNECTING")
	if hb.Type != "HEARTBEAT" {
		t.Fatalf("hb type %s", hb.Type)
	}
	if hb.Payload["clientState"] != "RECONNECTING" {
		t.Fatalf("state %v", hb.Payload["clientState"])
	}
}

func TestLoadTokensEnvMissingFallsBackSynthetic(t *testing.T) {
	tokens, err := loadTokens("env:MINDUEL_WS_TOKEN_UNSET_FOR_TEST_XYZ", 3)
	if err != nil {
		t.Fatal(err)
	}
	if len(tokens) != 3 {
		t.Fatalf("len %d", len(tokens))
	}
	for _, tok := range tokens {
		if len(tok) < 8 || tok[:3] != "syn" {
			t.Fatalf("expected synthetic token, got %q", tok)
		}
	}
}
