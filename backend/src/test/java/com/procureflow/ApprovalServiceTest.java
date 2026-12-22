package com.procureflow;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.procureflow.approval.*;
import com.procureflow.common.ApiException;
import com.procureflow.common.AuditService;
import com.procureflow.notification.NotificationService;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {
    @Mock ApprovalRepository approvals;
    @Mock ApprovalWorkflowRepository workflows;
    @Mock NotificationService notifications;
    @Mock AuditService audit;
    @Mock ApplicationEventPublisher events;
    @InjectMocks ApprovalService service;

    private final AuthUser manager = new AuthUser(2L, "pm@x.com", Set.of(Role.PROCUREMENT_MANAGER));

    private Approval step(long id, Role role, Approval.Status status, long requester) {
        Approval a = new Approval();
        a.setId(id);
        a.setEntityType(Approval.EntityType.PURCHASE_ORDER);
        a.setEntityId(9L);
        a.setStepOrder((int) id);
        a.setRequiredRole(role);
        a.setStatus(status);
        a.setAmount(BigDecimal.TEN);
        a.setRequestedBy(requester);
        return a;
    }

    @Test
    void approvingFirstLevelOpensTheSecondWithoutFinishing() {
        Approval first = step(1, Role.PROCUREMENT_MANAGER, Approval.Status.PENDING, 1);
        Approval second = step(2, Role.FINANCE_MANAGER, Approval.Status.WAITING, 1);
        when(approvals.findById(1L)).thenReturn(Optional.of(first));
        when(approvals.findByEntityTypeAndEntityIdOrderByStepOrder(any(), any())).thenReturn(List.of(first, second));

        service.approve(manager, 1L, "ok");

        assertEquals(Approval.Status.PENDING, second.getStatus());
        verify(events, never()).publishEvent(any(ApprovalDecided.class));
    }

    @Test
    void selfApprovalIsForbidden() {
        when(approvals.findById(1L)).thenReturn(Optional.of(
                step(1, Role.PROCUREMENT_MANAGER, Approval.Status.PENDING, manager.id())));
        ApiException e = assertThrows(ApiException.class, () -> service.approve(manager, 1L, null));
        assertEquals(403, e.status().value());
    }

    @Test
    void wrongRoleIsForbidden() {
        when(approvals.findById(1L)).thenReturn(Optional.of(step(1, Role.FINANCE_MANAGER, Approval.Status.PENDING, 1)));
        assertThrows(ApiException.class, () -> service.approve(manager, 1L, null));
    }

    @Test
    void rejectionNeedsAComment() {
        assertThrows(ApiException.class, () -> service.reject(manager, 1L, " "));
        verifyNoInteractions(approvals);
    }
}
