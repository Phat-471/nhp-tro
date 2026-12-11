package billing

import (
	"errors"
	"fmt"
	"strings"
)

var (
	ErrNegativePrice      = errors.New("đơn giá hoặc số lượng không được âm")
	ErrInvalidMeterValues = errors.New("chỉ số mới phải lớn hơn hoặc bằng chỉ số cũ")
	ErrInvalidWaterMode   = errors.New("chế độ tính nước không hợp lệ")
)

type ServiceChargeInput struct {
	Name        string
	PricingMode string // per_room | per_person | per_quantity
	Quantity    int
	UnitPrice   int64
}

type InvoiceCalculationInput struct {
	MonthlyRent          int64
	ElectricityOld       int
	ElectricityNew       int
	ElectricityUnitPrice int64
	WaterBillingMode     string // fixed_per_room | per_cubic_meter
	WaterOld             int
	WaterNew             int
	WaterUnitPrice       int64
	Services             []ServiceChargeInput
}

type CalculatedItem struct {
	ItemType  string
	Name      string
	Quantity  int
	UnitPrice int64
	Amount    int64
}

type InvoiceCalculationResult struct {
	Items       []CalculatedItem
	TotalAmount int64
}

// CalculateInvoice computes line items and total VND using integer arithmetic.
func CalculateInvoice(in InvoiceCalculationInput) (InvoiceCalculationResult, error) {
	if in.MonthlyRent < 0 || in.ElectricityUnitPrice < 0 || in.WaterUnitPrice < 0 {
		return InvoiceCalculationResult{}, ErrNegativePrice
	}
	if in.ElectricityOld < 0 || in.ElectricityNew < in.ElectricityOld {
		return InvoiceCalculationResult{}, ErrInvalidMeterValues
	}
	if in.WaterBillingMode != "fixed_per_room" && in.WaterBillingMode != "per_cubic_meter" {
		return InvoiceCalculationResult{}, ErrInvalidWaterMode
	}
	if in.WaterBillingMode == "per_cubic_meter" && (in.WaterOld < 0 || in.WaterNew < in.WaterOld) {
		return InvoiceCalculationResult{}, ErrInvalidMeterValues
	}

	items := make([]CalculatedItem, 0, 3+len(in.Services))
	var total int64

	// 1. Rent
	items = append(items, CalculatedItem{
		ItemType:  "rent",
		Name:      "Tiền phòng",
		Quantity:  1,
		UnitPrice: in.MonthlyRent,
		Amount:    in.MonthlyRent,
	})
	total += in.MonthlyRent

	// 2. Electricity
	elecUsage := in.ElectricityNew - in.ElectricityOld
	elecAmount := int64(elecUsage) * in.ElectricityUnitPrice
	items = append(items, CalculatedItem{
		ItemType:  "electricity",
		Name:      fmt.Sprintf("Tiền điện (%d - %d)", in.ElectricityOld, in.ElectricityNew),
		Quantity:  elecUsage,
		UnitPrice: in.ElectricityUnitPrice,
		Amount:    elecAmount,
	})
	total += elecAmount

	// 3. Water
	if in.WaterBillingMode == "fixed_per_room" {
		items = append(items, CalculatedItem{
			ItemType:  "water",
			Name:      "Tiền nước (cố định phòng)",
			Quantity:  1,
			UnitPrice: in.WaterUnitPrice,
			Amount:    in.WaterUnitPrice,
		})
		total += in.WaterUnitPrice
	} else {
		waterUsage := in.WaterNew - in.WaterOld
		waterAmount := int64(waterUsage) * in.WaterUnitPrice
		items = append(items, CalculatedItem{
			ItemType:  "water",
			Name:      fmt.Sprintf("Tiền nước (%d - %d)", in.WaterOld, in.WaterNew),
			Quantity:  waterUsage,
			UnitPrice: in.WaterUnitPrice,
			Amount:    waterAmount,
		})
		total += waterAmount
	}

	// 4. Configurable services
	for _, svc := range in.Services {
		if svc.Quantity < 0 || svc.UnitPrice < 0 {
			return InvoiceCalculationResult{}, ErrNegativePrice
		}
		qty := svc.Quantity
		if svc.PricingMode == "per_room" && qty == 0 {
			qty = 1
		}
		amount := int64(qty) * svc.UnitPrice
		items = append(items, CalculatedItem{
			ItemType:  "service",
			Name:      svc.Name,
			Quantity:  qty,
			UnitPrice: svc.UnitPrice,
			Amount:    amount,
		})
		total += amount
	}

	return InvoiceCalculationResult{
		Items:       items,
		TotalAmount: total,
	}, nil
}

// CalculateProratedRent computes integer VND rent when a tenant moves in or out mid-month.
func CalculateProratedRent(monthlyRent int64, activeDays int, totalMonthDays int, mode string) int64 {
	if monthlyRent <= 0 {
		return 0
	}
	switch mode {
	case "actual_days":
		if totalMonthDays <= 0 {
			return monthlyRent
		}
		clamped := activeDays
		if clamped <= 0 {
			return 0
		}
		if clamped >= totalMonthDays {
			return monthlyRent
		}
		return (monthlyRent * int64(clamped)) / int64(totalMonthDays)
	case "fixed_30":
		clamped := activeDays
		if clamped <= 0 {
			return 0
		}
		if clamped >= 30 {
			return monthlyRent
		}
		return (monthlyRent * int64(clamped)) / 30
	default:
		return monthlyRent
	}
}

// BuildVietQRPayload builds a NAPAS247/EMVCo QR payload with exact VND amount and purpose.
func BuildVietQRPayload(bankBIN, accountNo string, amountVND int64, purpose string) string {
	bankBIN = strings.TrimSpace(bankBIN)
	accountNo = strings.TrimSpace(accountNo)
	if bankBIN == "" || accountNo == "" || amountVND <= 0 {
		return ""
	}

	merchantInfo := tlv("00", "A000000727") +
		tlv("01", tlv("00", bankBIN)+tlv("01", accountNo)) +
		tlv("02", "QRIBFTTA")

	additionalData := ""
	cleanPurpose := strings.TrimSpace(purpose)
	if len(cleanPurpose) > 50 {
		cleanPurpose = cleanPurpose[:50]
	}
	if cleanPurpose != "" {
		additionalData = tlv("62", tlv("08", cleanPurpose))
	}

	payloadWithoutCRC := tlv("00", "01") +
		tlv("01", "12") + // dynamic QR with amount
		tlv("38", merchantInfo) +
		tlv("53", "704") + // VND
		tlv("54", fmt.Sprintf("%d", amountVND)) +
		tlv("58", "VN") +
		additionalData +
		"6304"

	crc := crc16CCITT([]byte(payloadWithoutCRC))
	return payloadWithoutCRC + fmt.Sprintf("%04X", crc)
}

func tlv(tag, value string) string {
	return fmt.Sprintf("%s%02d%s", tag, len(value), value)
}

func crc16CCITT(data []byte) uint16 {
	var crc uint16 = 0xFFFF
	for _, b := range data {
		crc ^= uint16(b) << 8
		for i := 0; i < 8; i++ {
			if crc&0x8000 != 0 {
				crc = (crc << 1) ^ 0x1021
			} else {
				crc <<= 1
			}
		}
	}
	return crc
}
