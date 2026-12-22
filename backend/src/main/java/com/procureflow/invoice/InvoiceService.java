package com.procureflow.invoice;

import com.procureflow.common.*;
import com.procureflow.domain.InvoiceRules;
import com.procureflow.notification.NotificationService;
import com.procureflow.po.*;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import com.procureflow.supplier.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional
public class InvoiceService {
    private final InvoiceRepository invoices;
    private final PurchaseOrderRepository orders;
    private final SupplierRepository suppliers;
    private final SupplierService supplierService;
    private final InvoiceExtractor extractor;
    private final FileStorage storage;
    private final NotificationService notifications;
    private final AuditService audit;
    private final AppProperties props;
    private final TransactionTemplate tx;

    /**
     * Deliberately not transactional: the AI call can take seconds and must not hold a database connection.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public InvoiceDtos.View upload(AuthUser me, Long supplierId, MultipartFile file) {
        Supplier supplier = me.isSupplier() ? supplierService.ofUser(me.id())
                : suppliers.findById(supplierId == null ? -1L : supplierId)
                        .orElseThrow(() -> ApiException.badRequest("Choose the supplier"));
        var stored = storage.store(file);
        var extracted = extractor.extract(stored.bytes(), stored.contentType());
        return tx.execute(status -> {
            Invoice inv = new Invoice();
            inv.setSupplierId(supplier.getId());
            inv.setUploadedBy(me.id());
            inv.setFileName(stored.fileName());
            inv.setContentType(stored.contentType());
            inv.setStorageKey(stored.key());
            extracted.ifPresent(data -> {
                apply(inv, data);
                inv.setExtractionSource(Invoice.Source.AI);
            });
            invoices.save(inv);
            audit.record(me.id(), "INVOICE_UPLOADED", "INVOICE", inv.getId(), stored.fileName());
            notifications.notifyRole(Role.FINANCE_MANAGER, "Invoice to review", supplier.getCompanyName());
            return view(inv, !me.isSupplier());
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceDtos.View> list(AuthUser me, String q, Invoice.Status status, Pageable p) {
        Long supplierId = me.isSupplier() ? supplierService.ofUser(me.id()).getId() : null;
        return PageResponse.of(invoices.search(supplierId, q, status, p), i -> view(i, !me.isSupplier()));
    }

    @Transactional(readOnly = true)
    public InvoiceDtos.View get(AuthUser me, Long id) {
        return view(accessible(me, id), !me.isSupplier());
    }

    @Transactional(readOnly = true)
    public Invoice accessible(AuthUser me, Long id) {
        Invoice inv = find(id);
        if (me.isSupplier() && !inv.getSupplierId().equals(supplierService.ofUser(me.id()).getId())) {
            throw ApiException.notFound("Invoice");
        }
        return inv;
    }

    /** Human correction of extracted values. Validation must run again afterwards. */
    public InvoiceDtos.View correct(AuthUser me, Long id, InvoiceDtos.Data data) {
        Invoice inv = open(id);
        apply(inv, data);
        inv.setExtractionSource(Invoice.Source.MANUAL);
        inv.setStatus(Invoice.Status.PENDING_REVIEW);
        inv.getAnomalies().clear();
        audit.record(me.id(), "INVOICE_CORRECTED", "INVOICE", id, "total " + inv.getTotalAmount());
        invoices.flush();
        return view(inv, true);
    }

    public InvoiceDtos.View validate(AuthUser me, Long id) {
        Invoice inv = open(id);
        List<InvoiceRules.Finding> findings = check(inv);
        replaceAnomalies(inv, findings);
        boolean flagged = findings.stream().anyMatch(f -> f.severity() != InvoiceRules.Severity.LOW);
        inv.setStatus(flagged ? Invoice.Status.FLAGGED : Invoice.Status.VALIDATED);
        audit.record(me.id(), "INVOICE_VALIDATED", "INVOICE", id, inv.getStatus() + ", findings " + findings.size());
        invoices.flush();
        return view(inv, true);
    }

    /** Only a person can approve. Hard failures cannot be overridden; soft flags need a written reason. */
    public InvoiceDtos.View approve(AuthUser me, Long id, String comment) {
        Invoice inv = open(id);
        if (inv.getStatus() == Invoice.Status.PENDING_REVIEW) throw ApiException.conflict("Validate the invoice first");
        if (inv.getUploadedBy().equals(me.id())) throw ApiException.forbidden("Someone else must approve your upload");
        if (inv.getPurchaseOrderId() == null) throw ApiException.conflict("No purchase order is linked");
        // Take the lock first, then re-check against the latest committed data.
        PurchaseOrder po = orders.lockById(inv.getPurchaseOrderId()).orElseThrow();
        List<InvoiceRules.Finding> findings = check(inv);
        replaceAnomalies(inv, findings);
        if (inv.getNormalizedNumber() == null || inv.getTotalAmount() == null || inv.getTotalAmount().signum() <= 0) {
            throw ApiException.conflict("Invoice number and a positive total are required");
        }
        if (invoices.approvedDuplicate(inv.getSupplierId(), inv.getNormalizedNumber(), id)) {
            throw ApiException.conflict("An invoice with this number is already approved");
        }
        if (!po.getSupplierId().equals(inv.getSupplierId()) || !po.getStatus().billable()) {
            throw ApiException.conflict("The purchase order cannot be billed by this supplier");
        }
        if (findings.stream().anyMatch(f -> f.type() == InvoiceRules.Type.AMOUNT_EXCEEDS_PO)) {
            throw ApiException.conflict("The invoice exceeds the unbilled value of the purchase order");
        }
        if (findings.stream().anyMatch(f -> f.severity() != InvoiceRules.Severity.LOW)
                && (comment == null || comment.isBlank())) {
            throw ApiException.badRequest("Explain why you are approving a flagged invoice");
        }
        finish(me, inv, Invoice.Status.APPROVED, comment);
        return view(inv, true);
    }

    public InvoiceDtos.View reject(AuthUser me, Long id, String comment) {
        if (comment == null || comment.isBlank()) throw ApiException.badRequest("A reason is required");
        Invoice inv = open(id);
        finish(me, inv, Invoice.Status.REJECTED, comment);
        return view(inv, true);
    }

    private void finish(AuthUser me, Invoice inv, Invoice.Status status, String comment) {
        inv.setStatus(status);
        inv.setReviewedBy(me.id());
        inv.setReviewedAt(Instant.now());
        inv.setReviewComment(comment);
        audit.record(me.id(), "INVOICE_" + status, "INVOICE", inv.getId(), comment);
        notifications.notifyUser(inv.getUploadedBy(), "Invoice " + status,
                "Invoice " + inv.getInvoiceNumber() + " was " + status.name().toLowerCase());
        invoices.flush();
    }

    private List<InvoiceRules.Finding> check(Invoice inv) {
        Supplier s = suppliers.findById(inv.getSupplierId()).orElseThrow();
        PurchaseOrder po = inv.getPoNumber() == null ? null
                : orders.findByPoNumber(inv.getPoNumber().trim().toUpperCase()).orElse(null);
        inv.setPurchaseOrderId(po == null ? null : po.getId());

        InvoiceRules.PurchaseOrder match = po == null ? null : new InvoiceRules.PurchaseOrder(
                po.getStatus().billable(), po.getSupplierId().equals(s.getId()), po.getTotalAmount(),
                invoices.billed(po.getId(), inv.getId()),
                po.getItems().stream().map(i -> new InvoiceRules.Line(i.getItemName(),
                        BigDecimal.valueOf(i.getQuantity()), i.getUnitPrice())).toList());
        var data = new InvoiceRules.Invoice(inv.getInvoiceNumber(), inv.getSupplierName(), inv.getInvoiceDate(),
                inv.getDueDate(), inv.getSubtotal(), inv.getTaxAmount(), inv.getTotalAmount(), inv.getPoNumber(),
                inv.getItems().stream().map(i -> new InvoiceRules.Line(i.getDescription(), i.getQuantity(),
                        i.getUnitPrice())).toList());
        Double average = invoices.averageApproved(s.getId());
        boolean changed = s.getSensitiveChangedAt() != null
                && s.getSensitiveChangedAt().isAfter(Instant.now().minus(Duration.ofDays(30)));
        var context = new InvoiceRules.Context(s.getCompanyName(), match,
                inv.getNormalizedNumber() != null
                        && invoices.duplicateNumber(s.getId(), inv.getNormalizedNumber(), inv.getId()),
                inv.getTotalAmount() != null && inv.getInvoiceDate() != null
                        && invoices.sameAmountAndDate(s.getId(), inv.getTotalAmount(), inv.getInvoiceDate(), inv.getId()),
                average == null ? null : BigDecimal.valueOf(average), changed, props.taxRates(), LocalDate.now());
        return InvoiceRules.evaluate(data, context);
    }

    private void apply(Invoice inv, InvoiceDtos.Data d) {
        inv.setInvoiceNumber(d.invoiceNumber());
        inv.setNormalizedNumber(InvoiceRules.normalizeNumber(d.invoiceNumber()));
        inv.setSupplierName(d.supplierName());
        inv.setInvoiceDate(d.invoiceDate());
        inv.setDueDate(d.dueDate());
        inv.setSubtotal(d.subtotal());
        inv.setTaxAmount(d.taxAmount());
        inv.setTotalAmount(d.totalAmount());
        inv.setPoNumber(d.poNumber());
        inv.getItems().clear();
        if (d.items() != null) d.items().forEach(l -> {
            InvoiceItem item = new InvoiceItem();
            item.setInvoice(inv);
            item.setDescription(l.description());
            item.setQuantity(l.quantity());
            item.setUnitPrice(l.unitPrice());
            inv.getItems().add(item);
        });
    }

    private void replaceAnomalies(Invoice inv, List<InvoiceRules.Finding> findings) {
        inv.getAnomalies().clear();
        findings.forEach(f -> {
            InvoiceAnomaly a = new InvoiceAnomaly();
            a.setInvoice(inv);
            a.setAnomalyType(f.type());
            a.setSeverity(f.severity());
            a.setExplanation(f.explanation());
            a.setRecommendedAction(f.recommendedAction());
            inv.getAnomalies().add(a);
        });
    }

    private Invoice find(Long id) {
        return invoices.findById(id).orElseThrow(() -> ApiException.notFound("Invoice"));
    }

    private Invoice open(Long id) {
        Invoice inv = find(id);
        if (inv.getStatus() == Invoice.Status.APPROVED || inv.getStatus() == Invoice.Status.REJECTED) {
            throw ApiException.conflict("This invoice is already " + inv.getStatus());
        }
        return inv;
    }

    /** Anomaly findings are internal; suppliers see only their own fields and the status. */
    private InvoiceDtos.View view(Invoice i, boolean internal) {
        var data = new InvoiceDtos.Data(i.getInvoiceNumber(), i.getSupplierName(), i.getInvoiceDate(), i.getDueDate(),
                i.getSubtotal(), i.getTaxAmount(), i.getTotalAmount(), i.getPoNumber(),
                i.getItems().stream().map(l -> new InvoiceDtos.Line(l.getDescription(), l.getQuantity(),
                        l.getUnitPrice())).toList());
        List<InvoiceDtos.Anomaly> anomalies = !internal ? List.of() : i.getAnomalies().stream()
                .map(a -> new InvoiceDtos.Anomaly(a.getAnomalyType(), a.getSeverity(), a.getExplanation(),
                        a.getRecommendedAction())).toList();
        return new InvoiceDtos.View(i.getId(), i.getSupplierId(),
                suppliers.findById(i.getSupplierId()).map(Supplier::getCompanyName).orElse(""),
                i.getPurchaseOrderId(), i.getStatus(), i.getExtractionSource(), i.getFileName(), data,
                i.getReviewComment(), i.getReviewedAt(), i.getCreatedAt(), anomalies);
    }
}
