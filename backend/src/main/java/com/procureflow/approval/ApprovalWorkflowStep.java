package com.procureflow.approval;

import com.procureflow.security.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "approval_workflow_steps")
@Getter
@Setter
public class ApprovalWorkflowStep {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workflow_id")
    private ApprovalWorkflow workflow;

    private int stepOrder;

    @Enumerated(EnumType.STRING)
    private Role requiredRole;
}
