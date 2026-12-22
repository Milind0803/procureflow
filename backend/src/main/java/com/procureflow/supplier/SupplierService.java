package com.procureflow.supplier;

import com.procureflow.common.*;
import com.procureflow.notification.NotificationService;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional
public class SupplierService {
    private final SupplierRepository suppliers;
    private final SupplierDocumentRepository documents;
    private final FileStorage storage;
    private final AuditService audit;
    private final NotificationService notifications;

    @Transactional(readOnly = true)
    public PageResponse<SupplierDtos.View> search(String q, String category, Supplier.Status status, Pageable p) {
        return PageResponse.of(suppliers.search(q, category, status, p), SupplierDtos.View::from);
    }

    @Transactional(readOnly = true)
    public SupplierDtos.View get(AuthUser me, Long id) {
        return SupplierDtos.View.from(accessible(me, id));
    }

    @Transactional(readOnly = true)
    public SupplierDtos.View mine(AuthUser me) {
        return SupplierDtos.View.from(ofUser(me.id()));
    }

    public Supplier ofUser(Long userId) {
        return suppliers.findByUserId(userId).orElseThrow(() -> ApiException.notFound("Supplier profile"));
    }

    /** A supplier creates their own profile. A procurement manager can add one with no login attached. */
    public SupplierDtos.View create(AuthUser me, SupplierDtos.Request r) {
        if (me.isSupplier() && suppliers.findByUserId(me.id()).isPresent()) {
            throw ApiException.conflict("You already have a supplier profile");
        }
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (suppliers.existsByGstNumber(r.gstNumber())) throw ApiException.conflict("GST number is already registered");
        if (suppliers.existsByEmail(email)) throw ApiException.conflict("Supplier email is already registered");
        Supplier s = new Supplier();
        if (me.isSupplier()) s.setUserId(me.id());
        apply(s, r, email);
        suppliers.save(s);
        audit.record(me.id(), "SUPPLIER_CREATED", "SUPPLIER", s.getId(), s.getCompanyName());
        notifications.notifyRole(Role.PROCUREMENT_MANAGER, "Supplier awaiting verification", s.getCompanyName());
        return SupplierDtos.View.from(s);
    }

    public SupplierDtos.View update(AuthUser me, Long id, SupplierDtos.Request r) {
        Supplier s = accessible(me, id);
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        boolean sensitive = !s.getEmail().equals(email) || !s.getGstNumber().equals(r.gstNumber())
                || !s.getPanNumber().equals(r.panNumber());
        apply(s, r, email);
        if (sensitive) {
            // Changed identity details must be verified again and are flagged on new invoices.
            s.setSensitiveChangedAt(Instant.now());
            if (me.isSupplier()) s.setStatus(Supplier.Status.PENDING);
        }
        audit.record(me.id(), sensitive ? "SUPPLIER_IDENTITY_CHANGED" : "SUPPLIER_UPDATED", "SUPPLIER", id, null);
        return SupplierDtos.View.from(s);
    }

    public SupplierDtos.View changeStatus(AuthUser me, Long id, SupplierDtos.StatusChange req) {
        Supplier s = find(id);
        if (req.status() != Supplier.Status.APPROVED && (req.reason() == null || req.reason().isBlank())) {
            throw ApiException.badRequest("A reason is required for this status");
        }
        s.setStatus(req.status());
        s.setStatusReason(req.reason());
        audit.record(me.id(), "SUPPLIER_" + req.status(), "SUPPLIER", id, req.reason());
        notifications.notifyUser(s.getUserId(), "Supplier status: " + req.status(),
                req.reason() == null ? "Your profile status changed." : req.reason());
        return SupplierDtos.View.from(s);
    }

    public SupplierDtos.Document upload(AuthUser me, Long id, String docType, MultipartFile file) {
        accessible(me, id);
        var stored = storage.store(file);
        SupplierDocument d = new SupplierDocument();
        d.setSupplierId(id);
        d.setDocType(docType.length() > 40 ? docType.substring(0, 40) : docType);
        d.setFileName(stored.fileName());
        d.setContentType(stored.contentType());
        d.setStorageKey(stored.key());
        documents.save(d);
        audit.record(me.id(), "SUPPLIER_DOCUMENT_ADDED", "SUPPLIER", id, stored.fileName());
        return SupplierDtos.Document.from(d);
    }

    @Transactional(readOnly = true)
    public List<SupplierDtos.Document> documents(AuthUser me, Long id) {
        accessible(me, id);
        return documents.findBySupplierId(id).stream().map(SupplierDtos.Document::from).toList();
    }

    @Transactional(readOnly = true)
    public SupplierDocument document(AuthUser me, Long supplierId, Long docId) {
        accessible(me, supplierId);
        return documents.findById(docId).filter(d -> d.getSupplierId().equals(supplierId))
                .orElseThrow(() -> ApiException.notFound("Document"));
    }

    private Supplier find(Long id) {
        return suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Supplier"));
    }

    /** Suppliers reach only their own record; "not found" avoids revealing other ids. */
    private Supplier accessible(AuthUser me, Long id) {
        Supplier s = find(id);
        if (me.isSupplier() && !me.id().equals(s.getUserId())) throw ApiException.notFound("Supplier");
        return s;
    }

    private void apply(Supplier s, SupplierDtos.Request r, String email) {
        s.setCompanyName(r.companyName().trim());
        s.setContactPerson(r.contactPerson().trim());
        s.setEmail(email);
        s.setPhone(r.phone());
        s.setAddress(r.address());
        s.setGstNumber(r.gstNumber());
        s.setPanNumber(r.panNumber());
        s.setCategory(r.category().trim());
    }
}
