package com.procureflow.rfq;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RfqRepository extends JpaRepository<Rfq, Long> {
    @Query("""
            select r from Rfq r where (:status is null or r.status = :status)
              and lower(r.title) like lower(concat('%', :q, '%'))
            """)
    Page<Rfq> search(String q, Rfq.Status status, Pageable pageable);

    @Query("""
            select r from Rfq r where (:status is null or r.status = :status)
              and lower(r.title) like lower(concat('%', :q, '%'))
              and r.status <> :hidden
              and exists (select 1 from RfqInvitation i where i.rfqId = r.id and i.supplierId = :supplierId)
            """)
    Page<Rfq> searchInvitedQuery(Long supplierId, String q, Rfq.Status status, Rfq.Status hidden, Pageable pageable);

    default Page<Rfq> searchInvited(Long supplierId, String q, Rfq.Status status, Pageable pageable) {
        return searchInvitedQuery(supplierId, q, status, Rfq.Status.DRAFT, pageable);
    }
}
