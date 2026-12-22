package com.procureflow.invoice;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/invoices")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','SUPPLIER')")
@RequiredArgsConstructor
public class InvoiceController {
    private static final String FINANCE = "hasAnyRole('SUPER_ADMIN','FINANCE_MANAGER')";
    private static final String UPLOAD = "hasAnyRole('SUPER_ADMIN','FINANCE_MANAGER','SUPPLIER')";

    private final InvoiceService service;
    private final FileStorage storage;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(UPLOAD)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InvoiceDtos.View> upload(@AuthenticationPrincipal AuthUser me,
                                                @RequestParam(required = false) Long supplierId,
                                                @RequestPart MultipartFile file) {
        return ApiResponse.ok(service.upload(me, supplierId, file));
    }

    @GetMapping
    public ApiResponse<PageResponse<InvoiceDtos.View>> list(
            @AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Invoice.Status status,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable p) {
        return ApiResponse.ok(service.list(me, q, status, p));
    }

    @GetMapping("/{id}")
    public ApiResponse<InvoiceDtos.View> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me, id));
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        Invoice i = service.accessible(me, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(i.getFileName()).build().toString())
                .contentType(MediaType.parseMediaType(i.getContentType()))
                .body(storage.read(i.getStorageKey()));
    }

    @PutMapping("/{id}")
    @PreAuthorize(FINANCE)
    public ApiResponse<InvoiceDtos.View> correct(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                 @Valid @RequestBody InvoiceDtos.Data data) {
        return ApiResponse.ok(service.correct(me, id, data));
    }

    @PostMapping("/{id}/validate")
    @PreAuthorize(FINANCE)
    public ApiResponse<InvoiceDtos.View> validate(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.validate(me, id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize(FINANCE)
    public ApiResponse<InvoiceDtos.View> approve(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                 @Valid @RequestBody InvoiceDtos.Review r) {
        return ApiResponse.ok(service.approve(me, id, r.comment()));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(FINANCE)
    public ApiResponse<InvoiceDtos.View> reject(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                @Valid @RequestBody InvoiceDtos.Review r) {
        return ApiResponse.ok(service.reject(me, id, r.comment()));
    }
}
