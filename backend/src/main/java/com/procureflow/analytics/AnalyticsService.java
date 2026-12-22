package com.procureflow.analytics;

import static com.procureflow.analytics.AnalyticsQueries.*;

import com.procureflow.domain.InvoiceRules;
import com.procureflow.domain.SupplierScoring;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only reporting. Also the only data source the AI tools can reach. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalyticsService {
    private final JdbcTemplate jdbc;

    public Map<String, Object> overview() {
        Map<String, Object> out = new LinkedHashMap<>(jdbc.queryForMap(OVERVIEW));
        out.put("purchase_orders_by_status", jdbc.queryForList(PO_BY_STATUS));
        return out;
    }

    public List<Map<String, Object>> spending(int months) {
        return jdbc.queryForList(SPENDING, Math.max(1, Math.min(months, 36)));
    }

    public List<Map<String, Object>> supplierPerformance() {
        return jdbc.queryForList(SUPPLIER_PERFORMANCE);
    }

    public List<SupplierScoring.Recommendation> recommend(String item, int limit) {
        String like = "%" + item.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
        var metrics = jdbc.query(RECOMMENDATION, (rs, n) -> new SupplierScoring.Metrics(
                rs.getLong("id"), rs.getString("company_name"), number(rs.getObject("avg_price")),
                number(rs.getObject("on_time")), number(rs.getObject("quality")), number(rs.getObject("rating")),
                number(rs.getObject("reliability"))), like);
        return SupplierScoring.rank(metrics).stream().limit(Math.max(1, Math.min(limit, 20))).toList();
    }

    public List<Map<String, Object>> mismatchedInvoices() {
        return jdbc.queryForList(MISMATCHED_INVOICES);
    }

    public List<Map<String, Object>> pendingOrders() {
        return jdbc.queryForList(PENDING_ORDERS);
    }

    public List<Map<String, Object>> invoiceFlags(String invoiceNumber) {
        String n = InvoiceRules.normalizeNumber(invoiceNumber);
        return n == null ? List.of() : jdbc.queryForList(INVOICE_FLAGS, n);
    }

    private static Double number(Object value) {
        return value == null ? null : ((Number) value).doubleValue();
    }
}
