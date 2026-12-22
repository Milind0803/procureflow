package com.procureflow.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Deterministic invoice matching and anomaly rules. Findings are flags for a human, never decisions. */
public final class InvoiceRules {

    public enum Severity { LOW, MEDIUM, HIGH }

    public enum Type {
        MISSING_FIELD, DUPLICATE_INVOICE_NUMBER, POSSIBLE_DUPLICATE, PO_NOT_FOUND, PO_NOT_PAYABLE,
        SUPPLIER_MISMATCH, AMOUNT_EXCEEDS_PO, TAX_MISMATCH, UNUSUAL_TAX_RATE, LINE_ITEM_MISMATCH,
        UNUSUAL_AMOUNT, SUPPLIER_DETAILS_CHANGED, DATE_PROBLEM
    }

    public record Finding(Type type, Severity severity, String explanation, String recommendedAction) {}

    public record Line(String description, BigDecimal quantity, BigDecimal unitPrice) {}

    public record Invoice(String number, String supplierName, LocalDate invoiceDate, LocalDate dueDate,
                          BigDecimal subtotal, BigDecimal tax, BigDecimal total, String poNumber, List<Line> lines) {}

    /** alreadyBilled = sum of other APPROVED invoices on the same PO. */
    public record PurchaseOrder(boolean payable, boolean sameSupplier, BigDecimal total, BigDecimal alreadyBilled,
                                List<Line> lines) {}

    public record Context(String supplierName, PurchaseOrder po, boolean duplicateNumber, boolean sameAmountAndDate,
                          BigDecimal supplierAverage, boolean supplierDetailsRecentlyChanged,
                          List<BigDecimal> allowedTaxRates, LocalDate today) {}

    private static final BigDecimal TOLERANCE = new BigDecimal("1.00");

    private InvoiceRules() {}

    public static String normalizeNumber(String number) {
        if (number == null) return null;
        String n = number.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return n.isEmpty() ? null : n;
    }

    public static List<Finding> evaluate(Invoice inv, Context ctx) {
        List<Finding> out = new ArrayList<>();
        if (normalizeNumber(inv.number()) == null) add(out, Type.MISSING_FIELD, Severity.HIGH,
                "Invoice number is missing.", "Enter the invoice number from the document.");
        if (inv.total() == null || inv.total().signum() <= 0) add(out, Type.MISSING_FIELD, Severity.HIGH,
                "Total amount is missing or not positive.", "Enter the total from the document.");
        if (inv.subtotal() == null || inv.tax() == null) add(out, Type.MISSING_FIELD, Severity.MEDIUM,
                "Subtotal or tax amount is missing.", "Enter the amounts from the document.");
        if (inv.invoiceDate() == null) add(out, Type.MISSING_FIELD, Severity.MEDIUM,
                "Invoice date is missing.", "Enter the invoice date.");
        else if (inv.invoiceDate().isAfter(ctx.today())) add(out, Type.DATE_PROBLEM, Severity.MEDIUM,
                "Invoice date is in the future.", "Confirm the date with the supplier.");
        if (inv.invoiceDate() != null && inv.dueDate() != null && inv.dueDate().isBefore(inv.invoiceDate()))
            add(out, Type.DATE_PROBLEM, Severity.LOW, "Due date is before the invoice date.", "Check both dates.");

        if (ctx.duplicateNumber()) add(out, Type.DUPLICATE_INVOICE_NUMBER, Severity.HIGH,
                "This supplier already has an invoice with the same number.", "Compare both documents; reject the copy.");
        else if (ctx.sameAmountAndDate()) add(out, Type.POSSIBLE_DUPLICATE, Severity.MEDIUM,
                "Another invoice from this supplier has the same amount and date.", "Confirm these are separate supplies.");

        if (inv.supplierName() != null && !sameName(inv.supplierName(), ctx.supplierName()))
            add(out, Type.SUPPLIER_MISMATCH, Severity.HIGH,
                    "Name on the invoice (" + clip(inv.supplierName()) + ") differs from the supplier record.",
                    "Verify the issuer before any payment.");

        PurchaseOrder po = ctx.po();
        if (po == null) {
            add(out, Type.PO_NOT_FOUND, Severity.HIGH, "No purchase order matches this invoice.",
                    "Correct the PO number or reject the invoice.");
        } else {
            if (!po.sameSupplier()) add(out, Type.SUPPLIER_MISMATCH, Severity.HIGH,
                    "The purchase order belongs to a different supplier.", "Reject unless the PO number is mistyped.");
            if (!po.payable()) add(out, Type.PO_NOT_PAYABLE, Severity.HIGH,
                    "The purchase order is not approved and open for billing.", "Check the PO status.");
            if (inv.total() != null) {
                BigDecimal remaining = po.total().subtract(po.alreadyBilled());
                if (inv.total().subtract(remaining).compareTo(TOLERANCE) > 0)
                    add(out, Type.AMOUNT_EXCEEDS_PO, Severity.HIGH,
                            "Invoice total " + inv.total() + " exceeds the unbilled PO value " + remaining + ".",
                            "Ask the supplier for a corrected invoice.");
            }
            checkLines(out, inv.lines(), po.lines());
        }

        if (inv.subtotal() != null && inv.tax() != null && inv.total() != null) {
            if (inv.subtotal().add(inv.tax()).subtract(inv.total()).abs().compareTo(TOLERANCE) > 0)
                add(out, Type.TAX_MISMATCH, Severity.HIGH, "Subtotal plus tax does not equal the total.",
                        "Re-check the arithmetic on the document.");
            if (inv.subtotal().signum() > 0) {
                BigDecimal rate = inv.tax().multiply(BigDecimal.valueOf(100))
                        .divide(inv.subtotal(), 2, RoundingMode.HALF_UP);
                boolean known = ctx.allowedTaxRates().stream()
                        .anyMatch(r -> r.subtract(rate).abs().compareTo(new BigDecimal("0.05")) <= 0);
                if (!known) add(out, Type.UNUSUAL_TAX_RATE, Severity.MEDIUM,
                        "Effective tax rate " + rate + "% is not a configured GST rate (mixed rates can cause this).",
                        "Verify the tax lines.");
            }
        }

        if (inv.total() != null && ctx.supplierAverage() != null && ctx.supplierAverage().signum() > 0
                && inv.total().compareTo(ctx.supplierAverage().multiply(BigDecimal.valueOf(3))) > 0)
            add(out, Type.UNUSUAL_AMOUNT, Severity.MEDIUM,
                    "Amount is more than three times this supplier's average approved invoice.",
                    "Confirm the order scope with the requester.");
        if (ctx.supplierDetailsRecentlyChanged())
            add(out, Type.SUPPLIER_DETAILS_CHANGED, Severity.MEDIUM,
                    "Supplier email, GST or PAN changed in the last 30 days.",
                    "Confirm the change with a known contact before payment.");
        return out;
    }

    private static void checkLines(List<Finding> out, List<Line> billed, List<Line> ordered) {
        for (Line b : billed) {
            Line match = ordered.stream().filter(o -> sameName(o.description(), b.description())).findFirst().orElse(null);
            if (match == null) {
                add(out, Type.LINE_ITEM_MISMATCH, Severity.LOW,
                        "Item '" + clip(b.description()) + "' is not on the purchase order by that name.",
                        "Match the line manually.");
            } else if (b.quantity().compareTo(match.quantity()) > 0
                    || b.unitPrice().subtract(match.unitPrice()).compareTo(TOLERANCE) > 0) {
                add(out, Type.LINE_ITEM_MISMATCH, Severity.HIGH,
                        "Item '" + clip(b.description()) + "' is billed above the ordered quantity or price.",
                        "Request a corrected invoice.");
            }
        }
    }

    private static boolean sameName(String a, String b) {
        return simplify(a).equals(simplify(b));
    }

    private static String simplify(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("\\b(pvt|private|ltd|limited|llp|inc)\\b", "")
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static String clip(String s) {
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    private static void add(List<Finding> out, Type t, Severity s, String why, String action) {
        out.add(new Finding(t, s, why, action));
    }
}
