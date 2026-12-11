package billing

import (
	"errors"
	"strings"
	"testing"
)

func TestCalculateInvoice_PerCubicMeterWaterAndServices(t *testing.T) {
	res, err := CalculateInvoice(InvoiceCalculationInput{
		MonthlyRent:          3000000,
		ElectricityOld:       100,
		ElectricityNew:       150,
		ElectricityUnitPrice: 3500,
		WaterBillingMode:     "per_cubic_meter",
		WaterOld:             10,
		WaterNew:             15,
		WaterUnitPrice:       15000,
		Services: []ServiceChargeInput{
			{Name: "Rác", PricingMode: "per_room", Quantity: 1, UnitPrice: 30000},
			{Name: "Gửi xe", PricingMode: "per_quantity", Quantity: 2, UnitPrice: 100000},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}

	// 3,000,000 + 50*3,500 (175,000) + 5*15,000 (75,000) + 30,000 + 200,000 = 3,480,000
	if res.TotalAmount != 3480000 {
		t.Fatalf("expected 3480000, got %d", res.TotalAmount)
	}
	if len(res.Items) != 5 {
		t.Fatalf("expected 5 items, got %d", len(res.Items))
	}
}

func TestCalculateInvoice_FixedWaterAndZeroUsage(t *testing.T) {
	res, err := CalculateInvoice(InvoiceCalculationInput{
		MonthlyRent:          2500000,
		ElectricityOld:       200,
		ElectricityNew:       200,
		ElectricityUnitPrice: 3500,
		WaterBillingMode:     "fixed_per_room",
		WaterUnitPrice:       100000,
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.TotalAmount != 2600000 {
		t.Fatalf("expected 2600000, got %d", res.TotalAmount)
	}
}

func TestCalculateInvoice_InvalidInputs(t *testing.T) {
	_, err := CalculateInvoice(InvoiceCalculationInput{
		MonthlyRent:          -1000,
		ElectricityOld:       10,
		ElectricityNew:       20,
		ElectricityUnitPrice: 3500,
		WaterBillingMode:     "fixed_per_room",
	})
	if !errors.Is(err, ErrNegativePrice) {
		t.Fatalf("expected ErrNegativePrice, got %v", err)
	}

	_, err = CalculateInvoice(InvoiceCalculationInput{
		MonthlyRent:          1000000,
		ElectricityOld:       50,
		ElectricityNew:       40,
		ElectricityUnitPrice: 3500,
		WaterBillingMode:     "fixed_per_room",
	})
	if !errors.Is(err, ErrInvalidMeterValues) {
		t.Fatalf("expected ErrInvalidMeterValues, got %v", err)
	}
}

func TestBuildVietQRPayload(t *testing.T) {
	qr := BuildVietQRPayload("970436", "0123456789", 3480000, "P101 T12")
	if !strings.HasPrefix(qr, "000201010212") {
		t.Fatalf("unexpected VietQR prefix: %s", qr)
	}
	if !strings.Contains(qr, "54073480000") {
		t.Fatalf("expected amount 3480000 in VietQR payload: %s", qr)
	}
	if len(qr) < 20 {
		t.Fatalf("unexpected short payload: %s", qr)
	}
}

func TestCalculateProratedRent(t *testing.T) {
	if got := CalculateProratedRent(3000000, 15, 31, "full_month"); got != 3000000 {
		t.Fatalf("full_month expected 3000000, got %d", got)
	}
	if got := CalculateProratedRent(3000000, 15, 30, "actual_days"); got != 1500000 {
		t.Fatalf("actual_days expected 1500000, got %d", got)
	}
	if got := CalculateProratedRent(3000000, 10, 31, "fixed_30"); got != 1000000 {
		t.Fatalf("fixed_30 expected 1000000, got %d", got)
	}
	if got := CalculateProratedRent(3000000, 31, 31, "actual_days"); got != 3000000 {
		t.Fatalf("full days actual_days expected 3000000, got %d", got)
	}
}
