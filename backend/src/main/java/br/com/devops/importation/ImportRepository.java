package br.com.devops.importation;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportRepository extends JpaRepository<ImportBatch, UUID> {
    Optional<ImportBatch> findFirstBySupplierIdAndHashAndDuplicateOfIsNullAndStatusNotOrderByCreatedAtAsc(UUID supplierId, String hash, String status);
    @org.springframework.data.jpa.repository.Query("""
            select b.id from ImportBatch b where b.supplierId = :supplierId
              and b.status = 'CONCLUIDA' and b.createdAt < :before
            order by b.createdAt desc, b.id desc limit 1
            """)
    Optional<UUID> previousComplete(UUID supplierId, java.time.Instant before);
    List<ImportBatch> findAllByOrderByCreatedAtDesc();
    List<ImportBatch> findBySupplierIdOrderByCreatedAtDesc(UUID supplierId);
}
