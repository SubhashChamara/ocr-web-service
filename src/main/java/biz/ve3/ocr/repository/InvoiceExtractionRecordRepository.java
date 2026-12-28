package biz.ve3.ocr.repository;

import biz.ve3.ocr.entity.InvoiceExtractionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InvoiceExtractionRecordRepository extends JpaRepository<InvoiceExtractionRecord, Long> {
    List<InvoiceExtractionRecord> findAllByOrderByCreatedAtDesc();
}
