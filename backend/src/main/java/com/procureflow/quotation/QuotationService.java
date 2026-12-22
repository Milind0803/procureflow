package com.procureflow.quotation;

import com.procureflow.common.*;
import com.procureflow.domain.QuotationScoring;
import com.procureflow.notification.NotificationService;
import com.procureflow.rfq.*;
import com.procureflow.security.AuthUser;
import com.procureflow.supplier.Supplier;
import com.procureflow.supplier.SupplierRepository;
import com.procureflow.supplier.SupplierService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class QuotationService {
    private final QuotationRepository quotations;
    private final RfqRepository rfqs;
    private final RfqInvitationRepository invitations;
    private final SupplierRepository suppliers;
    private final SupplierService supplierService;
    private final NotificationService notifications;
    private final AuditService audit;

    public QuotationDtos.View submit(AuthUser me, QuotationDtos.Request req) {
        Supplier s = supplierService.ofUser(me.id());
        if (s.getStatus() != Supplier.Status.APPROVED) throw ApiException.forbidden("Your supplier profile is not approved");
        if (!invitations.existsByRfqIdAndSupplierId(req.rfqId(), s.getId())) throw ApiException.notFound("RFQ");
        Rfq rfq = openRfq(req.rfqId());
        if (quotations.existsByRfqIdAndSupplierId(rfq.getId(), s.getId())) {
            throw ApiException.conflict("You already submitted a quotation. Update it instead.");
        }
        Quotation q = new Quotation();
        q.setRfqId(rfq.getId());
        q.setSupplierId(s.getId());
        apply(q, rfq, req);
        quotations.save(q);
        audit.record(me.id(), "QUOTATION_SUBMITTED", "QUOTATION", q.getId(), snapshot(q));
        notifications.notifyUser(rfq.getCreatedBy(), "Quotation received", s.getCompanyName() + " quoted on " + rfq.getTitle());
        return view(q);
    }

    public QuotationDtos.View update(AuthUser me, Long id, QuotationDtos.Request req) {
        Quotation q = find(id);
        if (!q.getSupplierId().equals(supplierService.ofUser(me.id()).getId())) throw ApiException.notFound("Quotation");
        if (!q.getRfqId().equals(req.rfqId())) throw ApiException.badRequest("A quotation cannot move to another RFQ");
        apply(q, openRfq(q.getRfqId()), req);
        q.setRevision(q.getRevision() + 1);
        audit.record(me.id(), "QUOTATION_REVISED", "QUOTATION", id, snapshot(q));
        quotations.flush();
        return view(q);
    }

    @Transactional(readOnly = true)
    public QuotationDtos.View get(AuthUser me, Long id) {
        Quotation q = find(id);
        requireVisible(me, q);
        return view(q);
    }

    @Transactional(readOnly = true)
    public List<QuotationDtos.View> mine(AuthUser me) {
        return quotations.findBySupplierIdOrderByIdDesc(supplierService.ofUser(me.id()).getId())
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<AuditService.Entry> history(AuthUser me, Long id) {
        requireVisible(me, find(id));
        return audit.history("QUOTATION", id);
    }

    /** Sealed bidding: prices stay hidden from buyers until submissions end. */
    @Transactional(readOnly = true)
    public List<QuotationDtos.Comparison> compare(Long rfqId) {
        Rfq rfq = rfqs.findById(rfqId).orElseThrow(() -> ApiException.notFound("RFQ"));
        if (!rfq.biddingClosed()) throw ApiException.conflict("Comparison opens after the deadline or once the RFQ is closed");
        List<Quotation> quotes = quotations.findByRfqId(rfqId);
        Map<Long, Supplier> bySupplier = suppliers.findAllById(quotes.stream().map(Quotation::getSupplierId).toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        Map<Long, Quotation> byId = quotes.stream().collect(Collectors.toMap(Quotation::getId, Function.identity()));
        var inputs = quotes.stream().map(q -> {
            Supplier s = bySupplier.get(q.getSupplierId());
            // Unrated suppliers get neutral values so they are neither favoured nor punished.
            double quality = s.getRatingCount() == 0 ? 50 : s.getQualityScore().doubleValue();
            double rating = s.getRatingCount() == 0 ? 2.5 : s.getRating().doubleValue();
            return new QuotationScoring.Input(q.getId(), q.getTotalAmount(), q.getDeliveryDays(), quality, rating,
                    q.getWarrantyMonths());
        }).toList();
        return QuotationScoring.rank(inputs).stream().map(r -> {
            Quotation q = byId.get(r.quotationId());
            Supplier s = bySupplier.get(q.getSupplierId());
            return new QuotationDtos.Comparison(view(q), s.getRating(), s.getQualityScore(),
                    q.getTotalAmount().compareTo(rfq.getBudget()) <= 0, r);
        }).toList();
    }

    public QuotationDtos.View select(AuthUser me, Long id) {
        Quotation chosen = find(id);
        Rfq rfq = rfqs.findById(chosen.getRfqId()).orElseThrow();
        if (!rfq.biddingClosed()) throw ApiException.conflict("Wait until submissions end");
        if (rfq.getStatus() == Rfq.Status.AWARDED) throw ApiException.conflict("This RFQ is already awarded");
        quotations.findByRfqId(rfq.getId()).forEach(q -> q.setStatus(
                q.getId().equals(id) ? Quotation.Status.SELECTED : Quotation.Status.NOT_SELECTED));
        rfq.setStatus(Rfq.Status.AWARDED);
        audit.record(me.id(), "QUOTATION_SELECTED", "QUOTATION", id, snapshot(chosen));
        suppliers.findById(chosen.getSupplierId()).ifPresent(s ->
                notifications.notifyUser(s.getUserId(), "Your quotation was selected", rfq.getTitle()));
        return view(chosen);
    }

    private Rfq openRfq(Long id) {
        Rfq rfq = rfqs.findById(id).orElseThrow(() -> ApiException.notFound("RFQ"));
        if (!rfq.acceptingQuotes()) throw ApiException.conflict("Submissions are closed for this RFQ");
        return rfq;
    }

    private void apply(Quotation q, Rfq rfq, QuotationDtos.Request req) {
        Map<Long, RfqItem> required = rfq.getItems().stream().collect(Collectors.toMap(RfqItem::getId, Function.identity()));
        Set<Long> quoted = req.items().stream().map(QuotationDtos.Line::rfqItemId).collect(Collectors.toSet());
        if (quoted.size() != req.items().size() || !quoted.equals(required.keySet())) {
            throw ApiException.badRequest("Quote every RFQ item exactly once");
        }
        BigDecimal subtotal = req.items().stream()
                .map(l -> l.unitPrice().multiply(BigDecimal.valueOf(required.get(l.rfqItemId()).getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = subtotal.multiply(req.taxRate()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        q.setTaxRate(req.taxRate());
        q.setSubtotal(subtotal);
        q.setTotalAmount(subtotal.add(tax));
        q.setDeliveryDays(req.deliveryDays());
        q.setWarrantyMonths(req.warrantyMonths());
        q.setNotes(req.notes());
        q.getItems().clear();
        req.items().forEach(l -> {
            QuotationItem item = new QuotationItem();
            item.setQuotation(q);
            item.setRfqItemId(l.rfqItemId());
            item.setUnitPrice(l.unitPrice());
            q.getItems().add(item);
        });
    }

    private void requireVisible(AuthUser me, Quotation q) {
        if (me.isSupplier()) {
            if (!q.getSupplierId().equals(supplierService.ofUser(me.id()).getId())) throw ApiException.notFound("Quotation");
        } else if (!rfqs.findById(q.getRfqId()).orElseThrow().biddingClosed()) {
            throw ApiException.forbidden("Quotations are sealed until submissions end");
        }
    }

    private Quotation find(Long id) {
        return quotations.findById(id).orElseThrow(() -> ApiException.notFound("Quotation"));
    }

    private static String snapshot(Quotation q) {
        return "rev " + q.getRevision() + ", total " + q.getTotalAmount() + ", delivery " + q.getDeliveryDays()
                + " days, warranty " + q.getWarrantyMonths() + " months";
    }

    private QuotationDtos.View view(Quotation q) {
        return new QuotationDtos.View(q.getId(), q.getRfqId(),
                rfqs.findById(q.getRfqId()).map(Rfq::getTitle).orElse(""), q.getSupplierId(),
                suppliers.findById(q.getSupplierId()).map(Supplier::getCompanyName).orElse(""), q.getTaxRate(),
                q.getSubtotal(), q.getTotalAmount(), q.getDeliveryDays(), q.getWarrantyMonths(), q.getNotes(),
                q.getStatus(), q.getRevision(),
                q.getItems().stream().map(i -> new QuotationDtos.Line(i.getRfqItemId(), i.getUnitPrice())).toList());
    }
}
