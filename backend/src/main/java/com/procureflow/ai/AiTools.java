package com.procureflow.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureflow.analytics.AnalyticsService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The allow-list of what the model can do. Every tool is read-only: there is no tool that approves,
 * pays or edits, so prompt injection cannot trigger such an action.
 */
@Component
@RequiredArgsConstructor
public class AiTools {
    private final AnalyticsService data;

    public List<Map<String, Object>> declarations() {
        return List.of(
                tool("recommend_suppliers", "Rank suppliers for a product by price, delivery, quality, rating and reliability. Use for cheapest or best supplier of an item.",
                        "item", "Product name, singular, e.g. laptop"),
                tool("supplier_performance", "Delivery on-time percentage, rating, quality and spend per supplier.", null, null),
                tool("mismatched_invoices", "Invoices that do not match their purchase orders.", null, null),
                tool("monthly_spending", "Committed and invoiced spend for the last 12 months.", null, null),
                tool("pending_purchase_orders", "Purchase orders that are not yet finished.", null, null),
                tool("explain_invoice_flags", "Why a specific invoice was flagged.", "invoice_number", "Invoice number"));
    }

    public Object run(String name, JsonNode args) {
        return switch (name) {
            case "recommend_suppliers" -> data.recommend(args.path("item").asText(""), 5);
            case "supplier_performance" -> data.supplierPerformance();
            case "mismatched_invoices" -> data.mismatchedInvoices();
            case "monthly_spending" -> data.spending(12);
            case "pending_purchase_orders" -> data.pendingOrders();
            case "explain_invoice_flags" -> data.invoiceFlags(args.path("invoice_number").asText(""));
            default -> Map.of("error", "Unknown tool");
        };
    }

    private static Map<String, Object> tool(String name, String description, String param, String paramDescription) {
        if (param == null) return Map.of("name", name, "description", description);
        return Map.of("name", name, "description", description, "parameters", Map.of(
                "type", "OBJECT",
                "properties", Map.of(param, Map.of("type", "STRING", "description", paramDescription)),
                "required", List.of(param)));
    }
}
