package com.procureflow.po;

import com.procureflow.common.BaseEntity;
import com.procureflow.domain.PoStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "purchase_orders")
@Getter
@Setter
public class PurchaseOrder extends BaseEntity {
    private String poNumber;
    private Long quotationId;
    private Long supplierId;

    @Enumerated(EnumType.STRING)
    private PoStatus status = PoStatus.DRAFT;

    private BigDecimal taxRate;
    private BigDecimal subtotal;
    private BigDecimal totalAmount;
    private LocalDate expectedDeliveryDate;
    private Instant completedAt;
    private boolean rated;
    private Long createdBy;

    @Version
    private long version;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<PurchaseOrderItem> items = new ArrayList<>();
}
