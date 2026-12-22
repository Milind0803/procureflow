package com.procureflow.supplier;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class SupplierDtos {
    private SupplierDtos() {}

    public record Request(
            @NotBlank @Size(max = 160) String companyName,
            @NotBlank @Size(max = 120) String contactPerson,
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 -]{8,20}$", message = "Invalid phone number") String phone,
            @NotBlank @Size(max = 400) String address,
            @NotBlank @Pattern(regexp = "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "Invalid GSTIN") String gstNumber,
            @NotBlank @Pattern(regexp = "^[A-Z]{5}[0-9]{4}[A-Z]$", message = "Invalid PAN") String panNumber,
            @NotBlank @Size(max = 80) String category) {}

    public record StatusChange(@NotNull Supplier.Status status, @Size(max = 400) String reason) {}

    public record View(Long id, String companyName, String contactPerson, String email, String phone, String address,
                       String gstNumber, String panNumber, String category, Supplier.Status status,
                       String statusReason, BigDecimal rating, BigDecimal qualityScore, int ratingCount,
                       Instant createdAt) {
        public static View from(Supplier s) {
            return new View(s.getId(), s.getCompanyName(), s.getContactPerson(), s.getEmail(), s.getPhone(),
                    s.getAddress(), s.getGstNumber(), s.getPanNumber(), s.getCategory(), s.getStatus(),
                    s.getStatusReason(), s.getRating(), s.getQualityScore(), s.getRatingCount(), s.getCreatedAt());
        }
    }

    public record Document(Long id, String docType, String fileName, String contentType, Instant uploadedAt) {
        static Document from(SupplierDocument d) {
            return new Document(d.getId(), d.getDocType(), d.getFileName(), d.getContentType(), d.getUploadedAt());
        }
    }
}
