package com.procureflow.po;

import com.procureflow.domain.PoStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PoDtos {
    private PoDtos() {}

    public record Create(@NotNull Long quotationId, @Future LocalDate expectedDeliveryDate) {}

    public record Comment(@Size(max = 500) String comment) {}

    public record Delivery(@NotNull Long itemId, @Positive int quantity) {}

    public record Deliveries(@NotEmpty List<@Valid Delivery> items) {}

    public record Rating(@Min(1) @Max(5) int rating, @Min(0) @Max(100) int qualityScore) {}

    public record Item(Long id, String itemName, int quantity, BigDecimal unitPrice, int deliveredQuantity) {}

    public record View(Long id, String poNumber, Long supplierId, String supplierName, PoStatus status,
                       BigDecimal taxRate, BigDecimal subtotal, BigDecimal totalAmount,
                       LocalDate expectedDeliveryDate, boolean rated, Instant createdAt, List<Item> items) {}
}
