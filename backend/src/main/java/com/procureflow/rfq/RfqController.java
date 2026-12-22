package com.procureflow.rfq;

import com.procureflow.common.*;
import com.procureflow.quotation.QuotationDtos;
import com.procureflow.quotation.QuotationService;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/rfqs")
@RequiredArgsConstructor
public class RfqController {
    private static final String VIEW = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','SUPPLIER')";
    private static final String MANAGE = "hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER')";

    private final RfqService service;
    private final QuotationService quotations;

    @GetMapping
    @PreAuthorize(VIEW)
    public ApiResponse<PageResponse<RfqDtos.Summary>> list(
            @AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Rfq.Status status,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable p) {
        return ApiResponse.ok(service.search(me, q, status, p));
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ApiResponse<RfqDtos.Detail> get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.get(me, id));
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RfqDtos.Detail> create(@AuthenticationPrincipal AuthUser me,
                                              @Valid @RequestBody RfqDtos.Request req) {
        return ApiResponse.ok(service.create(me, req));
    }

    @PutMapping("/{id}")
    @PreAuthorize(MANAGE)
    public ApiResponse<RfqDtos.Detail> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                              @Valid @RequestBody RfqDtos.Request req) {
        return ApiResponse.ok(service.update(me, id, req));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(MANAGE)
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.delete(me, id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize(MANAGE)
    public ApiResponse<RfqDtos.Detail> publish(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.publish(me, id));
    }

    @PostMapping("/{id}/invite-suppliers")
    @PreAuthorize(MANAGE)
    public ApiResponse<RfqDtos.Detail> invite(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                              @Valid @RequestBody RfqDtos.Invite req) {
        return ApiResponse.ok(service.invite(me, id, req.supplierIds()));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize(MANAGE)
    public ApiResponse<RfqDtos.Detail> close(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(service.close(me, id));
    }

    @GetMapping("/{id}/compare")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')")
    public ApiResponse<List<QuotationDtos.Comparison>> compare(@PathVariable Long id) {
        return ApiResponse.ok(quotations.compare(id));
    }
}
