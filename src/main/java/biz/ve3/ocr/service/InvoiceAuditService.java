package biz.ve3.ocr.service;

import biz.ve3.ocr.dto.DashboardStatsDto;
import biz.ve3.ocr.dto.FieldVerificationDto;
import biz.ve3.ocr.dto.SaveVerificationRequest;
import biz.ve3.ocr.dto.VerificationResponse;
import biz.ve3.ocr.entity.InvoiceExtractionRecord;
import biz.ve3.ocr.entity.InvoiceFieldRecord;
import biz.ve3.ocr.model.ModelUsage;
import biz.ve3.ocr.repository.InvoiceExtractionRecordRepository;
import biz.ve3.ocr.repository.InvoiceFieldRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class InvoiceAuditService {

    private final InvoiceExtractionRecordRepository invoiceExtractionRecordRepository;
    private final InvoiceFieldRecordRepository invoiceFieldRecordRepository;

    public InvoiceAuditService(InvoiceExtractionRecordRepository invoiceExtractionRecordRepository,
                               InvoiceFieldRecordRepository invoiceFieldRecordRepository) {
        this.invoiceExtractionRecordRepository = invoiceExtractionRecordRepository;
        this.invoiceFieldRecordRepository = invoiceFieldRecordRepository;
    }

    @Transactional
    public InvoiceExtractionRecord createInitialRecord(String fileName,
                                                       String modelName,
                                                       String executionMode,
                                                       LocalDateTime requestTime,
                                                       LocalDateTime responseTime,
                                                       ModelUsage usage,
                                                       List<Map<String, Object>> fieldsList) {
        InvoiceExtractionRecord record = new InvoiceExtractionRecord();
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

                InvoiceFieldRecord fieldRecord = new InvoiceFieldRecord(fieldName, receivedVal, receivedVal, false, false);
                record.addField(fieldRecord);
            }
        }

        return invoiceExtractionRecordRepository.save(record);
    }

    @Transactional
    public VerificationResponse updateVerification(SaveVerificationRequest request) {
        InvoiceExtractionRecord record = invoiceExtractionRecordRepository.findById(request.getRecordId())
                .orElseThrow(() -> new IllegalArgumentException("Invoice extraction record not found for ID: " + request.getRecordId()));

        Map<String, InvoiceFieldRecord> existingFieldMap = new HashMap<>();
        for (InvoiceFieldRecord fr : record.getFields()) {
            existingFieldMap.put(fr.getFieldName(), fr);
        }

        int editedCount = 0;
        int correctCount = 0;

        if (request.getFields() != null) {
            for (FieldVerificationDto dto : request.getFields()) {
                InvoiceFieldRecord fr = existingFieldMap.get(dto.getFieldName());
                if (fr == null) {
                    fr = new InvoiceFieldRecord();
                    fr.setFieldName(dto.getFieldName());
                    fr.setReceivedValue(dto.getReceivedValue());
                    record.addField(fr);
                }

                String received = normalize(fr.getReceivedValue());
                String corrected = normalize(dto.getCorrectedValue());

                boolean isDifferent = !Objects.equals(received, corrected);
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

        invoiceExtractionRecordRepository.save(record);

        return new VerificationResponse(
                record.getId(),
                accuracy,
                totalFields,
                correctCount,
                editedCount,
                "VERIFIED",
                "Invoice verification details saved successfully"
        );
    }

    public List<InvoiceExtractionRecord> getAllRecords() {
        return invoiceExtractionRecordRepository.findAllByOrderByCreatedAtDesc();
    }

    public InvoiceExtractionRecord getRecordById(Long id) {
        return invoiceExtractionRecordRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invoice extraction record not found for ID: " + id));
    }

    public DashboardStatsDto getDashboardStats() {
        List<InvoiceExtractionRecord> records = invoiceExtractionRecordRepository.findAll();
        List<InvoiceFieldRecord> allFields = invoiceFieldRecordRepository.findAll();

        DashboardStatsDto stats = new DashboardStatsDto();
        stats.setTotalExtractions(records.size());

        long verifiedCount = records.stream()
                .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()))
                .count();
        stats.setVerifiedExtractions(verifiedCount);

        double avgAccuracy = records.stream()
                .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()) && r.getAccuracyPercentage() != null)
                .mapToDouble(InvoiceExtractionRecord::getAccuracyPercentage)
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

        // 1. Field Accuracy Breakdown (Sorted by lowest accuracy first for optimization)
        Map<String, List<InvoiceFieldRecord>> fieldsByName = allFields.stream()
                .collect(java.util.stream.Collectors.groupingBy(InvoiceFieldRecord::getFieldName));

        List<DashboardStatsDto.FieldAccuracyDto> fieldStats = new ArrayList<>();
        for (Map.Entry<String, List<InvoiceFieldRecord>> entry : fieldsByName.entrySet()) {
            String fieldName = entry.getKey();
            List<InvoiceFieldRecord> list = entry.getValue();
            long total = list.size();
            long corrected = list.stream().filter(f -> Boolean.TRUE.equals(f.getIsDifferent())).count();
            long matched = total - corrected;
            double accuracy = total > 0 ? (matched * 100.0) / total : 100.0;
            accuracy = Math.round(accuracy * 10.0) / 10.0;
            boolean needsOptimization = accuracy < 85.0;

            fieldStats.add(new DashboardStatsDto.FieldAccuracyDto(
                    fieldName, total, matched, corrected, accuracy, needsOptimization
            ));
        }

        fieldStats.sort(Comparator.comparingDouble(DashboardStatsDto.FieldAccuracyDto::getAccuracyPercentage));
        stats.setFieldStats(fieldStats);

        // 2. Model Performance Comparison
        Map<String, List<InvoiceExtractionRecord>> recordsByModel = records.stream()
                .collect(java.util.stream.Collectors.groupingBy(r -> r.getModelName() != null ? r.getModelName() : "Unknown"));

        List<DashboardStatsDto.ModelPerformanceDto> modelStats = new ArrayList<>();
        for (Map.Entry<String, List<InvoiceExtractionRecord>> entry : recordsByModel.entrySet()) {
            String model = entry.getKey();
            List<InvoiceExtractionRecord> list = entry.getValue();
            long count = list.size();
            double modelAvgAccuracy = list.stream()
                    .filter(r -> "VERIFIED".equalsIgnoreCase(r.getStatus()) && r.getAccuracyPercentage() != null)
                    .mapToDouble(InvoiceExtractionRecord::getAccuracyPercentage)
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

            modelStats.add(new DashboardStatsDto.ModelPerformanceDto(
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
