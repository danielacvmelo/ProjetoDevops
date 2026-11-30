package br.com.devops.importation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierQuote(UUID id, UUID supplierId, UUID importId, Instant importedAt,
                            String unit, String packaging, BigDecimal quantity, BigDecimal price) {}
