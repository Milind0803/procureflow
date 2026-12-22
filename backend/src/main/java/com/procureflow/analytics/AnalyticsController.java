package com.procureflow.analytics;

import com.procureflow.common.ApiResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')")
@RequiredArgsConstructor
public class AnalyticsController {
    private final AnalyticsService service;

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview() {
        return ApiResponse.ok(service.overview());
    }

    @GetMapping("/spending")
    public ApiResponse<List<Map<String, Object>>> spending(@RequestParam(defaultValue = "6") int months) {
        return ApiResponse.ok(service.spending(months));
    }

    @GetMapping("/suppliers")
    public ApiResponse<List<Map<String, Object>>> suppliers() {
        return ApiResponse.ok(service.supplierPerformance());
    }
}
