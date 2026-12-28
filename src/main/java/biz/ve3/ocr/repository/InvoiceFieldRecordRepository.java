package biz.ve3.ocr.repository;

import biz.ve3.ocr.entity.InvoiceFieldRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InvoiceFieldRecordRepository extends JpaRepository<InvoiceFieldRecord, Long> {
    List<InvoiceFieldRecord> findByInvoiceExtractionRecordId(Long extractionId);
}
