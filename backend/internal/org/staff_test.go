package org

import "testing"

func TestValidatePermissions_FiltersAndDeduplicates(t *testing.T) {
	perms := ValidatePermissions([]string{"meter", "unknown_admin", "payment", "meter", " room "})
	if len(perms) != 3 {
		t.Fatalf("expected 3 valid permissions, got %v", perms)
	}
	if perms[0] != "meter" || perms[1] != "payment" || perms[2] != "room" {
		t.Fatalf("unexpected permissions: %v", perms)
	}
}
