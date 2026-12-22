package com.procureflow.supplier;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "supplier_documents")
@Getter
@Setter
public class SupplierDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long supplierId;
    private String docType;
    private String fileName;
    private String contentType;
    private String storageKey;
    private Instant uploadedAt = Instant.now();
}
