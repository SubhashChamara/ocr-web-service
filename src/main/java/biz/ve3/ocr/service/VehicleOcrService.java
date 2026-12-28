package biz.ve3.ocr.service;

import biz.ve3.ocr.model.ModelUsage;
import biz.ve3.ocr.model.VehicleDetailRecord;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Service
public class VehicleOcrService {

    private final ChatClient geminiChatClient;
    private final ChatClient openAiChatClient;
    private final ChatClient claudeChatClient;

    public VehicleOcrService(
            @Qualifier("googleGenAiChatModel") org.springframework.ai.chat.model.ChatModel googleModel,
            @Qualifier("openAiChatModel") org.springframework.ai.chat.model.ChatModel openAiModel,
            @Qualifier("anthropicChatModel") org.springframework.ai.chat.model.ChatModel claudeModel) {
        this.geminiChatClient = ChatClient.builder(googleModel).build();
        this.openAiChatClient = ChatClient.builder(openAiModel).build();
        this.claudeChatClient = ChatClient.builder(claudeModel)
                .defaultOptions(AnthropicChatOptions.builder()
                        .model("claude-sonnet-5-5")
                        .maxTokens(1000))
                .build();
    }

    public Map<String, Object> extractAndCompare(MultipartFile file) throws IOException {
        Resource imageResource = new ByteArrayResource(file.getBytes());
        String promptText = """
    You are an expert OCR system for Sri Lankan Vehicle Registration
    Certificates (CR books) issued by the Department of Motor Traffic.
    The document may be a phone photo: rotated, skewed, glossy or low light.

    TASK: Read every requested field from the image and return it.
    Always give your best reading of what is printed. Use null ONLY if the
    field is completely absent from the image. Never leave a field null just
    because it is hard to read.

    FIELD RULES:
    - regNo: the vehicle registration number exactly as printed, e.g.
      "WP CAB-1234", "CAB-1234", "65-3021". Keep letters, digits, hyphens and
      the province prefix only if it is printed. Do not add a prefix that is
      not printed.
    - chassisNo and engineNo: copy character by character, uppercase.
      Keep hyphens exactly as printed (e.g. "NZE141-1234567"). Do not add or
      remove characters. Use context to resolve look-alikes:
      digits are far more common in the serial part (0 not O, 1 not I, 8 not B,
      5 not S), while model-code prefixes are letters.
    - make, model, fuelType, year (year of manufacture), engineCapacity,
      vehicleClass, bodyType, dateOfRegistration: copy the printed value.
      For make/fuel, fix only obvious blur artifacts using visual context
      (e.g. "TOYTA" -> "TOYOTA").
    - Ignore stamps, signatures, watermarks, creases and background text.

    CONFIDENCE: For regNo, chassisNo and engineNo also fill
    "high" (clearly legible), "medium" (small doubts) or "low" (guessing some
    characters). A low confidence flag is how you express doubt, not null.
    """;

        // 1. Parallel Call - Gemini
        CompletableFuture<VehicleDetailRecord> geminiFuture = CompletableFuture.supplyAsync(() ->
                geminiChatClient.prompt()
                        .user(u -> u.text(promptText).media(MimeTypeUtils.IMAGE_JPEG, imageResource))
                        .call().entity(VehicleDetailRecord.class)
        );

        // 2. Parallel Call - OpenAI
        CompletableFuture<VehicleDetailRecord> openAiFuture = CompletableFuture.supplyAsync(() ->
                openAiChatClient.prompt()
                        .user(u -> u.text(promptText).media(MimeTypeUtils.IMAGE_JPEG, imageResource))
                        .call().entity(VehicleDetailRecord.class)
        );

        // 3. Parallel Call - Claude
        CompletableFuture<VehicleDetailRecord> claudeFuture = CompletableFuture.supplyAsync(() ->
                claudeChatClient.prompt()
                        .user(u -> u.text(promptText).media(MimeTypeUtils.IMAGE_JPEG, imageResource))
                        .call().entity(VehicleDetailRecord.class)
        );

        // Hold the main thread until all three futures are complete
        CompletableFuture.allOf(geminiFuture, openAiFuture, claudeFuture).join();

        return reconcileThreeModels(geminiFuture.join(), openAiFuture.join(), claudeFuture.join());
    }

    private Map<String, Object> reconcileThreeModels(VehicleDetailRecord gemini, VehicleDetailRecord openai, VehicleDetailRecord claude) {
        Map<String, Object> finalResult = new HashMap<>();
        List<Map<String, Object>> fieldsList = new ArrayList<>();

        boolean overallRequiresReview = false;

        // Get the values from the three models, compare them, and determine the final resolved value for each field along with mismatch status
        // All 35 Fields Execution
        // Consider only the required fields
        overallRequiresReview |= processField("registrationNo", gemini.registrationNo(), openai.registrationNo(), claude.registrationNo(), fieldsList);
        overallRequiresReview |= processField("chassisNo", gemini.chassisNo(), openai.chassisNo(), claude.chassisNo(), fieldsList);
        overallRequiresReview |= processField("engineNo", gemini.engineNo(), openai.engineNo(), claude.engineNo(), fieldsList);
        overallRequiresReview |= processField("cylinderCapacity", gemini.cylinderCapacity(), openai.cylinderCapacity(), claude.cylinderCapacity(), fieldsList);
        overallRequiresReview |= processField("classOfVehicle", gemini.classOfVehicle(), openai.classOfVehicle(), claude.classOfVehicle(), fieldsList);
        overallRequiresReview |= processField("taxationClass", gemini.taxationClass(), openai.taxationClass(), claude.taxationClass(), fieldsList);
        overallRequiresReview |= processField("fuelType", gemini.fuelType(), openai.fuelType(), claude.fuelType(), fieldsList);
        overallRequiresReview |= processField("stateWhereRegistered", gemini.provinceOfRegistration(), openai.provinceOfRegistration(), claude.provinceOfRegistration(), fieldsList);
        overallRequiresReview |= processField("dateOfRegistered", gemini.dateOfRegistration(), openai.dateOfRegistration(), claude.dateOfRegistration(), fieldsList);
        overallRequiresReview |= processField("currentOwner", gemini.currentOwner(), openai.currentOwner(), claude.currentOwner(), fieldsList);
        overallRequiresReview |= processField("absoluteOwner", gemini.absoluteOwner(), openai.absoluteOwner(), claude.absoluteOwner(), fieldsList);

// List field
        overallRequiresReview |= processListField("previousOwners", gemini.previousOwners(), openai.previousOwners(), claude.previousOwners(), fieldsList);

        overallRequiresReview |= processField("make", gemini.make(), openai.make(), claude.make(), fieldsList);
        overallRequiresReview |= processField("model", gemini.model(), openai.model(), claude.model(), fieldsList);
        overallRequiresReview |= processField("color", gemini.color(), openai.color(), claude.color(), fieldsList);
        overallRequiresReview |= processField("yearOfManufacture", gemini.yearOfManufacture(), openai.yearOfManufacture(), claude.yearOfManufacture(), fieldsList);
        overallRequiresReview |= processField("countryOfOrigin", gemini.countryOfOrigin(), openai.countryOfOrigin(), claude.countryOfOrigin(), fieldsList);
        overallRequiresReview |= processField("wheelBase", gemini.wheelBase(), openai.wheelBase(), claude.wheelBase(), fieldsList);
        overallRequiresReview |= processField("seatCapacity", gemini.seatCapacity(), openai.seatCapacity(), claude.seatCapacity(), fieldsList);
        overallRequiresReview |= processField("grossWeight", gemini.grossWeight(), openai.grossWeight(), claude.grossWeight(), fieldsList);
        overallRequiresReview |= processField("unladenWeight", gemini.unladenWeight(), openai.unladenWeight(), claude.unladenWeight(), fieldsList);
        overallRequiresReview |= processField("bodyType", gemini.bodyType(), openai.bodyType(), claude.bodyType(), fieldsList);
        overallRequiresReview |= processField("overHangBack", gemini.overHangBack(), openai.overHangBack(), claude.overHangBack(), fieldsList);
        overallRequiresReview |= processField("frontTyreSize", gemini.frontTyreSize(), openai.frontTyreSize(), claude.frontTyreSize(), fieldsList);
        overallRequiresReview |= processField("rearTyreSize", gemini.rearTyreSize(), openai.rearTyreSize(), claude.rearTyreSize(), fieldsList);
        overallRequiresReview |= processField("length", gemini.length(), openai.length(), claude.length(), fieldsList);
        overallRequiresReview |= processField("width", gemini.width(), openai.width(), claude.width(), fieldsList);
        overallRequiresReview |= processField("height", gemini.height(), openai.height(), claude.height(), fieldsList);
        overallRequiresReview |= processField("printedDate", gemini.printedDate(), openai.printedDate(), claude.printedDate(), fieldsList);

/*
// Excluded fields

overallRequiresReview |= processField("bookCondition", gemini.bookCondition(), openai.bookCondition(), claude.bookCondition(), fieldsList);
overallRequiresReview |= processField("manufactureDescription", gemini.manufactureDescription(), openai.manufactureDescription(), claude.manufactureDescription(), fieldsList);
overallRequiresReview |= processField("frontRimSize", gemini.frontRimSize(), openai.frontRimSize(), claude.frontRimSize(), fieldsList);
overallRequiresReview |= processField("rearRimSize", gemini.rearRimSize(), openai.rearRimSize(), claude.rearRimSize(), fieldsList);
overallRequiresReview |= processField("frontTyreSingleOrDual", gemini.frontTyreSingleOrDual(), openai.frontTyreSingleOrDual(), claude.frontTyreSingleOrDual(), fieldsList);
overallRequiresReview |= processField("rearTyreSingleOrDual", gemini.rearTyreSingleOrDual(), openai.rearTyreSingleOrDual(), claude.rearTyreSingleOrDual(), fieldsList);
overallRequiresReview |= processField("provinceOfRegistration", gemini.provinceOfRegistration(), openai.provinceOfRegistration(), claude.provinceOfRegistration(), fieldsList);
*/
        finalResult.put("fields", fieldsList);
        finalResult.put("requiresReview", overallRequiresReview);

        return finalResult;
    }

    private boolean processField(String fieldName, String geminiVal, String openAiVal, String claudeVal, List<Map<String, Object>> fieldsList) {
        String v1 = geminiVal != null ? geminiVal.trim().toUpperCase() : "";
        String v2 = openAiVal != null ? openAiVal.trim().toUpperCase() : "";
        String v3 = claudeVal != null ? claudeVal.trim().toUpperCase() : "";

        Map<String, Object> fieldObject = new HashMap<>();
        fieldObject.put("fieldName", fieldName);

        String finalResolvedValue = "";
        boolean isMismatch = false;

        // 1. Majority / Perfect Match Logic
        if (v1.equals(v2) && v2.equals(v3)) {
            finalResolvedValue = v1; // Perfect Match
            isMismatch = false;
        } else if (v1.equals(v2) || v1.equals(v3)) {
            finalResolvedValue = v1; // Gemini wins by majority
            isMismatch = false;
        } else if (v2.equals(v3)) {
            finalResolvedValue = v2; // OpenAI/Claude wins by majority
            isMismatch = false;
        } else {
            finalResolvedValue = v3; //All different, default to Claude but mark as mismatch for review
            isMismatch = true;       // mismatch true to manual review
        }

        fieldObject.put("value", finalResolvedValue);
        fieldObject.put("isMismatch", isMismatch);

        // 2. All values for reference in review
        List<Map<String, String>> alternateValues = new ArrayList<>();

        alternateValues.add(Map.of("model", "Gemini", "value", v1));
        alternateValues.add(Map.of("model", "OpenAI", "value", v2));
        alternateValues.add(Map.of("model", "Claude", "value", v3));

        fieldObject.put("alternateValues", alternateValues);

        fieldsList.add(fieldObject);

        return isMismatch; //Request manual review if there is a mismatch for this field
    }

    private boolean processListField(String fieldName, List<String> gList, List<String> oList, List<String> cList, List<Map<String, Object>> fieldsList) {
        String v1 = gList != null ? String.join(", ", gList).toUpperCase() : "";
        String v2 = oList != null ? String.join(", ", oList).toUpperCase() : "";
        String v3 = cList != null ? String.join(", ", cList).toUpperCase() : "";

        return processField(fieldName, v1, v2, v3, fieldsList);
    }

    // Single Model Extraction Logic
    public Map<String, Object> extractWithSingleModel(MultipartFile file, String modelName) throws IOException {
        Resource imageResource = new ByteArrayResource(file.getBytes());

        // 1. Record use and create Dynamic JSON Schema Format string
        BeanOutputConverter<VehicleDetailRecord> converter = new BeanOutputConverter<>(VehicleDetailRecord.class);

        String basePromptText = """
You are an expert OCR system for Sri Lankan Vehicle Registration
Certificates (CR books) issued by the Department of Motor Traffic.
The document may be a phone photo: rotated, skewed, glossy or low light.

TASK: Read every requested field from the image and return it.
Always give your best reading of what is printed. Use null ONLY if the
field is completely absent from the image. Never leave a field null just
because it is hard to read.

FIELD RULES:
- regNo: the vehicle registration number exactly as printed, e.g. "WP CAB-1234", "CAB-1234", "65-3021". Keep letters, digits, hyphens and the province prefix only if it is printed. Do not add a prefix that is not printed.
- chassisNo and engineNo: copy character by character, uppercase. Keep hyphens exactly as printed (e.g. "NZE141-1234567"). Do not add or remove characters. Use context to resolve look-alikes: digits are far more common in the serial part (0 not O, 1 not I, 8 not B, 5 not S), while model-code prefixes are letters.
- make, model, fuelType, year (year of manufacture), engineCapacity, vehicleClass, bodyType, dateOfRegistration: copy the printed value. For make/fuel, fix only obvious blur artifacts using visual context (e.g. "TOYTA" -> "TOYOTA").
- Ignore stamps, signatures, watermarks, creases and background text.

CONFIDENCE: For regNo, chassisNo and engineNo also fill "high" (clearly legible), "medium" (small doubts) or "low" (guessing some characters). A low confidence flag is how you express doubt, not null.
""";

        // 2. System Prompt and JSON Format instructions and Schema add
        String fullPromptText = basePromptText + "\n\nSTRICT OUTPUT FORMAT:\n" + converter.getFormat();

        ChatClient selectedClient = switch (modelName.toLowerCase().trim()) {
            case "gemini" -> geminiChatClient;
            case "openai" -> openAiChatClient;
            case "claude", "anthropic" -> claudeChatClient;
            default -> throw new IllegalArgumentException("Invalid model name provided: " + modelName);
        };

        String ct = file.getContentType();
        MimeType mime = (ct != null && ct.startsWith("image/"))
                ? MimeTypeUtils.parseMimeType(ct)
                : MimeTypeUtils.IMAGE_JPEG;

        // 3. call
        var responseSpec = selectedClient.prompt()
                .system(fullPromptText)
                .user(u -> u.text("Extract the details from this CR book image according to the format.")
                        .media(mime, imageResource))
                .call();

        // 4. get Data Record Object
        VehicleDetailRecord record = responseSpec.entity(VehicleDetailRecord.class);

        // 5. Metadata/Usage (Tokens/Cost)
        ChatResponse chatResponse = responseSpec.chatResponse();
        Usage usage = (chatResponse != null && chatResponse.getMetadata() != null)
                ? chatResponse.getMetadata().getUsage()
                : null;

        ModelUsage modelUsage = calculateUsage(modelName, usage);

        // 6. Response
        Map<String, Object> result = formatSingleModelResponse(record, modelName);
        result.put("usage", modelUsage);

        return result;
    }

    // Helper Method to Calculate Estimated Cost
    private ModelUsage calculateUsage(String modelName, Usage usage) {
        long pTokens = usage != null && usage.getPromptTokens() != null ? usage.getPromptTokens() : 0;
        long cTokens = usage != null && usage.getCompletionTokens() != null ? usage.getCompletionTokens() : 0;
        long totalTokens = pTokens + cTokens;

        double cost = 0.0;
        String name = modelName.toLowerCase();

        if (name.contains("gemini")) {
            // Gemini 1.5 Flash rates: $0.075/1M input, $0.30/1M output
            cost = (pTokens * 0.000000075) + (cTokens * 0.0000003);
        } else if (name.contains("openai")) {
            // GPT-4o rates: $2.50/1M input, $10.00/1M output
            cost = (pTokens * 0.0000025) + (cTokens * 0.000010);
        } else if (name.contains("claude") || name.contains("anthropic")) {
            // Claude 3.5 Sonnet rates: $3.00/1M input, $15.00/1M output
            cost = (pTokens * 0.0000030) + (cTokens * 0.000015);
        }

        return new ModelUsage(modelName, pTokens, cTokens, totalTokens, cost);
    }

    private Map<String, Object> formatSingleModelResponse(VehicleDetailRecord record, String modelName) {
        Map<String, Object> finalResult = new HashMap<>();
        List<Map<String, Object>> fieldsList = new ArrayList<>();

        if (record != null) {
            addFieldToSingleList("registrationNo", record.registrationNo(), modelName, fieldsList);
            addFieldToSingleList("chassisNo", record.chassisNo(), modelName, fieldsList);
            addFieldToSingleList("engineNo", record.engineNo(), modelName, fieldsList);
            addFieldToSingleList("cylinderCapacity", record.cylinderCapacity(), modelName, fieldsList);
            addFieldToSingleList("classOfVehicle", record.classOfVehicle(), modelName, fieldsList);
            addFieldToSingleList("taxationClass", record.taxationClass(), modelName, fieldsList);
            addFieldToSingleList("fuelType", record.fuelType(), modelName, fieldsList);
            addFieldToSingleList("stateWhereRegistered", record.provinceOfRegistration(), modelName, fieldsList);
            addFieldToSingleList("dateOfRegistered", record.dateOfRegistration(), modelName, fieldsList);
            addFieldToSingleList("currentOwner", record.currentOwner(), modelName, fieldsList);
            addFieldToSingleList("absoluteOwner", record.absoluteOwner(), modelName, fieldsList);
            String prevOwners = record.previousOwners() != null ? String.join(", ", record.previousOwners()) : "";
            addFieldToSingleList("previousOwners", prevOwners, modelName, fieldsList);
            addFieldToSingleList("make", record.make(), modelName, fieldsList);
            addFieldToSingleList("model", record.model(), modelName, fieldsList);
            addFieldToSingleList("color", record.color(), modelName, fieldsList);
            addFieldToSingleList("yearOfManufacture", record.yearOfManufacture(), modelName, fieldsList);
            addFieldToSingleList("countryOfOrigin", record.countryOfOrigin(), modelName, fieldsList);
            addFieldToSingleList("wheelBase", record.wheelBase(), modelName, fieldsList);
            addFieldToSingleList("seatCapacity", record.seatCapacity(), modelName, fieldsList);
            addFieldToSingleList("grossWeight", record.grossWeight(), modelName, fieldsList);
            addFieldToSingleList("unladenWeight", record.unladenWeight(), modelName, fieldsList);
            addFieldToSingleList("bodyType", record.bodyType(), modelName, fieldsList);
            addFieldToSingleList("overHangBack", record.overHangBack(), modelName, fieldsList);
            addFieldToSingleList("frontTyreSize", record.frontTyreSize(), modelName, fieldsList);
            addFieldToSingleList("rearTyreSize", record.rearTyreSize(), modelName, fieldsList);
            addFieldToSingleList("length", record.length(), modelName, fieldsList);
            addFieldToSingleList("width", record.width(), modelName, fieldsList);
            addFieldToSingleList("height", record.height(), modelName, fieldsList);
            addFieldToSingleList("printedDate", record.printedDate(), modelName, fieldsList);


//            addFieldToSingleList("manufactureDescription", record.manufactureDescription(), modelName, fieldsList);
//            addFieldToSingleList("rearRimSize", record.rearRimSize(), modelName, fieldsList);
//            addFieldToSingleList("frontTyreSingleOrDual", record.frontTyreSingleOrDual(), modelName, fieldsList);
//            addFieldToSingleList("rearTyreSingleOrDual", record.rearTyreSingleOrDual(), modelName, fieldsList);
//            addFieldToSingleList("provinceOfRegistration", record.provinceOfRegistration(), modelName, fieldsList);
        }

        finalResult.put("fields", fieldsList);
        finalResult.put("requiresReview", false); // Single model
        finalResult.put("executedModel", modelName);

        return finalResult;
    }

    private void addFieldToSingleList(String fieldName, String value, String modelName, List<Map<String, Object>> fieldsList) {
        String val = value != null ? value.trim().toUpperCase() : "";

        Map<String, Object> fieldObject = new HashMap<>();
        fieldObject.put("fieldName", fieldName);
        fieldObject.put("value", val);
        fieldObject.put("isMismatch", false);

        List<Map<String, String>> alternateValues = new ArrayList<>();
        alternateValues.add(Map.of("model", modelName, "value", val));

        fieldObject.put("alternateValues", alternateValues);
        fieldsList.add(fieldObject);
    }
}