package biz.ve3.ocr.dto;

import java.util.List;

public class DashboardStatsDto {
    private long totalExtractions;
    private long verifiedExtractions;
    private double overallAccuracy;
    private long totalTokens;
    private long promptTokens;
    private long completionTokens;
    private double totalCostUsd;
    private double averageDurationMs;

    private List<FieldAccuracyDto> fieldStats;
    private List<ModelPerformanceDto> modelStats;

    public DashboardStatsDto() {
    }

    public long getTotalExtractions() {
        return totalExtractions;
    }

    public void setTotalExtractions(long totalExtractions) {
        this.totalExtractions = totalExtractions;
    }

    public long getVerifiedExtractions() {
        return verifiedExtractions;
    }

    public void setVerifiedExtractions(long verifiedExtractions) {
        this.verifiedExtractions = verifiedExtractions;
    }

    public double getOverallAccuracy() {
        return overallAccuracy;
    }

    public void setOverallAccuracy(double overallAccuracy) {
        this.overallAccuracy = overallAccuracy;
    }

    public long getTotalTokens() {
        return totalTokens;
    }

    public void setTotalTokens(long totalTokens) {
        this.totalTokens = totalTokens;
    }

    public long getPromptTokens() {
        return promptTokens;
    }

    public void setPromptTokens(long promptTokens) {
        this.promptTokens = promptTokens;
    }

    public long getCompletionTokens() {
        return completionTokens;
    }

    public void setCompletionTokens(long completionTokens) {
        this.completionTokens = completionTokens;
    }

    public double getTotalCostUsd() {
        return totalCostUsd;
    }

    public void setTotalCostUsd(double totalCostUsd) {
        this.totalCostUsd = totalCostUsd;
    }

    public double getAverageDurationMs() {
        return averageDurationMs;
    }

    public void setAverageDurationMs(double averageDurationMs) {
        this.averageDurationMs = averageDurationMs;
    }

    public List<FieldAccuracyDto> getFieldStats() {
        return fieldStats;
    }

    public void setFieldStats(List<FieldAccuracyDto> fieldStats) {
        this.fieldStats = fieldStats;
    }

    public List<ModelPerformanceDto> getModelStats() {
        return modelStats;
    }

    public void setModelStats(List<ModelPerformanceDto> modelStats) {
        this.modelStats = modelStats;
    }

    public static class FieldAccuracyDto {
        private String fieldName;
        private long totalOccurrences;
        private long matchedCount;
        private long correctedCount;
        private double accuracyPercentage;
        private boolean needsOptimization;

        public FieldAccuracyDto() {
        }

        public FieldAccuracyDto(String fieldName, long totalOccurrences, long matchedCount, long correctedCount, double accuracyPercentage, boolean needsOptimization) {
            this.fieldName = fieldName;
            this.totalOccurrences = totalOccurrences;
            this.matchedCount = matchedCount;
            this.correctedCount = correctedCount;
            this.accuracyPercentage = accuracyPercentage;
            this.needsOptimization = needsOptimization;
        }

        public String getFieldName() {
            return fieldName;
        }

        public void setFieldName(String fieldName) {
            this.fieldName = fieldName;
        }

        public long getTotalOccurrences() {
            return totalOccurrences;
        }

        public void setTotalOccurrences(long totalOccurrences) {
            this.totalOccurrences = totalOccurrences;
        }

        public long getMatchedCount() {
            return matchedCount;
        }

        public void setMatchedCount(long matchedCount) {
            this.matchedCount = matchedCount;
        }

        public long getCorrectedCount() {
            return correctedCount;
        }

        public void setCorrectedCount(long correctedCount) {
            this.correctedCount = correctedCount;
        }

        public double getAccuracyPercentage() {
            return accuracyPercentage;
        }

        public void setAccuracyPercentage(double accuracyPercentage) {
            this.accuracyPercentage = accuracyPercentage;
        }

        public boolean isNeedsOptimization() {
            return needsOptimization;
        }

        public void setNeedsOptimization(boolean needsOptimization) {
            this.needsOptimization = needsOptimization;
        }
    }

    public static class ModelPerformanceDto {
        private String modelName;
        private long count;
        private double averageAccuracy;
        private double averageDurationMs;
        private long totalTokens;
        private double totalCostUsd;

        public ModelPerformanceDto() {
        }

        public ModelPerformanceDto(String modelName, long count, double averageAccuracy, double averageDurationMs, long totalTokens, double totalCostUsd) {
            this.modelName = modelName;
            this.count = count;
            this.averageAccuracy = averageAccuracy;
            this.averageDurationMs = averageDurationMs;
            this.totalTokens = totalTokens;
            this.totalCostUsd = totalCostUsd;
        }

        public String getModelName() {
            return modelName;
        }

        public void setModelName(String modelName) {
            this.modelName = modelName;
        }

        public long getCount() {
            return count;
        }

        public void setCount(long count) {
            this.count = count;
        }

        public double getAverageAccuracy() {
            return averageAccuracy;
        }

        public void setAverageAccuracy(double averageAccuracy) {
            this.averageAccuracy = averageAccuracy;
        }

        public double getAverageDurationMs() {
            return averageDurationMs;
        }

        public void setAverageDurationMs(double averageDurationMs) {
            this.averageDurationMs = averageDurationMs;
        }

        public long getTotalTokens() {
            return totalTokens;
        }

        public void setTotalTokens(long totalTokens) {
            this.totalTokens = totalTokens;
        }

        public double getTotalCostUsd() {
            return totalCostUsd;
        }

        public void setTotalCostUsd(double totalCostUsd) {
            this.totalCostUsd = totalCostUsd;
        }
    }
}
