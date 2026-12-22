package com.procureflow.po;

import com.procureflow.domain.PoStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    Optional<PurchaseOrder> findByPoNumber(String poNumber);

    Page<PurchaseOrder> findByStatusIn(Collection<PoStatus> statuses, Pageable pageable);

    Page<PurchaseOrder> findBySupplierIdAndStatusIn(Long supplierId, Collection<PoStatus> statuses, Pageable pageable);

    boolean existsByQuotationIdAndStatusNotIn(Long quotationId, Collection<PoStatus> statuses);

    /** Serialises invoice approvals on one PO so two cannot over-bill it together. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PurchaseOrder p where p.id = :id")
    Optional<PurchaseOrder> lockById(Long id);

    @Query(value = "select nextval('po_number_seq')", nativeQuery = true)
    long nextNumber();
}
