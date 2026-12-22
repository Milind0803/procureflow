package com.procureflow.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DomainRulesTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final List<BigDecimal> RATES = List.of(bd("0"), bd("5"), bd("18"), bd("40"));

    private static InvoiceRules.Invoice invoice(String number, String subtotal, String tax, String total) {
        return new InvoiceRules.Invoice(number, "Acme Supplies Pvt Ltd", TODAY.minusDays(1), TODAY.plusDays(30),
                bd(subtotal), bd(tax), bd(total), "PO-2026-000001",
                List.of(new InvoiceRules.Line("Laptop", bd("2"), bd("500"))));
    }

    private static InvoiceRules.Context context(InvoiceRules.PurchaseOrder po, boolean duplicate) {
        return new InvoiceRules.Context("Acme Supplies", po, duplicate, false, null, false, RATES, TODAY);
    }

    private static InvoiceRules.PurchaseOrder po(String billed) {
        return new InvoiceRules.PurchaseOrder(true, true, bd("1180"), bd(billed),
                List.of(new InvoiceRules.Line("Laptop", bd("2"), bd("500"))));
    }

    private static List<InvoiceRules.Type> types(List<InvoiceRules.Finding> findings) {
        return findings.stream().map(InvoiceRules.Finding::type).toList();
    }

    @Test
    void cleanInvoiceHasNoFindings() {
        assertEquals(List.of(), InvoiceRules.evaluate(invoice("INV-1", "1000", "180", "1180"), context(po("0"), false)));
    }

    @Test
    void duplicateNumberIsHighSeverity() {
        var findings = InvoiceRules.evaluate(invoice("INV-1", "1000", "180", "1180"), context(po("0"), true));
        assertTrue(types(findings).contains(InvoiceRules.Type.DUPLICATE_INVOICE_NUMBER));
    }

    @Test
    void overBillingAcrossInvoicesIsFlagged() {
        var findings = InvoiceRules.evaluate(invoice("INV-2", "1000", "180", "1180"), context(po("600"), false));
        assertTrue(types(findings).contains(InvoiceRules.Type.AMOUNT_EXCEEDS_PO));
    }

    @Test
    void toleranceBoundaryOfOneRupee() {
        assertFalse(types(InvoiceRules.evaluate(invoice("A", "1000", "181", "1181"), context(po("0"), false)))
                .contains(InvoiceRules.Type.AMOUNT_EXCEEDS_PO));
        assertTrue(types(InvoiceRules.evaluate(invoice("A", "1000", "181.01", "1181.01"), context(po("0"), false)))
                .contains(InvoiceRules.Type.AMOUNT_EXCEEDS_PO));
    }

    @Test
    void badArithmeticAndUnknownRate() {
        var found = types(InvoiceRules.evaluate(invoice("A", "1000", "130", "1180"), context(po("0"), false)));
        assertTrue(found.contains(InvoiceRules.Type.TAX_MISMATCH));
        assertTrue(found.contains(InvoiceRules.Type.UNUSUAL_TAX_RATE));
    }

    @Test
    void missingPoIsFlagged() {
        var found = types(InvoiceRules.evaluate(invoice("A", "1000", "180", "1180"), context(null, false)));
        assertTrue(found.contains(InvoiceRules.Type.PO_NOT_FOUND));
    }

    @Test
    void invoiceNumbersAreNormalised() {
        assertEquals("INV001", InvoiceRules.normalizeNumber(" inv-001 "));
        assertNull(InvoiceRules.normalizeNumber("---"));
    }

    @Test
    void cheaperFasterQuotationRanksFirst() {
        var ranked = QuotationScoring.rank(List.of(
                new QuotationScoring.Input(1L, bd("1000"), 10, 80, 4, 12),
                new QuotationScoring.Input(2L, bd("800"), 5, 80, 4, 12)));
        assertEquals(2L, ranked.get(0).quotationId());
        assertEquals(100.0, ranked.get(0).priceScore());
        assertEquals(80.0, ranked.get(1).priceScore());
    }

    @Test
    void emptyQuotationListIsSafe() {
        assertTrue(QuotationScoring.rank(List.of()).isEmpty());
    }

    @Test
    void supplierWithoutHistoryGetsNeutralScoreAndSaysSo() {
        var result = SupplierScoring.rank(List.of(
                new SupplierScoring.Metrics(1L, "New Co", null, null, null, null, null))).get(0);
        assertEquals(50.0, result.score());
        assertTrue(result.explanation().contains("Limited history"));
    }

    @Test
    void poStateMachineBlocksSkippingApproval() {
        assertFalse(PoStatus.DRAFT.canMoveTo(PoStatus.SENT_TO_SUPPLIER));
        assertFalse(PoStatus.PENDING_APPROVAL.canMoveTo(PoStatus.SENT_TO_SUPPLIER));
        assertTrue(PoStatus.APPROVED.canMoveTo(PoStatus.SENT_TO_SUPPLIER));
        assertFalse(PoStatus.COMPLETED.canMoveTo(PoStatus.CANCELLED));
    }
}
