package com.procureflow.invoice;

import com.procureflow.domain.InvoiceRules;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "invoice_anomalies")
@Getter
@Setter
public class InvoiceAnomaly {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;

    @Enumerated(EnumType.STRING)
    private InvoiceRules.Type anomalyType;

    @Enumerated(EnumType.STRING)
    private InvoiceRules.Severity severity;

    private String explanation;
    private String recommendedAction;
}
