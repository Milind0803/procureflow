package com.procureflow.common;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit-logs")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class AuditController {
    private final AuditLogRepository repository;

    @GetMapping
    public ApiResponse<PageResponse<AuditLog>> list(
            @RequestParam(required = false) String entityType,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        var page = entityType == null || entityType.isBlank()
                ? repository.findAll(pageable) : repository.findByEntityType(entityType, pageable);
        return ApiResponse.ok(PageResponse.of(page, a -> a));
    }
}
