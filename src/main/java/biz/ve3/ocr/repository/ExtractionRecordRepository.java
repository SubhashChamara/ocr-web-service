package biz.ve3.ocr.repository;

import biz.ve3.ocr.entity.ExtractionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExtractionRecordRepository extends JpaRepository<ExtractionRecord, Long> {
    List<ExtractionRecord> findAllByOrderByCreatedAtDesc();
}
