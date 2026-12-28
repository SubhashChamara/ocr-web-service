package biz.ve3.ocr.dto;

public class FieldVerificationDto {
    private String fieldName;
    private String receivedValue;
    private String correctedValue;
    private Boolean isCorrect;

    public FieldVerificationDto() {
    }

    public FieldVerificationDto(String fieldName, String receivedValue, String correctedValue, Boolean isCorrect) {
        this.fieldName = fieldName;
        this.receivedValue = receivedValue;
        this.correctedValue = correctedValue;
        this.isCorrect = isCorrect;
    }

    public String getFieldName() {
        return fieldName;
    }

    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    public String getReceivedValue() {
        return receivedValue;
    }

    public void setReceivedValue(String receivedValue) {
        this.receivedValue = receivedValue;
    }

    public String getCorrectedValue() {
        return correctedValue;
    }

    public void setCorrectedValue(String correctedValue) {
        this.correctedValue = correctedValue;
    }

    public Boolean getIsCorrect() {
        return isCorrect;
    }

    public void setIsCorrect(Boolean isCorrect) {
        this.isCorrect = isCorrect;
    }
}
