package com.procureflow.approval;

import com.procureflow.common.ApiException;
import com.procureflow.common.AuditService;
import com.procureflow.notification.NotificationService;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Generic multi-level approval engine. It knows nothing about purchase orders or requests. */
@Service
@RequiredArgsConstructor
@Transactional
public class ApprovalService {
    private final ApprovalRepository approvals;
    private final ApprovalWorkflowRepository workflows;
    private final NotificationService notifications;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    @Transactional(propagation = Propagation.MANDATORY)
    public void start(Approval.EntityType type, Long entityId, BigDecimal amount, Long requestedBy) {
        ApprovalWorkflow workflow = workflows
                .findFirstByEntityTypeAndActiveTrueAndMinAmountLessThanEqualOrderByMinAmountDesc(type, amount)
                .orElseThrow(() -> ApiException.conflict("No approval workflow is configured for this amount"));
        boolean first = true;
        for (ApprovalWorkflowStep step : workflow.getSteps()) {
            Approval a = new Approval();
            a.setEntityType(type);
            a.setEntityId(entityId);
            a.setStepOrder(step.getStepOrder());
            a.setRequiredRole(step.getRequiredRole());
            a.setStatus(first ? Approval.Status.PENDING : Approval.Status.WAITING);
            a.setAmount(amount);
            a.setRequestedBy(requestedBy);
            approvals.save(a);
            if (first) announce(a);
            first = false;
        }
    }

    public Approval approve(AuthUser me, Long approvalId, String comment) {
        Approval a = actionable(me, approvalId);
        close(a, me, Approval.Status.APPROVED, comment);
        List<Approval> chain = chain(a.getEntityType(), a.getEntityId());
        chain.stream().filter(x -> x.getStatus() == Approval.Status.WAITING).findFirst().ifPresentOrElse(next -> {
            next.setStatus(Approval.Status.PENDING);
            announce(next);
        }, () -> events.publishEvent(new ApprovalDecided(a.getEntityType(), a.getEntityId(), true, me.id(), comment)));
        return a;
    }

    public Approval reject(AuthUser me, Long approvalId, String comment) {
        if (comment == null || comment.isBlank()) throw ApiException.badRequest("A comment is required to reject");
        Approval a = actionable(me, approvalId);
        close(a, me, Approval.Status.REJECTED, comment);
        chain(a.getEntityType(), a.getEntityId()).stream().filter(x -> x.getStatus() == Approval.Status.WAITING)
                .forEach(x -> x.setStatus(Approval.Status.CANCELLED));
        events.publishEvent(new ApprovalDecided(a.getEntityType(), a.getEntityId(), false, me.id(), comment));
        return a;
    }

    public void cancel(Approval.EntityType type, Long entityId) {
        chain(type, entityId).stream()
                .filter(x -> x.getStatus() == Approval.Status.WAITING || x.getStatus() == Approval.Status.PENDING)
                .forEach(x -> x.setStatus(Approval.Status.CANCELLED));
    }

    public Long pendingStepId(Approval.EntityType type, Long entityId) {
        return chain(type, entityId).stream().filter(x -> x.getStatus() == Approval.Status.PENDING)
                .map(Approval::getId).findFirst()
                .orElseThrow(() -> ApiException.conflict("Nothing is waiting for approval"));
    }

    @Transactional(readOnly = true)
    public List<Approval> pendingFor(AuthUser me) {
        return me.has(Role.SUPER_ADMIN)
                ? approvals.findByStatusOrderByIdAsc(Approval.Status.PENDING)
                : approvals.findByStatusAndRequiredRoleInOrderByIdAsc(Approval.Status.PENDING, me.roles());
    }

    @Transactional(readOnly = true)
    public List<Approval> chain(Approval.EntityType type, Long entityId) {
        return approvals.findByEntityTypeAndEntityIdOrderByStepOrder(type, entityId);
    }

    /** Role check plus separation of duties: no self-approval and one level per person. */
    private Approval actionable(AuthUser me, Long id) {
        Approval a = approvals.findById(id).orElseThrow(() -> ApiException.notFound("Approval"));
        if (a.getStatus() != Approval.Status.PENDING) throw ApiException.conflict("This step is not pending");
        if (!me.has(a.getRequiredRole(), Role.SUPER_ADMIN)) throw ApiException.forbidden("Another role must act on this step");
        if (a.getRequestedBy().equals(me.id())) throw ApiException.forbidden("You cannot approve your own request");
        boolean alreadyActed = chain(a.getEntityType(), a.getEntityId()).stream().anyMatch(x -> me.id().equals(x.getActedBy()));
        if (alreadyActed) throw ApiException.forbidden("A different person must approve the next level");
        return a;
    }

    private void close(Approval a, AuthUser me, Approval.Status status, String comment) {
        a.setStatus(status);
        a.setActedBy(me.id());
        a.setActedAt(Instant.now());
        a.setComment(comment);
        audit.record(me.id(), "APPROVAL_" + status, a.getEntityType().name(), a.getEntityId(),
                "step " + a.getStepOrder() + (comment == null ? "" : ": " + comment));
    }

    private void announce(Approval a) {
        notifications.notifyRole(a.getRequiredRole(), "Approval needed",
                a.getEntityType() + " #" + a.getEntityId() + " for " + a.getAmount());
    }
}
