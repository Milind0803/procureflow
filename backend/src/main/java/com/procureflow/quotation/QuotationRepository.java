package com.procureflow.quotation;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuotationRepository extends JpaRepository<Quotation, Long> {
    boolean existsByRfqIdAndSupplierId(Long rfqId, Long supplierId);

    List<Quotation> findByRfqId(Long rfqId);

    List<Quotation> findBySupplierIdOrderByIdDesc(Long supplierId);
}
