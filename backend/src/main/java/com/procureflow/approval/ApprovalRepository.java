package com.procureflow.approval;

import com.procureflow.security.Role;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalRepository extends JpaRepository<Approval, Long> {
    List<Approval> findByEntityTypeAndEntityIdOrderByStepOrder(Approval.EntityType type, Long entityId);

    List<Approval> findByStatusOrderByIdAsc(Approval.Status status);

    List<Approval> findByStatusAndRequiredRoleInOrderByIdAsc(Approval.Status status, Collection<Role> roles);
}
