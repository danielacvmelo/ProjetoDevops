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

    @org.springframework.data.jpa.repository.Query("""
            select new br.com.devops.importation.SupplierQuote(h.id, h.supplierId, b.id, b.createdAt,
                    i.unit, i.packaging, i.quantity, h.price)
            from PriceHistory h join ImportItem i on i.id = h.itemId
            join ImportBatch b on b.id = h.importId
            where h.productId = :productId and i.confirmed = true and h.price > 0
            order by b.createdAt desc, b.id desc, h.createdAt desc, h.id desc
            """)
    List<SupplierQuote> supplierQuotes(UUID productId);
}
