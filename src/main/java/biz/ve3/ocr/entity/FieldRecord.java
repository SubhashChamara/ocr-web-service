package biz.ve3.ocr.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;

@Entity
@Table(name = "ocr_field_records")
public class FieldRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "extraction_id", nullable = false)
    @JsonBackReference
    private ExtractionRecord extractionRecord;

    @Column(name = "field_name", nullable = false)
    private String fieldName;

    @Column(name = "received_value", columnDefinition = "TEXT")
    private String receivedValue;

    @Column(name = "corrected_value", columnDefinition = "TEXT")
    private String correctedValue;

    @Column(name = "is_different")
    private Boolean isDifferent = false;

    @Column(name = "is_correct")
    private Boolean isCorrect = true;

    public FieldRecord() {
    }

    public FieldRecord(String fieldName, String receivedValue, String correctedValue, Boolean isDifferent, Boolean isCorrect) {
        this.fieldName = fieldName;
        this.receivedValue = receivedValue;
        this.correctedValue = correctedValue;
        this.isDifferent = isDifferent != null ? isDifferent : false;
        this.isCorrect = isCorrect != null ? isCorrect : false;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ExtractionRecord getExtractionRecord() {
        return extractionRecord;
    }

    public void setExtractionRecord(ExtractionRecord extractionRecord) {
        this.extractionRecord = extractionRecord;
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

    public Boolean getIsDifferent() {
        return isDifferent;
    }

    public void setIsDifferent(Boolean different) {
        isDifferent = different;
    }

    public Boolean getIsCorrect() {
        return isCorrect;
    }

    public void setIsCorrect(Boolean correct) {
        isCorrect = correct;
    }
}
