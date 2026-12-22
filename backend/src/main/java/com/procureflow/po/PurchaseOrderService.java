package com.procureflow.po;

import com.procureflow.approval.*;
import com.procureflow.common.*;
import com.procureflow.domain.PoStatus;
import com.procureflow.notification.NotificationService;
import com.procureflow.quotation.*;
import com.procureflow.rfq.*;
import com.procureflow.security.AuthUser;
import com.procureflow.supplier.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseOrderService {
    private static final Set<PoStatus> VISIBLE_TO_SUPPLIER =
            Set.of(PoStatus.SENT_TO_SUPPLIER, PoStatus.PARTIALLY_DELIVERED, PoStatus.COMPLETED);

    private final PurchaseOrderRepository orders;
    private final QuotationRepository quotations;
    private final RfqRepository rfqs;
    private final SupplierRepository suppliers;
    private final SupplierService supplierService;
    private final ApprovalService approvals;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<PoDtos.View> list(AuthUser me, PoStatus status, Pageable p) {
        Set<PoStatus> allowed = me.isSupplier() ? VISIBLE_TO_SUPPLIER : EnumSet.allOf(PoStatus.class);
        Set<PoStatus> wanted = status == null ? allowed
                : allowed.contains(status) ? Set.of(status) : Set.of();
        var page = me.isSupplier()
                ? orders.findBySupplierIdAndStatusIn(supplierService.ofUser(me.id()).getId(), wanted, p)
                : orders.findByStatusIn(wanted, p);
        return PageResponse.of(page, this::view);
    }

    @Transactional(readOnly = true)
    public PoDtos.View get(AuthUser me, Long id) {
        return view(accessible(me, id));
    }

    @Transactional(readOnly = true)
    public PurchaseOrder accessible(AuthUser me, Long id) {
        PurchaseOrder po = find(id);
        if (me.isSupplier() && (!po.getSupplierId().equals(supplierService.ofUser(me.id()).getId())
                || !VISIBLE_TO_SUPPLIER.contains(po.getStatus()))) {
            throw ApiException.notFound("Purchase order");
        }
        return po;
    }

    public PoDtos.View create(AuthUser me, PoDtos.Create req) {
        Quotation q = quotations.findById(req.quotationId()).orElseThrow(() -> ApiException.notFound("Quotation"));
        if (q.getStatus() != Quotation.Status.SELECTED) throw ApiException.conflict("Select the quotation first");
        Supplier s = suppliers.findById(q.getSupplierId()).orElseThrow();
        if (s.getStatus() != Supplier.Status.APPROVED) throw ApiException.conflict("The supplier is no longer approved");
        if (orders.existsByQuotationIdAndStatusNotIn(q.getId(), Set.of(PoStatus.REJECTED, PoStatus.CANCELLED))) {
            throw ApiException.conflict("A purchase order already exists for this quotation");
        }
        Map<Long, RfqItem> rfqItems = rfqs.findById(q.getRfqId()).orElseThrow().getItems().stream()
                .collect(Collectors.toMap(RfqItem::getId, Function.identity()));

        PurchaseOrder po = new PurchaseOrder();
        po.setPoNumber("PO-%d-%06d".formatted(LocalDate.now().getYear(), orders.nextNumber()));
        po.setQuotationId(q.getId());
        po.setSupplierId(q.getSupplierId());
        po.setTaxRate(q.getTaxRate());
        po.setSubtotal(q.getSubtotal());
        po.setTotalAmount(q.getTotalAmount());
        po.setExpectedDeliveryDate(req.expectedDeliveryDate());
        po.setCreatedBy(me.id());
        q.getItems().forEach(qi -> {
            RfqItem source = rfqItems.get(qi.getRfqItemId());
            PurchaseOrderItem item = new PurchaseOrderItem();
            item.setPurchaseOrder(po);
            item.setItemName(source.getItemName());
            item.setQuantity(source.getQuantity());
            item.setUnitPrice(qi.getUnitPrice());
            po.getItems().add(item);
        });
        orders.save(po);
        record(me.id(), po, "PO_CREATED", po.getPoNumber());
        return view(po);
    }

    public PoDtos.View submit(AuthUser me, Long id) {
        PurchaseOrder po = find(id);
        move(po, PoStatus.PENDING_APPROVAL);
        approvals.start(Approval.EntityType.PURCHASE_ORDER, id, po.getTotalAmount(), me.id());
        record(me.id(), po, "PO_SUBMITTED", null);
        return view(po);
    }

    public PoDtos.View decide(AuthUser me, Long id, boolean approve, String comment) {
        Long step = approvals.pendingStepId(Approval.EntityType.PURCHASE_ORDER, id);
        if (approve) approvals.approve(me, step, comment);
        else approvals.reject(me, step, comment);
        return view(find(id));
    }

    @EventListener
    void onDecision(ApprovalDecided e) {
        if (e.type() != Approval.EntityType.PURCHASE_ORDER) return;
        PurchaseOrder po = find(e.entityId());
        move(po, e.approved() ? PoStatus.APPROVED : PoStatus.REJECTED);
        record(e.actorId(), po, "PO_" + po.getStatus(), e.comment());
        notifications.notifyUser(po.getCreatedBy(), po.getPoNumber() + " " + po.getStatus(), "Approval finished");
    }

    public PoDtos.View send(AuthUser me, Long id) {
        PurchaseOrder po = find(id);
        move(po, PoStatus.SENT_TO_SUPPLIER);
        if (po.getExpectedDeliveryDate() == null) {
            int days = quotations.findById(po.getQuotationId()).orElseThrow().getDeliveryDays();
            po.setExpectedDeliveryDate(LocalDate.now().plusDays(days));
        }
        record(me.id(), po, "PO_SENT", null);
        suppliers.findById(po.getSupplierId()).ifPresent(s ->
                notifications.notifyUser(s.getUserId(), "New purchase order " + po.getPoNumber(),
                        "Total " + po.getTotalAmount()));
        return view(po);
    }

    public PoDtos.View deliver(AuthUser me, Long id, PoDtos.Deliveries req) {
        PurchaseOrder po = find(id);
        Map<Long, PurchaseOrderItem> items = po.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getId, Function.identity()));
        for (PoDtos.Delivery d : req.items()) {
            PurchaseOrderItem item = items.get(d.itemId());
            if (item == null) throw ApiException.badRequest("Item " + d.itemId() + " is not on this order");
            // long arithmetic avoids integer overflow on absurd input
            if ((long) item.getDeliveredQuantity() + d.quantity() > item.getQuantity()) {
                throw ApiException.badRequest("Delivery exceeds the ordered quantity for " + item.getItemName());
            }
            item.setDeliveredQuantity(item.getDeliveredQuantity() + d.quantity());
        }
        boolean complete = po.getItems().stream().allMatch(i -> i.getDeliveredQuantity() == i.getQuantity());
        move(po, complete ? PoStatus.COMPLETED : PoStatus.PARTIALLY_DELIVERED);
        if (complete) po.setCompletedAt(Instant.now());
        record(me.id(), po, "PO_DELIVERY", po.getStatus().name());
        return view(po);
    }

    public PoDtos.View cancel(AuthUser me, Long id, String comment) {
        PurchaseOrder po = find(id);
        move(po, PoStatus.CANCELLED);
        approvals.cancel(Approval.EntityType.PURCHASE_ORDER, id);
        record(me.id(), po, "PO_CANCELLED", comment);
        return view(po);
    }

    public PoDtos.View rate(AuthUser me, Long id, PoDtos.Rating req) {
        PurchaseOrder po = find(id);
        if (po.getStatus() != PoStatus.COMPLETED || po.isRated()) {
            throw ApiException.conflict("Only a completed, unrated order can be rated");
        }
        Supplier s = suppliers.findById(po.getSupplierId()).orElseThrow();
        s.setRating(average(s.getRating(), s.getRatingCount(), req.rating()));
        s.setQualityScore(average(s.getQualityScore(), s.getRatingCount(), req.qualityScore()));
        s.setRatingCount(s.getRatingCount() + 1);
        po.setRated(true);
        record(me.id(), po, "PO_RATED", req.rating() + "/5, quality " + req.qualityScore());
        return view(po);
    }

    @Transactional(readOnly = true)
    public List<AuditService.Entry> history(AuthUser me, Long id) {
        accessible(me, id);
        // Suppliers do not see internal approval comments.
        return me.isSupplier() ? List.of() : audit.history("PURCHASE_ORDER", id);
    }

    private static BigDecimal average(BigDecimal current, int count, int next) {
        return current.multiply(BigDecimal.valueOf(count)).add(BigDecimal.valueOf(next))
                .divide(BigDecimal.valueOf(count + 1L), 2, RoundingMode.HALF_UP);
    }

    private void move(PurchaseOrder po, PoStatus target) {
        if (!po.getStatus().canMoveTo(target)) {
            throw ApiException.conflict("A " + po.getStatus() + " order cannot become " + target);
        }
        po.setStatus(target);
    }

    private void record(Long actor, PurchaseOrder po, String action, String details) {
        audit.record(actor, action, "PURCHASE_ORDER", po.getId(), details);
    }

    private PurchaseOrder find(Long id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("Purchase order"));
    }

    private PoDtos.View view(PurchaseOrder po) {
        return new PoDtos.View(po.getId(), po.getPoNumber(), po.getSupplierId(),
                suppliers.findById(po.getSupplierId()).map(Supplier::getCompanyName).orElse(""), po.getStatus(),
                po.getTaxRate(), po.getSubtotal(), po.getTotalAmount(), po.getExpectedDeliveryDate(), po.isRated(),
                po.getCreatedAt(), po.getItems().stream().map(i -> new PoDtos.Item(i.getId(), i.getItemName(),
                i.getQuantity(), i.getUnitPrice(), i.getDeliveredQuantity())).toList());
    }
}
