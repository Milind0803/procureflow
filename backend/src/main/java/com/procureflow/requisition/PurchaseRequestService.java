package com.procureflow.requisition;

import com.procureflow.approval.*;
import com.procureflow.common.*;
import com.procureflow.notification.NotificationService;
import com.procureflow.rfq.RfqDtos;
import com.procureflow.rfq.RfqService;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseRequestService {
    private final PurchaseRequestRepository requests;
    private final ApprovalService approvals;
    private final RfqService rfqs;
    private final NotificationService notifications;
    private final AuditService audit;

    public record Request(@NotBlank @Size(max = 160) String title, @NotBlank @Size(max = 1000) String justification,
                          @NotBlank @Size(max = 160) String itemName, @Positive int quantity,
                          @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal estimatedAmount) {}

    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequest> list(AuthUser me, Pageable p) {
        var page = me.has(Role.SUPER_ADMIN, Role.PROCUREMENT_MANAGER, Role.FINANCE_MANAGER)
                ? requests.findAll(p) : requests.findByRequestedBy(me.id(), p);
        return PageResponse.of(page, r -> r);
    }

    public PurchaseRequest create(AuthUser me, Request req) {
        PurchaseRequest r = new PurchaseRequest();
        r.setTitle(req.title());
        r.setJustification(req.justification());
        r.setItemName(req.itemName());
        r.setQuantity(req.quantity());
        r.setEstimatedAmount(req.estimatedAmount());
        r.setRequestedBy(me.id());
        requests.save(r);
        approvals.start(Approval.EntityType.PURCHASE_REQUEST, r.getId(), r.getEstimatedAmount(), me.id());
        audit.record(me.id(), "PURCHASE_REQUEST_CREATED", "PURCHASE_REQUEST", r.getId(), r.getTitle());
        return r;
    }

    /** Creates a draft RFQ; a person still has to review, invite and publish it. */
    public Long convertToRfq(AuthUser me, Long id) {
        PurchaseRequest r = requests.findById(id).orElseThrow(() -> ApiException.notFound("Purchase request"));
        if (r.getStatus() != PurchaseRequest.Status.APPROVED) throw ApiException.conflict("The request is not approved");
        var rfq = rfqs.create(me, new RfqDtos.Request(r.getTitle(), r.getJustification(), r.getEstimatedAmount(),
                Instant.now().plus(Duration.ofDays(7)),
                List.of(new RfqDtos.Item(null, r.getItemName(), r.getQuantity(), "pcs"))));
        r.setStatus(PurchaseRequest.Status.CONVERTED);
        return rfq.id();
    }

    @EventListener
    void onDecision(ApprovalDecided e) {
        if (e.type() != Approval.EntityType.PURCHASE_REQUEST) return;
        PurchaseRequest r = requests.findById(e.entityId()).orElseThrow();
        r.setStatus(e.approved() ? PurchaseRequest.Status.APPROVED : PurchaseRequest.Status.REJECTED);
        notifications.notifyUser(r.getRequestedBy(), "Purchase request " + r.getStatus(), r.getTitle());
    }
}
