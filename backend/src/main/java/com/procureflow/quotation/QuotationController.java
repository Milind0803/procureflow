package com.procureflow.quotation;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/quotations")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','SUPPLIER')")
@RequiredArgsConstructor
public class QuotationController {
    private final QuotationService service;

    @PostMapping
    @PreAuthorize("hasRole('SUPPLIER')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<QuotationDtos.View> submit(@AuthenticationPrincipal AuthUser me,
                                                  @Valid @RequestBody QuotationDtos.Request req) {
        return ApiResponse.ok(service.submit(me, req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ApiResponse<QuotationDtos.View> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                  @Valid @RequestBody QuotationDtos.Request req) {
        return ApiResponse.ok(service.update(me, id, req));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ApiResponse<List<QuotationDtos.View>> mine(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.mine(me));
    }

    @GetMapping("/{id}")
    public ApiResponse<QuotationDtos.View> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me, id));
    }

    @GetMapping("/{id}/history")
    public ApiResponse<List<AuditService.Entry>> history(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.history(me, id));
    }

    @PostMapping("/{id}/select")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER')")
    public ApiResponse<QuotationDtos.View> select(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.select(me, id));
    }
}
