package com.procureflow.po;

import com.procureflow.common.*;
import com.procureflow.domain.PoStatus;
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

@RestController
@RequestMapping("/api/v1/purchase-orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','SUPPLIER')")
@RequiredArgsConstructor
public class PurchaseOrderController {
    private static final String MANAGE = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER')";
    private static final String APPROVE = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')";

    private final PurchaseOrderService service;
    private final PoPdfService pdf;

    @GetMapping
    public ApiResponse<PageResponse<PoDtos.View>> list(
            @AuthenticationPrincipal AuthUser me, @RequestParam(required = false) PoStatus status,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable p) {
        return ApiResponse.ok(service.list(me, status, p));
    }

    @GetMapping("/{id}")
    public ApiResponse<PoDtos.View> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me, id));
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PoDtos.View> create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody PoDtos.Create req) {
        return ApiResponse.ok(service.create(me, req));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize(MANAGE)
    public ApiResponse<PoDtos.View> submit(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.submit(me, id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize(APPROVE)
    public ApiResponse<PoDtos.View> approve(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                            @Valid @RequestBody PoDtos.Comment body) {
        return ApiResponse.ok(service.decide(me, id, true, body.comment()));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(APPROVE)
    public ApiResponse<PoDtos.View> reject(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                           @Valid @RequestBody PoDtos.Comment body) {
        return ApiResponse.ok(service.decide(me, id, false, body.comment()));
    }

    @PostMapping("/{id}/send")
    @PreAuthorize(MANAGE)
    public ApiResponse<PoDtos.View> send(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.send(me, id));
    }

    @PostMapping("/{id}/deliveries")
    @PreAuthorize(MANAGE)
    public ApiResponse<PoDtos.View> deliver(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                            @Valid @RequestBody PoDtos.Deliveries req) {
        return ApiResponse.ok(service.deliver(me, id, req));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(MANAGE)
    public ApiResponse<PoDtos.View> cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                           @Valid @RequestBody PoDtos.Comment body) {
        return ApiResponse.ok(service.cancel(me, id, body.comment()));
    }

    @PostMapping("/{id}/rating")
    @PreAuthorize(MANAGE)
    public ApiResponse<PoDtos.View> rate(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                         @Valid @RequestBody PoDtos.Rating req) {
        return ApiResponse.ok(service.rate(me, id, req));
    }

    @GetMapping("/{id}/history")
    public ApiResponse<List<AuditService.Entry>> history(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.history(me, id));
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        PoDtos.View po = service.get(me, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(po.poNumber() + ".pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf.render(po));
    }
}
