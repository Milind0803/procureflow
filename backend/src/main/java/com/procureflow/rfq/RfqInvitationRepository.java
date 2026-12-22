package com.procureflow.rfq;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RfqInvitationRepository extends JpaRepository<RfqInvitation, Long> {
    List<RfqInvitation> findByRfqId(Long rfqId);

    boolean existsByRfqIdAndSupplierId(Long rfqId, Long supplierId);

    void deleteByRfqId(Long rfqId);
}
