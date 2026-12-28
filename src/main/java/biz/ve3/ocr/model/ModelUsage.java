package biz.ve3.ocr.model;

public record ModelUsage(
        String modelName,
        long promptTokens,
        long completionTokens,
        long totalTokens,
        double estimatedCostUsd
) {}