package biz.ve3.ocr.dto;

public class VerificationResponse {
    private Long recordId;
    private Double accuracyPercentage;
    private Integer totalFields;
    private Integer correctFields;
    private Integer editedFields;
    private String status;
    private String message;

    public VerificationResponse() {
    }

    public VerificationResponse(Long recordId, Double accuracyPercentage, Integer totalFields, Integer correctFields, Integer editedFields, String status, String message) {
        this.recordId = recordId;
        this.accuracyPercentage = accuracyPercentage;
        this.totalFields = totalFields;
        this.correctFields = correctFields;
        this.editedFields = editedFields;
        this.status = status;
        this.message = message;
    }

    public Long getRecordId() {
        return recordId;
    }

    public void setRecordId(Long recordId) {
        this.recordId = recordId;
    }

    public Double getAccuracyPercentage() {
        return accuracyPercentage;
    }

    public void setAccuracyPercentage(Double accuracyPercentage) {
        this.accuracyPercentage = accuracyPercentage;
    }

    public Integer getTotalFields() {
        return totalFields;
    }

    public void setTotalFields(Integer totalFields) {
        this.totalFields = totalFields;
    }

    public Integer getCorrectFields() {
        return correctFields;
    }

    public void setCorrectFields(Integer correctFields) {
        this.correctFields = correctFields;
    }

    public Integer getEditedFields() {
        return editedFields;
    }

    public void setEditedFields(Integer editedFields) {
        this.editedFields = editedFields;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
