package main

import "testing"

func TestDefaultsMatchEnvelope(t *testing.T) {
	if DefaultBattles() != 2000 {
		t.Fatalf("battles %d", DefaultBattles())
	}
	if DefaultSustainedEPS() != 2000 {
		t.Fatalf("sustained %d", DefaultSustainedEPS())
	}
	if DefaultBurstEPS() != 5000 {
		t.Fatalf("burst %d", DefaultBurstEPS())
	}
}

func TestValidateFanoutConfig(t *testing.T) {
	if err := ValidateFanoutConfig(2000, 2000, 5000); err != nil {
		t.Fatal(err)
	}
	if err := ValidateFanoutConfig(0, 2000, 5000); err == nil {
		t.Fatal("expected error")
	}
	if err := ValidateFanoutConfig(100, 5000, 2000); err == nil {
		t.Fatal("burst < sustained should fail")
	}
}

func TestIsProductionHost(t *testing.T) {
	if IsProductionHost("localhost") {
		t.Fatal("localhost")
	}
	if !IsProductionHost("api.prod.example") {
		t.Fatal("prod")
	}
}
