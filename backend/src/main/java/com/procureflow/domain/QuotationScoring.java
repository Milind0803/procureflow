package com.procureflow.domain;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * Transparent weighted scoring of competing quotations. Every factor is scaled to 0..100.
 * price 40% | delivery 20% | quality 20% | supplier rating 10% | warranty 10%
 */
public final class QuotationScoring {

    public static final double W_PRICE = 0.40, W_DELIVERY = 0.20, W_QUALITY = 0.20, W_RATING = 0.10, W_WARRANTY = 0.10;

    public record Input(Long quotationId, BigDecimal total, int deliveryDays, double qualityScore,
                        double rating, int warrantyMonths) {}

    public record Result(Long quotationId, double score, double priceScore, double deliveryScore,
                         double qualityScore, double ratingScore, double warrantyScore) {}

    private QuotationScoring() {}

    public static List<Result> rank(List<Input> inputs) {
        if (inputs.isEmpty()) return List.of();
        double minPrice = inputs.stream().mapToDouble(i -> i.total().doubleValue()).min().orElseThrow();
        int minDays = inputs.stream().mapToInt(Input::deliveryDays).min().orElseThrow();
        int maxWarranty = inputs.stream().mapToInt(Input::warrantyMonths).max().orElse(0);

        return inputs.stream().map(i -> {
            double price = 100 * minPrice / i.total().doubleValue();
            double delivery = 100.0 * minDays / i.deliveryDays();
            double rating = i.rating() / 5.0 * 100;
            double warranty = maxWarranty == 0 ? 0 : 100.0 * i.warrantyMonths() / maxWarranty;
            double score = W_PRICE * price + W_DELIVERY * delivery + W_QUALITY * i.qualityScore()
                    + W_RATING * rating + W_WARRANTY * warranty;
            return new Result(i.quotationId(), round(score), round(price), round(delivery),
                    round(i.qualityScore()), round(rating), round(warranty));
        }).sorted(Comparator.comparingDouble(Result::score).reversed()).toList();
    }

    static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
