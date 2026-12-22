package com.procureflow.quotation;

import com.procureflow.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "quotations")
@Getter
@Setter
public class Quotation extends BaseEntity {
    public enum Status { SUBMITTED, SELECTED, NOT_SELECTED }

    private Long rfqId;
    private Long supplierId;
    private BigDecimal taxRate;
    private BigDecimal subtotal;
    private BigDecimal totalAmount;
    private int deliveryDays;
    private int warrantyMonths;
    private String notes;

    @Enumerated(EnumType.STRING)
    private Status status = Status.SUBMITTED;

    private int revision = 1;

    @Version
    private long version;

    @OneToMany(mappedBy = "quotation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<QuotationItem> items = new ArrayList<>();
}
