package com.procureflow.approval;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalWorkflowRepository extends JpaRepository<ApprovalWorkflow, Long> {
    Optional<ApprovalWorkflow> findFirstByEntityTypeAndActiveTrueAndMinAmountLessThanEqualOrderByMinAmountDesc(
            Approval.EntityType type, BigDecimal amount);

    List<ApprovalWorkflow> findByActiveTrueOrderByEntityTypeAscMinAmountAsc();
}
