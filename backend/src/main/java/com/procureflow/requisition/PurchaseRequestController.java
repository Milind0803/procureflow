package com.procureflow.requisition;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/purchase-requests")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','EMPLOYEE')")
@RequiredArgsConstructor
public class PurchaseRequestController {
    private final PurchaseRequestService service;

    @GetMapping
    public ApiResponse<PageResponse<PurchaseRequest>> list(
            @AuthenticationPrincipal AuthUser me,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable p) {
        return ApiResponse.ok(service.list(me, p));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PurchaseRequest> create(@AuthenticationPrincipal AuthUser me,
                                               @Valid @RequestBody PurchaseRequestService.Request req) {
        return ApiResponse.ok(service.create(me, req));
    }

    @PostMapping("/{id}/convert")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER')")
    public ApiResponse<Long> convert(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.convertToRfq(me, id));
    }
}
