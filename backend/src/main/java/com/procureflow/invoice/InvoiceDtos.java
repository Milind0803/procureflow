package com.procureflow.invoice;

import com.procureflow.domain.InvoiceRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class InvoiceDtos {
    private InvoiceDtos() {}

    public record Line(@NotBlank @Size(max = 200) String description,
                       @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal quantity,
                       @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal unitPrice) {}

    /** Fields printed on the document. Used by both manual entry and AI extraction. */
    public record Data(@Size(max = 60) String invoiceNumber, @Size(max = 160) String supplierName,
                       LocalDate invoiceDate, LocalDate dueDate,
                       @Digits(integer = 12, fraction = 2) BigDecimal subtotal,
                       @Digits(integer = 12, fraction = 2) BigDecimal taxAmount,
                       @Digits(integer = 12, fraction = 2) BigDecimal totalAmount,
                       @Size(max = 30) String poNumber,
                       @Size(max = 100) List<@Valid Line> items) {}

    public record Review(@Size(max = 500) String comment) {}

    public record Anomaly(InvoiceRules.Type type, InvoiceRules.Severity severity, String explanation,
                          String recommendedAction) {}

    public record View(Long id, Long supplierId, String supplier, Long purchaseOrderId, Invoice.Status status,
                       Invoice.Source extractionSource, String fileName, Data data, String reviewComment,
                       Instant reviewedAt, Instant createdAt, List<Anomaly> anomalies) {}
}
