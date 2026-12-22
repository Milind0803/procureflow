package com.procureflow.approval;

import com.procureflow.security.Role;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "approvals")
@Getter
@Setter
public class Approval {
    public enum EntityType { PURCHASE_REQUEST, PURCHASE_ORDER }

    public enum Status { WAITING, PENDING, APPROVED, REJECTED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private EntityType entityType;

    private Long entityId;
    private int stepOrder;

    @Enumerated(EnumType.STRING)
    private Role requiredRole;

    @Enumerated(EnumType.STRING)
    private Status status;

    private BigDecimal amount;
    private Long requestedBy;
    private Long actedBy;
    private String comment;
    private Instant actedAt;

    @Version
    private long version;

    private Instant createdAt = Instant.now();
}
