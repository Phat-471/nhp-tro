package tenant

import "testing"

func TestCalculateCheckoutNetRefund(t *testing.T) {
	// Deposit 3,000,000 - Unpaid 1,500,000 - Damage 200,000 = Refund 1,300,000
	if got := CalculateCheckoutNetRefund(3000000, 1500000, 200000); got != 1300000 {
		t.Fatalf("expected 1300000, got %d", got)
	}
	// Deposit 2,000,000 - Unpaid 4,500,000 - Damage 100,000 = Owed -2,600,000
	if got := CalculateCheckoutNetRefund(2000000, 4500000, 100000); got != -2600000 {
		t.Fatalf("expected -2600000, got %d", got)
	}
}
