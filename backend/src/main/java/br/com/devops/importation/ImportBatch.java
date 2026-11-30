package br.com.devops.importation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "imports")
public class ImportBatch {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public UUID id;
    @Column(name = "supplier_id", nullable = false) public UUID supplierId;
    @Column(name = "file_name", nullable = false) public String fileName;
    @Column(nullable = false, length = 64) public String hash;
    @JsonIgnore @Column(name = "file_data", nullable = false) public byte[] fileData;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
    @Column(nullable = false, length = 20) public String status = "PENDENTE";
    @Column(name = "comparison_import_id") public UUID comparisonImportId;
    @Column(name = "duplicate_of") public UUID duplicateOf;
    @Column(name = "item_count", nullable = false) public int itemCount;
    @Column(length = 1000) public String error = "";
    @Column(name = "media_type", nullable = false, length = 100) public String mediaType = "application/pdf";
    @Column(name = "extraction_method", nullable = false, length = 20) public String extractionMethod = "TEXT";
    @Column(name = "extraction_warning", nullable = false, length = 2000) public String extractionWarning = "";
}
