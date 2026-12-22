package com.procureflow.rfq;

import com.procureflow.common.*;
import com.procureflow.notification.NotificationService;
import com.procureflow.quotation.QuotationRepository;
import com.procureflow.security.AuthUser;
import com.procureflow.supplier.Supplier;
import com.procureflow.supplier.SupplierRepository;
import com.procureflow.supplier.SupplierService;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class RfqService {
    private final RfqRepository rfqs;
    private final RfqInvitationRepository invitations;
    private final QuotationRepository quotations;
    private final SupplierRepository suppliers;
    private final SupplierService supplierService;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<RfqDtos.Summary> search(AuthUser me, String q, Rfq.Status status, Pageable p) {
        boolean supplier = me.isSupplier();
        var page = supplier
                ? rfqs.searchInvited(supplierService.ofUser(me.id()).getId(), q, status, p)
                : rfqs.search(q, status, p);
        // The buyer's budget is never shown to bidders.
        return PageResponse.of(page, r -> new RfqDtos.Summary(r.getId(), r.getTitle(), supplier ? null : r.getBudget(),
                r.getDeadline(), r.getStatus(), r.biddingClosed()));
    }

    @Transactional(readOnly = true)
    public RfqDtos.Detail get(AuthUser me, Long id) {
        Rfq r = find(id);
        boolean supplier = me.isSupplier();
        if (supplier) {
            Long sid = supplierService.ofUser(me.id()).getId();
            if (r.getStatus() == Rfq.Status.DRAFT || !invitations.existsByRfqIdAndSupplierId(id, sid)) {
                throw ApiException.notFound("RFQ");
            }
        }
        return detail(r, supplier);
    }

    public RfqDtos.Detail create(AuthUser me, RfqDtos.Request req) {
        Rfq r = new Rfq();
        r.setCreatedBy(me.id());
        apply(r, req);
        rfqs.save(r);
        audit.record(me.id(), "RFQ_CREATED", "RFQ", r.getId(), r.getTitle());
        return detail(r, false);
    }

    public RfqDtos.Detail update(AuthUser me, Long id, RfqDtos.Request req) {
        Rfq r = draft(id);
        apply(r, req);
        audit.record(me.id(), "RFQ_UPDATED", "RFQ", id, null);
        rfqs.flush();
        return detail(r, false);
    }

    public void delete(AuthUser me, Long id) {
        Rfq r = draft(id);
        invitations.deleteByRfqId(id);
        rfqs.delete(r);
        audit.record(me.id(), "RFQ_DELETED", "RFQ", id, r.getTitle());
    }

    public RfqDtos.Detail publish(AuthUser me, Long id) {
        Rfq r = draft(id);
        if (r.getDeadline().isBefore(Instant.now())) throw ApiException.badRequest("Deadline has already passed");
        r.setStatus(Rfq.Status.PUBLISHED);
        invitations.findByRfqId(id).forEach(i -> notifyInvite(i.getSupplierId(), r));
        audit.record(me.id(), "RFQ_PUBLISHED", "RFQ", id, null);
        return detail(r, false);
    }

    public RfqDtos.Detail invite(AuthUser me, Long id, List<Long> supplierIds) {
        Rfq r = find(id);
        if (r.getStatus() != Rfq.Status.DRAFT && !r.acceptingQuotes()) {
            throw ApiException.conflict("This RFQ no longer accepts invitations");
        }
        for (Long sid : supplierIds.stream().distinct().toList()) {
            Supplier s = suppliers.findById(sid).orElseThrow(() -> ApiException.notFound("Supplier " + sid));
            if (s.getStatus() != Supplier.Status.APPROVED) {
                throw ApiException.badRequest(s.getCompanyName() + " is not an approved supplier");
            }
            if (invitations.existsByRfqIdAndSupplierId(id, sid)) continue;
            RfqInvitation i = new RfqInvitation();
            i.setRfqId(id);
            i.setSupplierId(sid);
            invitations.save(i);
            if (r.getStatus() == Rfq.Status.PUBLISHED) notifyInvite(sid, r);
        }
        audit.record(me.id(), "RFQ_SUPPLIERS_INVITED", "RFQ", id, supplierIds.toString());
        return detail(r, false);
    }

    public RfqDtos.Detail close(AuthUser me, Long id) {
        Rfq r = find(id);
        if (r.getStatus() != Rfq.Status.PUBLISHED) throw ApiException.conflict("Only a published RFQ can be closed");
        r.setStatus(Rfq.Status.CLOSED);
        audit.record(me.id(), "RFQ_CLOSED", "RFQ", id, null);
        return detail(r, false);
    }

    private Rfq find(Long id) {
        return rfqs.findById(id).orElseThrow(() -> ApiException.notFound("RFQ"));
    }

    private Rfq draft(Long id) {
        Rfq r = find(id);
        if (r.getStatus() != Rfq.Status.DRAFT) throw ApiException.conflict("Only a draft RFQ can be changed");
        return r;
    }

    private void apply(Rfq r, RfqDtos.Request req) {
        r.setTitle(req.title().trim());
        r.setDescription(req.description());
        r.setBudget(req.budget());
        r.setDeadline(req.deadline());
        r.getItems().clear();
        req.items().forEach(i -> {
            RfqItem item = new RfqItem();
            item.setRfq(r);
            item.setItemName(i.itemName().trim());
            item.setQuantity(i.quantity());
            item.setUnit(i.unit());
            r.getItems().add(item);
        });
    }

    private void notifyInvite(Long supplierId, Rfq r) {
        suppliers.findById(supplierId).ifPresent(s ->
                notifications.notifyUser(s.getUserId(), "New RFQ invitation", r.getTitle()));
    }

    private RfqDtos.Detail detail(Rfq r, boolean forSupplier) {
        List<RfqDtos.Invited> invited = forSupplier ? List.of() : invitations.findByRfqId(r.getId()).stream()
                .map(i -> new RfqDtos.Invited(i.getSupplierId(),
                        suppliers.findById(i.getSupplierId()).map(Supplier::getCompanyName).orElse("?"),
                        quotations.existsByRfqIdAndSupplierId(r.getId(), i.getSupplierId())))
                .toList();
        var items = r.getItems().stream()
                .map(i -> new RfqDtos.Item(i.getId(), i.getItemName(), i.getQuantity(), i.getUnit())).toList();
        return new RfqDtos.Detail(r.getId(), r.getTitle(), r.getDescription(), forSupplier ? null : r.getBudget(),
                r.getDeadline(), r.getStatus(), forSupplier ? null : r.getCreatedBy(), r.biddingClosed(), items, invited);
    }
}
