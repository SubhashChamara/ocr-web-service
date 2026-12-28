package biz.ve3.ocr.service;

import biz.ve3.ocr.dto.FieldVerificationDto;
import biz.ve3.ocr.dto.SaveVerificationRequest;
import biz.ve3.ocr.dto.VerificationResponse;
import biz.ve3.ocr.entity.ExtractionRecord;
import biz.ve3.ocr.entity.FieldRecord;
import biz.ve3.ocr.model.ModelUsage;
import biz.ve3.ocr.repository.ExtractionRecordRepository;
import biz.ve3.ocr.repository.FieldRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ExtractionAuditService {

    private final ExtractionRecordRepository extractionRecordRepository;
    private final FieldRecordRepository fieldRecordRepository;

    public ExtractionAuditService(ExtractionRecordRepository extractionRecordRepository,
                                  FieldRecordRepository fieldRecordRepository) {
        this.extractionRecordRepository = extractionRecordRepository;
        this.fieldRecordRepository = fieldRecordRepository;
    }

    @Transactional
    public ExtractionRecord createInitialRecord(String fileName,
                                                String modelName,
                                                String executionMode,
                                                LocalDateTime requestTime,
                                                LocalDateTime responseTime,
                                                ModelUsage usage,
                                                List<Map<String, Object>> fieldsList) {
        ExtractionRecord record = new ExtractionRecord();
        record.setFileName(fileName);
        record.setModelName(modelName != null ? modelName : "Unknown");
        record.setExecutionMode(executionMode != null ? executionMode : "SINGLE");
        record.setRequestTime(requestTime);
        record.setResponseTime(responseTime);

        if (requestTime != null && responseTime != null) {
            record.setDurationMs(Duration.between(requestTime, responseTime).toMillis());
        }

        if (usage != null) {
            record.setPromptTokens(usage.promptTokens());
            record.setCompletionTokens(usage.completionTokens());
            record.setTotalTokens(usage.totalTokens());
            record.setEstimatedCostUsd(usage.estimatedCostUsd());
        }

        record.setStatus("EXTRACTED");
        record.setTotalFields(fieldsList != null ? fieldsList.size() : 0);
        record.setCorrectFields(0);
        record.setAccuracyPercentage(0.0);

        if (fieldsList != null) {
            for (Map<String, Object> fieldMap : fieldsList) {
                String fieldName = (String) fieldMap.get("fieldName");
                Object valObj = fieldMap.get("value");
                String receivedVal = valObj != null ? String.valueOf(valObj) : "";

                FieldRecord fieldRecord = new FieldRecord(fieldName, receivedVal, receivedVal, false, false);
                record.addField(fieldRecord);
            }
        }

        return extractionRecordRepository.save(record);
    }

    @Transactional
    public VerificationResponse updateVerification(SaveVerificationRequest request) {
        ExtractionRecord record = extractionRecordRepository.findById(request.getRecordId())
                .orElseThrow(() -> new IllegalArgumentException("Extraction record not found for ID: " + request.getRecordId()));

        Map<String, FieldRecord> existingFieldMap = new HashMap<>();
        for (FieldRecord fr : record.getFields()) {
            existingFieldMap.put(fr.getFieldName(), fr);
        }

        int editedCount = 0;
        int correctCount = 0;

        if (request.getFields() != null) {
            for (FieldVerificationDto dto : request.getFields()) {
                FieldRecord fr = existingFieldMap.get(dto.getFieldName());
                if (fr == null) {
                    fr = new FieldRecord();
                    fr.setFieldName(dto.getFieldName());
                    fr.setReceivedValue(dto.getReceivedValue());
                    record.addField(fr);
                }

                String received = normalize(fr.getReceivedValue());
                String corrected = normalize(dto.getCorrectedValue());

                boolean isDifferent = !Objects.equals(received, corrected);
                // If same after trim, then it matches OCR without correction. If different, user corrected it.
                boolean isCorrect = !isDifferent;

                fr.setCorrectedValue(dto.getCorrectedValue());
                fr.setIsDifferent(isDifferent);
                fr.setIsCorrect(isCorrect);

                if (isDifferent) {
                    editedCount++;
                } else {
                    correctCount++;
                }
            }
        }

        int totalFields = record.getFields().size();
        double accuracy = totalFields > 0 ? ((double) correctCount / totalFields) * 100.0 : 0.0;
        accuracy = Math.round(accuracy * 10.0) / 10.0;

        record.setTotalFields(totalFields);
        record.setCorrectFields(correctCount);
        record.setAccuracyPercentage(accuracy);
        record.setStatus("VERIFIED");

        extractionRecordRepository.save(record);

        return new VerificationResponse(
                record.getId(),
                accuracy,
                totalFields,
                correctCount,
                editedCount,
                "VERIFIED",
                "Verification details saved successfully"
        );
    }

    public List<ExtractionRecord> getAllRecords() {
        return extractionRecordRepository.findAllByOrderByCreatedAtDesc();
    }

    public ExtractionRecord getRecordById(Long id) {
        return extractionRecordRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Extraction record not found for ID: " + id));
    }

    public biz.ve3.ocr.dto.DashboardStatsDto getDashboardStats() {
        List<ExtractionRecord> records = extractionRecordRepository.findAll();
        List<FieldRecord> allFields = fieldRecordRepository.findAll();

        biz.ve3.ocr.dto.DashboardStatsDto stats = new biz.ve3.ocr.dto.DashboardStatsDto();
        stats.setTotalExtractions(records.size());

        long verifiedCount = records.stream()
                .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()))
                .count();
        stats.setVerifiedExtractions(verifiedCount);

        double avgAccuracy = records.stream()
                .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()) && r.getAccuracyPercentage() != null)
                .mapToDouble(ExtractionRecord::getAccuracyPercentage)
                .average()
                .orElse(0.0);
        stats.setOverallAccuracy(Math.round(avgAccuracy * 10.0) / 10.0);

        long totalTokens = records.stream()
                .mapToLong(r -> r.getTotalTokens() != null ? r.getTotalTokens() : 0)
                .sum();
        long promptTokens = records.stream()
                .mapToLong(r -> r.getPromptTokens() != null ? r.getPromptTokens() : 0)
                .sum();
        long completionTokens = records.stream()
                .mapToLong(r -> r.getCompletionTokens() != null ? r.getCompletionTokens() : 0)
                .sum();
        double totalCost = records.stream()
                .mapToDouble(r -> r.getEstimatedCostUsd() != null ? r.getEstimatedCostUsd() : 0.0)
                .sum();
        double avgDuration = records.stream()
                .mapToLong(r -> r.getDurationMs() != null ? r.getDurationMs() : 0)
                .average()
                .orElse(0.0);

        stats.setTotalTokens(totalTokens);
        stats.setPromptTokens(promptTokens);
        stats.setCompletionTokens(completionTokens);
        stats.setTotalCostUsd(Math.round(totalCost * 1000000.0) / 1000000.0);
        stats.setAverageDurationMs(Math.round(avgDuration));

        // 1. Field Accuracy Breakdown (Sorted by lowest accuracy first for developers to optimize)
        Map<String, List<FieldRecord>> fieldsByName = allFields.stream()
                .collect(java.util.stream.Collectors.groupingBy(FieldRecord::getFieldName));

        List<biz.ve3.ocr.dto.DashboardStatsDto.FieldAccuracyDto> fieldStats = new ArrayList<>();
        for (Map.Entry<String, List<FieldRecord>> entry : fieldsByName.entrySet()) {
            String fieldName = entry.getKey();
            List<FieldRecord> list = entry.getValue();
            long total = list.size();
            long corrected = list.stream().filter(f -> Boolean.TRUE.equals(f.getIsDifferent())).count();
            long matched = total - corrected;
            double accuracy = total > 0 ? (matched * 100.0) / total : 100.0;
            accuracy = Math.round(accuracy * 10.0) / 10.0;
            boolean needsOptimization = accuracy < 85.0; // Needs prompt/OCR optimization if under 85%

            fieldStats.add(new biz.ve3.ocr.dto.DashboardStatsDto.FieldAccuracyDto(
                    fieldName, total, matched, corrected, accuracy, needsOptimization
            ));
        }

        // Sort by lowest accuracy first so developers immediately spot problematic fields
        fieldStats.sort(Comparator.comparingDouble(biz.ve3.ocr.dto.DashboardStatsDto.FieldAccuracyDto::getAccuracyPercentage));
        stats.setFieldStats(fieldStats);

        // 2. Model Performance Comparison
        Map<String, List<ExtractionRecord>> recordsByModel = records.stream()
                .collect(java.util.stream.Collectors.groupingBy(r -> r.getModelName() != null ? r.getModelName() : "Unknown"));

        List<biz.ve3.ocr.dto.DashboardStatsDto.ModelPerformanceDto> modelStats = new ArrayList<>();
        for (Map.Entry<String, List<ExtractionRecord>> entry : recordsByModel.entrySet()) {
            String model = entry.getKey();
            List<ExtractionRecord> list = entry.getValue();
            long count = list.size();
            double modelAvgAccuracy = list.stream()
                    .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()) && r.getAccuracyPercentage() != null)
                    .mapToDouble(ExtractionRecord::getAccuracyPercentage)
                    .average()
                    .orElse(0.0);
            double modelAvgDuration = list.stream()
                    .mapToLong(r -> r.getDurationMs() != null ? r.getDurationMs() : 0)
                    .average()
                    .orElse(0.0);
            long modelTokens = list.stream()
                    .mapToLong(r -> r.getTotalTokens() != null ? r.getTotalTokens() : 0)
                    .sum();
            double modelCost = list.stream()
                    .mapToDouble(r -> r.getEstimatedCostUsd() != null ? r.getEstimatedCostUsd() : 0.0)
                    .sum();

            modelStats.add(new biz.ve3.ocr.dto.DashboardStatsDto.ModelPerformanceDto(
                    model, count, Math.round(modelAvgAccuracy * 10.0) / 10.0,
                    Math.round(modelAvgDuration), modelTokens,
                    Math.round(modelCost * 1000000.0) / 1000000.0
            ));
        }
        stats.setModelStats(modelStats);

        return stats;
    }

    private String normalize(String str) {
        return str != null ? str.trim().toUpperCase() : "";
    }
}
