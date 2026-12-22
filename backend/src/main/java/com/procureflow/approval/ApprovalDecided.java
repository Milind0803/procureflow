package com.procureflow.approval;

/** Published when a whole chain finishes. Listeners run in the same transaction. */
public record ApprovalDecided(Approval.EntityType type, Long entityId, boolean approved, Long actorId, String comment) {}
