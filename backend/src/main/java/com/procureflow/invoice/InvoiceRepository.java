package com.procureflow.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    @Query("""
            select i from Invoice i
            where (:status is null or i.status = :status)
              and (:supplierId is null or i.supplierId = :supplierId)
              and lower(coalesce(i.invoiceNumber, '')) like lower(concat('%', :q, '%'))
            """)
    Page<Invoice> search(Long supplierId, String q, Invoice.Status status, Pageable pageable);

    @Query("""
            select count(i) > 0 from Invoice i where i.supplierId = :supplierId
              and i.normalizedNumber = :number and i.id <> :selfId and i.status <> :status
            """)
    boolean duplicateNumberQuery(Long supplierId, String number, Long selfId, Invoice.Status status);

    default boolean duplicateNumber(Long supplierId, String number, Long selfId) {
        return duplicateNumberQuery(supplierId, number, selfId, Invoice.Status.REJECTED);
    }

    @Query("""
            select count(i) > 0 from Invoice i where i.supplierId = :supplierId
              and i.normalizedNumber = :number and i.id <> :selfId and i.status = :status
            """)
    boolean approvedDuplicateQuery(Long supplierId, String number, Long selfId, Invoice.Status status);

    default boolean approvedDuplicate(Long supplierId, String number, Long selfId) {
        return approvedDuplicateQuery(supplierId, number, selfId, Invoice.Status.APPROVED);
    }

    @Query("""
            select count(i) > 0 from Invoice i where i.supplierId = :supplierId and i.totalAmount = :total
              and i.invoiceDate = :date and i.id <> :selfId and i.status <> :status
            """)
    boolean sameAmountAndDateQuery(Long supplierId, BigDecimal total, LocalDate date, Long selfId, Invoice.Status status);

    default boolean sameAmountAndDate(Long supplierId, BigDecimal total, LocalDate date, Long selfId) {
        return sameAmountAndDateQuery(supplierId, total, date, selfId, Invoice.Status.REJECTED);
    }

    @Query("""
            select coalesce(sum(i.totalAmount), 0) from Invoice i
            where i.purchaseOrderId = :poId and i.status = :status and i.id <> :selfId
            """)
    BigDecimal billedQuery(Long poId, Long selfId, Invoice.Status status);

    default BigDecimal billed(Long poId, Long selfId) {
        return billedQuery(poId, selfId, Invoice.Status.APPROVED);
    }

    @Query("select avg(i.totalAmount) from Invoice i where i.supplierId = :supplierId and i.status = :status")
    Double averageQuery(Long supplierId, Invoice.Status status);

    default Double averageApproved(Long supplierId) {
        return averageQuery(supplierId, Invoice.Status.APPROVED);
    }
}
