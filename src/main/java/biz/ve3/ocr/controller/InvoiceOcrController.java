package biz.ve3.ocr.controller;

import biz.ve3.ocr.dto.SaveVerificationRequest;
import biz.ve3.ocr.dto.VerificationResponse;
import biz.ve3.ocr.entity.InvoiceExtractionRecord;
import biz.ve3.ocr.model.ModelUsage;
import biz.ve3.ocr.service.InvoiceAuditService;
import biz.ve3.ocr.service.InvoiceOcrService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/invoice")
@CrossOrigin(origins = "*")
public class InvoiceOcrController {

    private final InvoiceOcrService invoiceOcrService;
    private final InvoiceAuditService invoiceAuditService;

    public InvoiceOcrController(InvoiceOcrService invoiceOcrService, InvoiceAuditService invoiceAuditService) {
        this.invoiceOcrService = invoiceOcrService;
        this.invoiceAuditService = invoiceAuditService;
    }

    @PostMapping(value = "/extract", consumes = "multipart/form-data")
    public ResponseEntity<?> extractInvoiceDetails(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("Please upload a valid invoice image or document.");
        }

        LocalDateTime requestTime = LocalDateTime.now();
        try {
            Map<String, Object> result = invoiceOcrService.extractAndCompare(file);
            LocalDateTime responseTime = LocalDateTime.now();

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> fields = (List<Map<String, Object>>) result.get("fields");
            ModelUsage usage = (ModelUsage) result.get("usage");

            InvoiceExtractionRecord record = invoiceAuditService.createInitialRecord(
                    file.getOriginalFilename(),
                    "Compare (Gemini + OpenAI + Claude)",
                    "COMPARE",
                    requestTime,
                    responseTime,
                    usage,
                    fields
            );

            result.put("recordId", record.getId());
            result.put("requestTime", record.getRequestTime());
            result.put("responseTime", record.getResponseTime());
            result.put("durationMs", record.getDurationMs());

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error processing invoice extraction: " + e.getMessage());
        }
    }

    @PostMapping(value = "/extract/{modelName}", consumes = "multipart/form-data")
    public ResponseEntity<?> extractInvoiceDetailsByModel(@RequestParam("file") MultipartFile file,
                                                          @PathVariable String modelName) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("Please upload a valid invoice image or document.");
        }

        LocalDateTime requestTime = LocalDateTime.now();
        try {
            Map<String, Object> result = invoiceOcrService.extractWithSingleModel(file, modelName);
            LocalDateTime responseTime = LocalDateTime.now();

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> fields = (List<Map<String, Object>>) result.get("fields");
            ModelUsage usage = (ModelUsage) result.get("usage");

            InvoiceExtractionRecord record = invoiceAuditService.createInitialRecord(
                    file.getOriginalFilename(),
                    modelName,
                    "SINGLE",
                    requestTime,
                    responseTime,
                    usage,
                    fields
            );

            result.put("recordId", record.getId());
            result.put("requestTime", record.getRequestTime());
            result.put("responseTime", record.getResponseTime());
            result.put("durationMs", record.getDurationMs());

            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error processing invoice extraction: " + e.getMessage());
        }
    }

    @PostMapping("/verify")
    public ResponseEntity<?> saveVerification(@RequestBody SaveVerificationRequest request) {
        if (request == null || request.getRecordId() == null) {
            return ResponseEntity.badRequest().body("Record ID is required for verification.");
        }

        try {
            VerificationResponse response = invoiceAuditService.updateVerification(request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error saving invoice verification: " + e.getMessage());
        }
    }

    @GetMapping("/records")
    public ResponseEntity<?> getAllRecords() {
        try {
            return ResponseEntity.ok(invoiceAuditService.getAllRecords());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error retrieving invoice records: " + e.getMessage());
        }
    }

    @GetMapping("/records/{id}")
    public ResponseEntity<?> getRecordById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(invoiceAuditService.getRecordById(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error retrieving invoice record: " + e.getMessage());
        }
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<?> getDashboardStats() {
        try {
            return ResponseEntity.ok(invoiceAuditService.getDashboardStats());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error retrieving invoice dashboard statistics: " + e.getMessage());
        }
    }
}
