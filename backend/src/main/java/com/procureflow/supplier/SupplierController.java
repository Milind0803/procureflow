package com.procureflow.supplier;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/suppliers")
@RequiredArgsConstructor
public class SupplierController {
    private static final String STAFF = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')";
    private static final String VIEW = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','SUPPLIER')";
    private static final String EDIT = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','SUPPLIER')";

    private final SupplierService service;
    private final FileStorage storage;

    @GetMapping
    @PreAuthorize(STAFF)
    public ApiResponse<PageResponse<SupplierDtos.View>> list(
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String category,
            @RequestParam(required = false) Supplier.Status status,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable p) {
        return ApiResponse.ok(service.search(q, category, status, p));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ApiResponse<SupplierDtos.View> mine(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.mine(me));
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ApiResponse<SupplierDtos.View> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me, id));
    }

    @PostMapping
    @PreAuthorize(EDIT)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierDtos.View> create(@AuthenticationPrincipal AuthUser me,
                                                 @Valid @RequestBody SupplierDtos.Request req) {
        return ApiResponse.ok(service.create(me, req));
    }

    @PutMapping("/{id}")
    @PreAuthorize(EDIT)
    public ApiResponse<SupplierDtos.View> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                 @Valid @RequestBody SupplierDtos.Request req) {
        return ApiResponse.ok(service.update(me, id, req));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER')")
    public ApiResponse<SupplierDtos.View> status(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                 @Valid @RequestBody SupplierDtos.StatusChange req) {
        return ApiResponse.ok(service.changeStatus(me, id, req));
    }

    @GetMapping("/{id}/documents")
    @PreAuthorize(VIEW)
    public ApiResponse<List<SupplierDtos.Document>> documents(@AuthenticationPrincipal AuthUser me,
                                                              @PathVariable Long id) {
        return ApiResponse.ok(service.documents(me, id));
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(EDIT)
    public ApiResponse<SupplierDtos.Document> upload(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                     @RequestParam String docType, @RequestPart MultipartFile file) {
        return ApiResponse.ok(service.upload(me, id, docType, file));
    }

    @GetMapping("/{id}/documents/{docId}")
    @PreAuthorize(VIEW)
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                           @PathVariable Long docId) {
        SupplierDocument d = service.document(me, id, docId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.getFileName()).build().toString())
                .contentType(MediaType.parseMediaType(d.getContentType()))
                .body(storage.read(d.getStorageKey()));
    }
}
