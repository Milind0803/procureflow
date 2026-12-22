package com.procureflow.rfq;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class RfqDtos {
    private RfqDtos() {}

    public record Item(Long id, @NotBlank @Size(max = 160) String itemName, @Positive int quantity,
                       @NotBlank @Size(max = 20) String unit) {}

    public record Request(@NotBlank @Size(max = 160) String title, @Size(max = 2000) String description,
                          @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal budget,
                          @NotNull @Future Instant deadline,
                          @NotEmpty @Size(max = 50) List<@Valid Item> items) {}

    public record Invite(@NotEmpty List<@NotNull Long> supplierIds) {}

    public record Summary(Long id, String title, BigDecimal budget, Instant deadline, Rfq.Status status,
                          boolean biddingClosed) {}

    public record Invited(Long supplierId, String companyName, boolean submitted) {}

    public record Detail(Long id, String title, String description, BigDecimal budget, Instant deadline,
                         Rfq.Status status, Long createdBy, boolean biddingClosed, List<Item> items,
                         List<Invited> invitations) {}
}
