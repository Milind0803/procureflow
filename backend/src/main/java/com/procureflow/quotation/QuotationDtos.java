package com.procureflow.quotation;

import com.procureflow.domain.QuotationScoring;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class QuotationDtos {
    private QuotationDtos() {}

    public record Line(@NotNull Long rfqItemId,
                       @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal unitPrice) {}

    public record Request(@NotNull Long rfqId,
                          @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal taxRate,
                          @Positive @Max(365) int deliveryDays,
                          @PositiveOrZero @Max(120) int warrantyMonths,
                          @Size(max = 1000) String notes,
                          @NotEmpty List<@Valid Line> items) {}

    public record View(Long id, Long rfqId, String rfqTitle, Long supplierId, String supplierName,
                       BigDecimal taxRate, BigDecimal subtotal, BigDecimal totalAmount, int deliveryDays,
                       int warrantyMonths, String notes, Quotation.Status status, int revision, List<Line> items) {}

    public record Comparison(View quotation, BigDecimal supplierRating, BigDecimal qualityScore,
                             boolean withinBudget, QuotationScoring.Result score) {}
}
