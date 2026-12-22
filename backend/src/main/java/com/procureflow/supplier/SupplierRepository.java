package com.procureflow.supplier;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    Optional<Supplier> findByUserId(Long userId);

    boolean existsByGstNumber(String gstNumber);

    boolean existsByEmail(String email);

    @Query("""
            select s from Supplier s
            where (:status is null or s.status = :status)
              and lower(s.category) like lower(concat('%', :category, '%'))
              and (lower(s.companyName) like lower(concat('%', :q, '%'))
                   or lower(s.gstNumber) like lower(concat('%', :q, '%')))
            """)
    Page<Supplier> search(String q, String category, Supplier.Status status, Pageable pageable);
}
