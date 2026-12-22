package com.procureflow.approval;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ApprovalController {
    private static final String APPROVER = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')";

    private final ApprovalService service;
    private final ApprovalWorkflowRepository workflows;
    private final AuditService audit;

    public record Comment(@Size(max = 500) String comment) {}

    public record WorkflowRequest(@NotBlank String name, @NotNull Approval.EntityType entityType,
                                  @NotNull @PositiveOrZero BigDecimal minAmount,
                                  @NotEmpty @Size(max = 5) List<@NotNull Role> steps) {}

    public record WorkflowView(Long id, String name, Approval.EntityType entityType, BigDecimal minAmount,
                               List<Role> steps) {
        static WorkflowView from(ApprovalWorkflow w) {
            return new WorkflowView(w.getId(), w.getName(), w.getEntityType(), w.getMinAmount(),
                    w.getSteps().stream().map(ApprovalWorkflowStep::getRequiredRole).toList());
        }
    }

    @GetMapping("/approvals/pending")
    @PreAuthorize(APPROVER)
    public ApiResponse<List<Approval>> pending(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.pendingFor(me));
    }

    @GetMapping("/approvals/history")
    @PreAuthorize(APPROVER)
    public ApiResponse<List<Approval>> history(@RequestParam Approval.EntityType type, @RequestParam Long entityId) {
        return ApiResponse.ok(service.chain(type, entityId));
    }

    @PostMapping("/approvals/{id}/approve")
    @PreAuthorize(APPROVER)
    public ApiResponse<Approval> approve(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                         @Valid @RequestBody Comment body) {
        return ApiResponse.ok(service.approve(me, id, body.comment()));
    }

    @PostMapping("/approvals/{id}/reject")
    @PreAuthorize(APPROVER)
    public ApiResponse<Approval> reject(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                        @Valid @RequestBody Comment body) {
        return ApiResponse.ok(service.reject(me, id, body.comment()));
    }

    @GetMapping("/approval-workflows")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional(readOnly = true)
    public ApiResponse<List<WorkflowView>> list() {
        return ApiResponse.ok(workflows.findByActiveTrueOrderByEntityTypeAscMinAmountAsc().stream()
                .map(WorkflowView::from).toList());
    }

    @PostMapping("/approval-workflows")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional
    public ApiResponse<WorkflowView> create(@AuthenticationPrincipal AuthUser me,
                                            @Valid @RequestBody WorkflowRequest req) {
        if (req.steps().stream().anyMatch(r -> r != Role.PROCUREMENT_MANAGER && r != Role.FINANCE_MANAGER
                && r != Role.SUPER_ADMIN)) {
            throw ApiException.badRequest("Steps must use an approver role");
        }
        // Replace the active workflow with the same threshold; in-flight approvals keep their copied steps.
        workflows.findByActiveTrueOrderByEntityTypeAscMinAmountAsc().stream()
                .filter(w -> w.getEntityType() == req.entityType() && w.getMinAmount().compareTo(req.minAmount()) == 0)
                .forEach(w -> w.setActive(false));
        workflows.flush();
        ApprovalWorkflow w = new ApprovalWorkflow();
        w.setName(req.name());
        w.setEntityType(req.entityType());
        w.setMinAmount(req.minAmount());
        int order = 1;
        for (Role role : req.steps()) {
            ApprovalWorkflowStep s = new ApprovalWorkflowStep();
            s.setWorkflow(w);
            s.setStepOrder(order++);
            s.setRequiredRole(role);
            w.getSteps().add(s);
        }
        workflows.save(w);
        audit.record(me.id(), "WORKFLOW_SAVED", "WORKFLOW", w.getId(), req.steps().toString());
        return ApiResponse.ok(WorkflowView.from(w));
    }
}
