package biz.ve3.ocr.repository;

import biz.ve3.ocr.entity.FieldRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FieldRecordRepository extends JpaRepository<FieldRecord, Long> {
    List<FieldRecord> findByExtractionRecordId(Long extractionId);
}
