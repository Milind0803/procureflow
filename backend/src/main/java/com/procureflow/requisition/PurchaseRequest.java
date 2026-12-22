package com.procureflow.requisition;

import com.procureflow.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "purchase_requests")
@Getter
@Setter
public class PurchaseRequest extends BaseEntity {
    public enum Status { PENDING_APPROVAL, APPROVED, REJECTED, CONVERTED }

    private String title;
    private String justification;
    private String itemName;
    private int quantity;
    private BigDecimal estimatedAmount;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_APPROVAL;

    private Long requestedBy;
}
