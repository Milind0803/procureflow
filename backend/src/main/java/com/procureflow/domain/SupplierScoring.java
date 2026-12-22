package com.procureflow.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Supplier recommendation score, computed only from database facts (never by an LLM).
 * price 30% | delivery 25% | quality 20% | rating 15% | reliability 10%
 * A factor with no history gets a neutral 50 and is named in the explanation.
 */
public final class SupplierScoring {

    private static final double NEUTRAL = 50;

    /** Nullable fields mean "no history". Ratios are 0..1. */
    public record Metrics(Long supplierId, String supplierName, Double avgUnitPrice, Double onTimeRatio,
                          Double qualityScore, Double rating, Double reliabilityRatio) {}

    public record Recommendation(Long supplierId, String supplierName, double score, double priceScore,
                                 double deliveryScore, double qualityScore, double ratingScore,
                                 double reliabilityScore, String explanation) {}

    private SupplierScoring() {}

    public static List<Recommendation> rank(List<Metrics> metrics) {
        Double cheapest = metrics.stream().map(Metrics::avgUnitPrice).filter(p -> p != null && p > 0)
                .min(Double::compare).orElse(null);
        return metrics.stream().map(m -> {
            List<String> missing = new ArrayList<>();
            double price = m.avgUnitPrice() == null || cheapest == null
                    ? neutral(missing, "price") : 100 * cheapest / m.avgUnitPrice();
            double delivery = m.onTimeRatio() == null ? neutral(missing, "delivery") : 100 * m.onTimeRatio();
            double quality = m.qualityScore() == null ? neutral(missing, "quality") : m.qualityScore();
            double rating = m.rating() == null ? neutral(missing, "rating") : m.rating() / 5 * 100;
            double reliability = m.reliabilityRatio() == null
                    ? neutral(missing, "reliability") : 100 * m.reliabilityRatio();
            double score = 0.30 * price + 0.25 * delivery + 0.20 * quality + 0.15 * rating + 0.10 * reliability;
            String explanation = String.format(
                    "Price %.0f, delivery %.0f, quality %.0f, rating %.0f, reliability %.0f (out of 100).",
                    price, delivery, quality, rating, reliability);
            if (!missing.isEmpty()) {
                explanation += " Limited history: neutral value used for " + String.join(", ", missing) + ".";
            }
            return new Recommendation(m.supplierId(), m.supplierName(), QuotationScoring.round(score),
                    QuotationScoring.round(price), QuotationScoring.round(delivery), QuotationScoring.round(quality),
                    QuotationScoring.round(rating), QuotationScoring.round(reliability), explanation);
        }).sorted(Comparator.comparingDouble(Recommendation::score).reversed()).toList();
    }

    private static double neutral(List<String> missing, String factor) {
        missing.add(factor);
        return NEUTRAL;
    }
}
