package biz.ve3.ocr.dto;

import java.util.List;

public class SaveVerificationRequest {
    private Long recordId;
    private List<FieldVerificationDto> fields;

    public SaveVerificationRequest() {
    }

    public SaveVerificationRequest(Long recordId, List<FieldVerificationDto> fields) {
        this.recordId = recordId;
        this.fields = fields;
    }

    public Long getRecordId() {
        return recordId;
    }

    public void setRecordId(Long recordId) {
        this.recordId = recordId;
    }

    public List<FieldVerificationDto> getFields() {
        return fields;
    }

    public void setFields(List<FieldVerificationDto> fields) {
        this.fields = fields;
    }
}
