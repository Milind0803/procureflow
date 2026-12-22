package com.procureflow.domain;

import java.util.Set;

/** Purchase order state machine. Illegal jumps are rejected in one place. */
public enum PoStatus {
    DRAFT, PENDING_APPROVAL, APPROVED, REJECTED, SENT_TO_SUPPLIER, PARTIALLY_DELIVERED, COMPLETED, CANCELLED;

    private Set<PoStatus> next() {
        return switch (this) {
            case DRAFT -> Set.of(PENDING_APPROVAL, CANCELLED);
            case PENDING_APPROVAL -> Set.of(APPROVED, REJECTED, CANCELLED);
            case APPROVED -> Set.of(SENT_TO_SUPPLIER, CANCELLED);
            case SENT_TO_SUPPLIER -> Set.of(PARTIALLY_DELIVERED, COMPLETED, CANCELLED);
            case PARTIALLY_DELIVERED -> Set.of(PARTIALLY_DELIVERED, COMPLETED);
            case REJECTED, COMPLETED, CANCELLED -> Set.of();
        };
    }

    public boolean canMoveTo(PoStatus target) {
        return next().contains(target);
    }

    /** Invoices may be billed against these states. */
    public boolean billable() {
        return this == SENT_TO_SUPPLIER || this == PARTIALLY_DELIVERED || this == COMPLETED;
    }
}
