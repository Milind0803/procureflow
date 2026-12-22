package com.procureflow.invoice;

import com.procureflow.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "invoices")
@Getter
@Setter
public class Invoice extends BaseEntity {
    public enum Status { PENDING_REVIEW, FLAGGED, VALIDATED, APPROVED, REJECTED }

    public enum Source { AI, MANUAL, NONE }

    private Long supplierId;
    private Long purchaseOrderId;
    private String invoiceNumber;
    private String normalizedNumber;
    private String supplierName;
    private String poNumber;
    private LocalDate invoiceDate;
    private LocalDate dueDate;
    private BigDecimal subtotal;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_REVIEW;

    @Enumerated(EnumType.STRING)
    private Source extractionSource = Source.NONE;

    private String fileName;
    private String contentType;
    private String storageKey;
    private String reviewComment;
    private Long reviewedBy;
    private Instant reviewedAt;
    private Long uploadedBy;

    @Version
    private long version;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<InvoiceItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<InvoiceAnomaly> anomalies = new ArrayList<>();
}
