package com.procureflow.ai;

import com.procureflow.analytics.AnalyticsService;
import com.procureflow.common.ApiException;
import com.procureflow.common.ApiResponse;
import com.procureflow.domain.SupplierScoring;
import com.procureflow.invoice.InvoiceDtos;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.security.AttemptStore;
import com.procureflow.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER')")
@RequiredArgsConstructor
public class AiController {
    private final AiService ai;
    private final GeminiClient gemini;
    private final AnalyticsService analytics;
    private final InvoiceService invoices;
    private final AttemptStore limiter;

    public record Chat(@NotBlank @Size(max = 2000) String message, @Size(max = 40) List<AiService.Turn> history) {}

    public record Recommend(@NotBlank @Size(max = 160) String item, @Min(1) @Max(20) Integer limit) {}

    public record Analyze(@NotNull Long invoiceId) {}

    public record Analysis(Long invoiceId, List<InvoiceDtos.Anomaly> findings, String aiSummary, String notice) {}

    @PostMapping("/chat")
    public ApiResponse<AiService.Answer> chat(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody Chat req) {
        limit(me);
        return ApiResponse.ok(ai.chat(req.message(), req.history()));
    }

    /** Deterministic: works without an API key and no language model touches the scores. */
    @PostMapping("/supplier-recommendation")
    public ApiResponse<List<SupplierScoring.Recommendation>> recommend(@Valid @RequestBody Recommend req) {
        return ApiResponse.ok(analytics.recommend(req.item(), req.limit() == null ? 5 : req.limit()));
    }

    @PostMapping("/invoice-analysis")
    public ApiResponse<Analysis> analyze(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody Analyze req) {
        var findings = invoices.get(me, req.invoiceId()).anomalies();
        String summary = null;
        if (!findings.isEmpty() && gemini.configured()) {
            limit(me);
            try {
                summary = ai.summarize(findings);
            } catch (ApiException e) {
                summary = null; // the rule findings are still useful on their own
            }
        }
        return ApiResponse.ok(new Analysis(req.invoiceId(), findings, summary,
                "Findings are flags for human review. Run validation first if the list is empty."));
    }

    private void limit(AuthUser me) {
        if (limiter.increment("rl:ai:" + me.id(), Duration.ofMinutes(1)) > 10) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "AI limit reached. Wait a minute.");
        }
    }
}
