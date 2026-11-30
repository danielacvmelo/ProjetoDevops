package br.com.devops.importation;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PriceHistoryRepository extends JpaRepository<PriceHistory, UUID>, JpaSpecificationExecutor<PriceHistory> {
    @org.springframework.data.jpa.repository.Query("""
            select i from PriceHistory h join ImportItem i on i.id = h.itemId
            join ImportBatch b on b.id = h.importId
            where h.supplierId = :supplierId and b.createdAt < :before and h.productId in :products
            order by b.createdAt desc, b.id desc, h.createdAt desc, h.id desc
            """)
    List<ImportItem> previousItems(UUID supplierId, java.time.Instant before, Set<UUID> products);
}
