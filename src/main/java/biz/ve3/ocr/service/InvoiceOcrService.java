package biz.ve3.ocr.service;

import biz.ve3.ocr.model.InvoiceDetailRecord;
import biz.ve3.ocr.model.ModelUsage;
import biz.ve3.ocr.util.DocumentImageConverter;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.content.Media;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Service
public class InvoiceOcrService {

    private final ChatClient geminiChatClient;
    private final ChatClient openAiChatClient;
    private final ChatClient claudeChatClient;

    public InvoiceOcrService(
            @Qualifier("googleGenAiChatModel") ChatModel googleModel,
            @Qualifier("openAiChatModel") ChatModel openAiModel,
            @Qualifier("anthropicChatModel") ChatModel claudeModel) {
        this.geminiChatClient = ChatClient.builder(googleModel).build();
        this.openAiChatClient = ChatClient.builder(openAiModel).build();
        this.claudeChatClient = ChatClient.builder(claudeModel)
                .defaultOptions(AnthropicChatOptions.builder()
                        .model("claude-sonnet-5-5")
                        .maxTokens(1500))
                .build();
    }

    public Map<String, Object> extractAndCompare(MultipartFile file) throws IOException {
        // Converts scanned PDFs (single/multi-page) or images into high-resolution Media objects
        List<Media> mediaList = DocumentImageConverter.convertToMediaList(file);
        Media[] mediaArray = mediaList.toArray(new Media[0]);

        BeanOutputConverter<InvoiceDetailRecord> converter = new BeanOutputConverter<>(InvoiceDetailRecord.class);

        String systemPrompt = getBaseInvoicePrompt() + "\n\nSTRICT OUTPUT FORMAT:\n" + converter.getFormat();
        String userPrompt = "Extract all key invoice information from this scanned document according to the schema.";

        // 1. Parallel Call - Gemini
        CompletableFuture<ExtractionResultHolder> geminiFuture = CompletableFuture.supplyAsync(() -> {
            var responseSpec = geminiChatClient.prompt()
                    .system(systemPrompt)
                    .user(u -> u.text(userPrompt).media(mediaArray))
                    .call();
            InvoiceDetailRecord entity = responseSpec.entity(InvoiceDetailRecord.class);
            ChatResponse cr = responseSpec.chatResponse();
            Usage usage = (cr != null && cr.getMetadata() != null) ? cr.getMetadata().getUsage() : null;
            return new ExtractionResultHolder("Gemini", entity, usage);
        });

        // 2. Parallel Call - OpenAI (GPT-4o)
        CompletableFuture<ExtractionResultHolder> openAiFuture = CompletableFuture.supplyAsync(() -> {
            var responseSpec = openAiChatClient.prompt()
                    .system(systemPrompt)
                    .user(u -> u.text(userPrompt).media(mediaArray))
                    .call();
            InvoiceDetailRecord entity = responseSpec.entity(InvoiceDetailRecord.class);
            ChatResponse cr = responseSpec.chatResponse();
            Usage usage = (cr != null && cr.getMetadata() != null) ? cr.getMetadata().getUsage() : null;
            return new ExtractionResultHolder("OpenAI", entity, usage);
        });

        // 3. Parallel Call - Claude
        CompletableFuture<ExtractionResultHolder> claudeFuture = CompletableFuture.supplyAsync(() -> {
            var responseSpec = claudeChatClient.prompt()
                    .system(systemPrompt)
                    .user(u -> u.text(userPrompt).media(mediaArray))
                    .call();
            InvoiceDetailRecord entity = responseSpec.entity(InvoiceDetailRecord.class);
            ChatResponse cr = responseSpec.chatResponse();
            Usage usage = (cr != null && cr.getMetadata() != null) ? cr.getMetadata().getUsage() : null;
            return new ExtractionResultHolder("Claude", entity, usage);
        });

        // Await all three models
        CompletableFuture.allOf(geminiFuture, openAiFuture, claudeFuture).join();

        System.out.println("All models data received.");

        ExtractionResultHolder geminiRes = geminiFuture.join();
        ExtractionResultHolder openAiRes = openAiFuture.join();
        ExtractionResultHolder claudeRes = claudeFuture.join();

        Map<String, Object> finalResult = reconcileThreeModels(geminiRes.record(), openAiRes.record(), claudeRes.record());

        // Aggregate usage and cost across all 3 models
        ModelUsage combinedUsage = aggregateUsage(List.of(
                calculateUsage("Gemini", geminiRes.usage()),
                calculateUsage("OpenAI", openAiRes.usage()),
                calculateUsage("Claude", claudeRes.usage())
        ));
        finalResult.put("usage", combinedUsage);
        finalResult.put("executionMode", "COMPARE");

        return finalResult;
    }

    public Map<String, Object> extractWithSingleModel(MultipartFile file, String modelName) throws IOException {
        // Converts scanned PDFs (single/multi-page) or images into high-resolution Media objects
        List<Media> mediaList = DocumentImageConverter.convertToMediaList(file);
        Media[] mediaArray = mediaList.toArray(new Media[0]);

        BeanOutputConverter<InvoiceDetailRecord> converter = new BeanOutputConverter<>(InvoiceDetailRecord.class);
        String fullPromptText = getBaseInvoicePrompt() + "\n\nSTRICT OUTPUT FORMAT:\n" + converter.getFormat();

        ChatClient selectedClient = switch (modelName.toLowerCase().trim()) {
            case "gemini" -> geminiChatClient;
            case "openai" -> openAiChatClient;
            case "claude", "anthropic" -> claudeChatClient;
            default -> throw new IllegalArgumentException("Invalid model name provided: " + modelName);
        };

        var responseSpec = selectedClient.prompt()
                .system(fullPromptText)
                .user(u -> u.text("Extract all key invoice information from this scanned document strictly as a valid JSON object matching the required schema. Do not include any explanations, markdown wrappers, or reasoning.")
                        .media(mediaArray))
                .call();

        InvoiceDetailRecord record = responseSpec.entity(InvoiceDetailRecord.class);

        ChatResponse chatResponse = responseSpec.chatResponse();
        Usage usage = (chatResponse != null && chatResponse.getMetadata() != null)
                ? chatResponse.getMetadata().getUsage()
                : null;

        ModelUsage modelUsage = calculateUsage(modelName, usage);

        Map<String, Object> result = formatSingleModelResponse(record, modelName);
        result.put("usage", modelUsage);
        result.put("executionMode", "SINGLE");

        return result;
    }

    private Map<String, Object> reconcileThreeModels(InvoiceDetailRecord gemini,
                                                     InvoiceDetailRecord openai,
                                                     InvoiceDetailRecord claude) {
        Map<String, Object> finalResult = new HashMap<>();
        List<Map<String, Object>> fieldsList = new ArrayList<>();
        boolean overallRequiresReview = false;

        // Ensure safe non-null records
        InvoiceDetailRecord g = gemini != null ? gemini : emptyRecord();
        InvoiceDetailRecord o = openai != null ? openai : emptyRecord();
        InvoiceDetailRecord c = claude != null ? claude : emptyRecord();

        // 23 scalar invoice fields
        overallRequiresReview |= processField("invoiceNumber", g.invoiceNumber(), o.invoiceNumber(), c.invoiceNumber(), fieldsList);
        overallRequiresReview |= processField("invoiceDate", g.invoiceDate(), o.invoiceDate(), c.invoiceDate(), fieldsList);
        overallRequiresReview |= processField("dueDate", g.dueDate(), o.dueDate(), c.dueDate(), fieldsList);
        overallRequiresReview |= processField("poNumber", g.poNumber(), o.poNumber(), c.poNumber(), fieldsList);
        overallRequiresReview |= processField("grnNumber", g.grnNumber(), o.grnNumber(), c.grnNumber(), fieldsList);

        overallRequiresReview |= processField("supplierName", g.supplierName(), o.supplierName(), c.supplierName(), fieldsList);
        overallRequiresReview |= processField("supplierAddress", g.supplierAddress(), o.supplierAddress(), c.supplierAddress(), fieldsList);
        overallRequiresReview |= processField("supplierTaxId", g.supplierTaxId(), o.supplierTaxId(), c.supplierTaxId(), fieldsList);
//        overallRequiresReview |= processField("supplierPhone", g.supplierPhone(), o.supplierPhone(), c.supplierPhone(), fieldsList);
//        overallRequiresReview |= processField("supplierEmail", g.supplierEmail(), o.supplierEmail(), c.supplierEmail(), fieldsList);

        overallRequiresReview |= processField("customerName", g.customerName(), o.customerName(), c.customerName(), fieldsList);
        overallRequiresReview |= processField("customerAddress", g.customerAddress(), o.customerAddress(), c.customerAddress(), fieldsList);
        overallRequiresReview |= processField("customerTaxId", g.customerTaxId(), o.customerTaxId(), c.customerTaxId(), fieldsList);

        overallRequiresReview |= processField("subtotal", g.subtotal(), o.subtotal(), c.subtotal(), fieldsList);
        overallRequiresReview |= processField("taxRate", g.taxRate(), o.taxRate(), c.taxRate(), fieldsList);
        overallRequiresReview |= processField("taxAmount", g.taxAmount(), o.taxAmount(), c.taxAmount(), fieldsList);
        overallRequiresReview |= processField("discountAmount", g.discountAmount(), o.discountAmount(), c.discountAmount(), fieldsList);
        overallRequiresReview |= processField("shippingAmount", g.shippingAmount(), o.shippingAmount(), c.shippingAmount(), fieldsList);
        overallRequiresReview |= processField("totalAmount", g.totalAmount(), o.totalAmount(), c.totalAmount(), fieldsList);
        overallRequiresReview |= processField("currency", g.currency(), o.currency(), c.currency(), fieldsList);

//        overallRequiresReview |= processField("paymentTerms", g.paymentTerms(), o.paymentTerms(), c.paymentTerms(), fieldsList);
//        overallRequiresReview |= processField("paymentMethod", g.paymentMethod(), o.paymentMethod(), c.paymentMethod(), fieldsList);
//        overallRequiresReview |= processField("bankAccountNumber", g.bankAccountNumber(), o.bankAccountNumber(), c.bankAccountNumber(), fieldsList);
//        overallRequiresReview |= processField("bankName", g.bankName(), o.bankName(), c.bankName(), fieldsList);

        // Line items list field
        overallRequiresReview |= processListField("lineItems", g.lineItems(), o.lineItems(), c.lineItems(), fieldsList);

        finalResult.put("fields", fieldsList);
        finalResult.put("requiresReview", overallRequiresReview);

        return finalResult;
    }

    private boolean processField(String fieldName, String geminiVal, String openAiVal, String claudeVal, List<Map<String, Object>> fieldsList) {
        String v1 = geminiVal != null ? geminiVal.trim() : "";
        String v2 = openAiVal != null ? openAiVal.trim() : "";
        String v3 = claudeVal != null ? claudeVal.trim() : "";

        Map<String, Object> fieldObject = new HashMap<>();
        fieldObject.put("fieldName", fieldName);

        String finalResolvedValue;
        boolean isMismatch;

        // Case-insensitive comparison for matching, preserving casing
        boolean match12 = v1.equalsIgnoreCase(v2);
        boolean match13 = v1.equalsIgnoreCase(v3);
        boolean match23 = v2.equalsIgnoreCase(v3);

        if (match12 && match23) {
            finalResolvedValue = !v1.isEmpty() ? v1 : (!v2.isEmpty() ? v2 : v3);
            isMismatch = false;
        } else if (match12) {
            finalResolvedValue = v1; // Gemini & OpenAI agree
            isMismatch = false;
        } else if (match13) {
            finalResolvedValue = v1; // Gemini & Claude agree
            isMismatch = false;
        } else if (match23) {
            finalResolvedValue = v2; // OpenAI & Claude agree
            isMismatch = false;
        } else {
            // All 3 models differ: flag for human review, default to Claude
            finalResolvedValue = !v3.isEmpty() ? v3 : (!v1.isEmpty() ? v1 : v2);
            isMismatch = true;
        }

        fieldObject.put("value", finalResolvedValue);
        fieldObject.put("isMismatch", isMismatch);

        List<Map<String, String>> alternateValues = new ArrayList<>();
        alternateValues.add(Map.of("model", "Gemini", "value", v1));
        alternateValues.add(Map.of("model", "OpenAI", "value", v2));
        alternateValues.add(Map.of("model", "Claude", "value", v3));
        fieldObject.put("alternateValues", alternateValues);

        fieldsList.add(fieldObject);

        return isMismatch;
    }

    private boolean processListField(String fieldName, List<String> gList, List<String> oList, List<String> cList, List<Map<String, Object>> fieldsList) {
        String v1 = gList != null ? String.join(" | ", gList) : "";
        String v2 = oList != null ? String.join(" | ", oList) : "";
        String v3 = cList != null ? String.join(" | ", cList) : "";

        return processField(fieldName, v1, v2, v3, fieldsList);
    }

    private Map<String, Object> formatSingleModelResponse(InvoiceDetailRecord record, String modelName) {
        Map<String, Object> finalResult = new HashMap<>();
        List<Map<String, Object>> fieldsList = new ArrayList<>();

        if (record != null) {
            addFieldToSingleList("invoiceNumber", record.invoiceNumber(), modelName, fieldsList);
            addFieldToSingleList("invoiceDate", record.invoiceDate(), modelName, fieldsList);
            addFieldToSingleList("dueDate", record.dueDate(), modelName, fieldsList);
            addFieldToSingleList("poNumber", record.poNumber(), modelName, fieldsList);
            addFieldToSingleList("grnNumber", record.grnNumber(), modelName, fieldsList);

            addFieldToSingleList("supplierName", record.supplierName(), modelName, fieldsList);
            addFieldToSingleList("supplierAddress", record.supplierAddress(), modelName, fieldsList);
            addFieldToSingleList("supplierTaxId", record.supplierTaxId(), modelName, fieldsList);
//            addFieldToSingleList("supplierPhone", record.supplierPhone(), modelName, fieldsList);
//            addFieldToSingleList("supplierEmail", record.supplierEmail(), modelName, fieldsList);

            addFieldToSingleList("customerName", record.customerName(), modelName, fieldsList);
            addFieldToSingleList("customerAddress", record.customerAddress(), modelName, fieldsList);
            addFieldToSingleList("customerTaxId", record.customerTaxId(), modelName, fieldsList);

            addFieldToSingleList("subtotal", record.subtotal(), modelName, fieldsList);
            addFieldToSingleList("taxRate", record.taxRate(), modelName, fieldsList);
            addFieldToSingleList("taxAmount", record.taxAmount(), modelName, fieldsList);
            addFieldToSingleList("discountAmount", record.discountAmount(), modelName, fieldsList);
            addFieldToSingleList("shippingAmount", record.shippingAmount(), modelName, fieldsList);
            addFieldToSingleList("totalAmount", record.totalAmount(), modelName, fieldsList);
            addFieldToSingleList("currency", record.currency(), modelName, fieldsList);

//            addFieldToSingleList("paymentTerms", record.paymentTerms(), modelName, fieldsList);
//            addFieldToSingleList("paymentMethod", record.paymentMethod(), modelName, fieldsList);
//            addFieldToSingleList("bankAccountNumber", record.bankAccountNumber(), modelName, fieldsList);
//            addFieldToSingleList("bankName", record.bankName(), modelName, fieldsList);

            String items = record.lineItems() != null ? String.join(" | ", record.lineItems()) : "";
            addFieldToSingleList("lineItems", items, modelName, fieldsList);
        }

        finalResult.put("fields", fieldsList);
        finalResult.put("requiresReview", false);
        finalResult.put("executedModel", modelName);

        return finalResult;
    }

    private void addFieldToSingleList(String fieldName, String value, String modelName, List<Map<String, Object>> fieldsList) {
        String val = value != null ? value.trim() : "";

        Map<String, Object> fieldObject = new HashMap<>();
        fieldObject.put("fieldName", fieldName);
        fieldObject.put("value", val);
        fieldObject.put("isMismatch", false);

        List<Map<String, String>> alternateValues = new ArrayList<>();
        alternateValues.add(Map.of("model", modelName, "value", val));

        fieldObject.put("alternateValues", alternateValues);
        fieldsList.add(fieldObject);
    }

    private ModelUsage calculateUsage(String modelName, Usage usage) {
        long pTokens = usage != null && usage.getPromptTokens() != null ? usage.getPromptTokens() : 0;
        long cTokens = usage != null && usage.getCompletionTokens() != null ? usage.getCompletionTokens() : 0;
        long totalTokens = pTokens + cTokens;

        double cost = 0.0;
        String name = modelName.toLowerCase();

        if (name.contains("gemini")) {
            cost = (pTokens * 0.000000075) + (cTokens * 0.0000003);
        } else if (name.contains("openai")) {
            cost = (pTokens * 0.0000025) + (cTokens * 0.000010);
        } else if (name.contains("claude") || name.contains("anthropic")) {
            cost = (pTokens * 0.0000030) + (cTokens * 0.000015);
        }

        return new ModelUsage(modelName, pTokens, cTokens, totalTokens, cost);
    }

    private ModelUsage aggregateUsage(List<ModelUsage> usages) {
        long totalPromptTokens = 0;
        long totalCompletionTokens = 0;
        long totalTokens = 0;
        double totalCost = 0.0;

        for (ModelUsage u : usages) {
            if (u != null) {
                totalPromptTokens += u.promptTokens();
                totalCompletionTokens += u.completionTokens();
                totalTokens += u.totalTokens();
                totalCost += u.estimatedCostUsd();
            }
        }

        return new ModelUsage("Compare (Gemini + OpenAI + Claude)",
                totalPromptTokens, totalCompletionTokens, totalTokens, totalCost);
    }

    private InvoiceDetailRecord emptyRecord() {
        return new InvoiceDetailRecord(
                null, null, null, null,
                null, null, null, null, null,
                null, null, null,
                null, null, null, null, null, null,
                Collections.emptyList()
        );
    }

    private String getBaseInvoicePrompt() {
        return """
You are an expert high-precision document OCR and invoice extraction system specializing in scanned PDF invoices and bills.
The document may be a multi-page scanned PDF, a flatbed/photocopier scan, a digital PDF, a tax invoice, receipt, or a phone photo.
It may contain scanner skew, black borders, hole punch marks, staple shadows, faint printer ink, stamps, or watermarks.

TASK:
Accurately extract all printed billing, seller, buyer, monetary, and payment metadata into the requested fields.
Synthesize all pages together if multiple pages are provided (e.g. invoice header and supplier/customer info on page 1, item lines across pages, and totals, taxes, and bank details on the final page).
Extract values faithfully as printed on the document. Do not fabricate, extrapolate, or guess missing numbers.
If a field is completely absent from the entire document, set it to null.

EXTRACTION INSTRUCTIONS:
- invoiceNumber: Exact invoice/bill/receipt number or reference code as printed (e.g., "INV-2024-0091", "No. 8832", "Tax Invoice # 1042").
- invoiceDate & dueDate: Issue date and payment due date. Preserve printed format or normalize to YYYY-MM-DD if clear.
- poNumber: Customer Purchase Order (PO) reference if present.
- supplierName, supplierAddress, supplierTaxId, supplierPhone, supplierEmail: Issuing company/vendor details. Read Tax ID/VAT/TIN exactly.
- customerName, customerAddress, customerTaxId: Recipient/buyer/client details.
- subtotal, taxRate, taxAmount, discountAmount, shippingAmount, totalAmount: Exact numeric amount strings as printed (e.g., "1,250.00", "15%").
- currency: Currency code or symbol (e.g., "USD", "$", "LKR", "EUR", "GBP").
- paymentTerms & paymentMethod: Payment instructions (e.g., "Net 30", "Due on Receipt", "Bank Transfer", "Cheque").
- bankAccountNumber & bankName: Supplier's wire transfer, IBAN, Swift code, or bank account number.
- lineItems: List of purchased goods/services line items with description, quantity, unit price, and line total.
""";
    }

    private record ExtractionResultHolder(String modelName, InvoiceDetailRecord record, Usage usage) {}
}
