package com.procureflow.supplier;

import com.procureflow.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "suppliers")
@Getter
@Setter
public class Supplier extends BaseEntity {
    public enum Status { PENDING, APPROVED, REJECTED, SUSPENDED }

    private Long userId;
    private String companyName;
    private String contactPerson;
    private String email;
    private String phone;
    private String address;
    private String gstNumber;
    private String panNumber;
    private String category;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    private String statusReason;
    private BigDecimal rating = BigDecimal.ZERO;
    private BigDecimal qualityScore = BigDecimal.ZERO;
    private int ratingCount;
    private Instant sensitiveChangedAt;
}
