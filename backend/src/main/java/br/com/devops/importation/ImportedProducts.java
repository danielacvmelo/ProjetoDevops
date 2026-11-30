package br.com.devops.importation;

import br.com.devops.product.*;
import br.com.devops.shared.Text;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class ImportedProducts {
    private final ProductRepository products;
    private final EntityManager entityManager;

    public ImportedProducts(ProductRepository products, EntityManager entityManager) {
        this.products = products;
        this.entityManager = entityManager;
    }

    public void assign(List<ImportItem> rows) {
        entityManager.find(CatalogLock.class, 1, LockModeType.PESSIMISTIC_WRITE);
        Map<String, List<Product>> names = new HashMap<>();
        Set<UUID> created = new HashSet<>();
        for (Product product : products.findAll()) names.computeIfAbsent(normalize(product.name), key -> new ArrayList<>()).add(product);
        for (ImportItem item : rows) {
            if (item.productId != null) {
                products.findById(item.productId).filter(product -> product.imported && product.status == ProductStatus.Inativo)
                        .filter(product -> normalize(product.name).equals(normalize(item.description)))
                        .ifPresent(product -> {
                            if (product.unit.isBlank()) product.unit = item.unit;
                            if (product.category.isBlank()) product.category = item.category;
                            if (item.price != null && item.price.signum() > 0) {
                                if (!sale(item) && product.purchasePrice.signum() == 0) product.purchasePrice = item.price;
                                if (sale(item) && product.salePrice.signum() == 0) product.salePrice = item.price;
                            }
                        });
                continue;
            }
            if (item.description.isBlank() || item.packaging.isBlank() || (item.price != null && item.price.signum() < 0)) continue;
            if (item.price == null && item.reference.isBlank() && item.unit.isBlank() && item.category.isBlank()) continue;
            item.reviewRequired = true;
            if (item.extractionWarning.isBlank()) item.extractionWarning = "Produto identificado automaticamente. Confira os campos antes de confirmar.";
            String name = normalize(item.description), unit = normalize(item.unit);
            String identity = name.length() + ":" + name + unit.length() + ":" + unit;
            String importKey = ImportService.hash(identity.getBytes(StandardCharsets.UTF_8));
            var previous = products.findByImportKey(importKey);
            if (previous.isPresent()) {
                item.productId = previous.get().id;
                continue;
            }
            List<Product> candidates = names.getOrDefault(name, List.of());
            List<Product> matching = unit.isEmpty() ? candidates : candidates.stream().filter(product -> normalize(product.unit).equals(unit)).toList();
            if (matching.isEmpty() && !unit.isEmpty()) matching = candidates.stream()
                    .filter(product -> product.imported && product.status == ProductStatus.Inativo && product.unit.isBlank()).toList();
            if (matching.size() > 1) {
                item.reviewRequired = true;
                item.extractionWarning = "Há mais de um produto com essa identificação. Escolha o produto interno na conferência.";
                continue;
            }
            Product product;
            if (matching.size() == 1) {
                product = matching.getFirst();
                if (product.imported && product.status == ProductStatus.Inativo && product.unit.isBlank()) product.unit = item.unit;
            } else {
                product = new Product();
                product.code = item.reference.isBlank() ? "IMP-" + ImportService.hash(identity.getBytes(StandardCharsets.UTF_8)).substring(0, 24).toUpperCase(Locale.ROOT) : item.reference;
                if (products.existsByCodeKey(Text.normalize(product.code))) product.code = "IMP-" + ImportService.hash(identity.getBytes(StandardCharsets.UTF_8)).substring(0, 24).toUpperCase(Locale.ROOT);
                if (products.existsByCodeKey(Text.normalize(product.code))) product.code = "IMP-" + UUID.randomUUID();
                product.codeKey = Text.normalize(product.code);
                product.name = item.description.substring(0, Math.min(160, item.description.length()));
                product.unit = item.unit;
                product.category = item.category;
                product.purchasePrice = sale(item) || item.price == null ? BigDecimal.ZERO : item.price;
                product.salePrice = sale(item) && item.price != null ? item.price : BigDecimal.ZERO;
                product.stock = BigDecimal.ZERO;
                product.minimumStock = BigDecimal.ZERO;
                product.status = ProductStatus.Inativo;
                product.imported = true;
                product.importKey = importKey;
                product.searchKey = Text.normalize(product.name + " " + product.code);
                product = products.saveAndFlush(product);
                names.computeIfAbsent(name, key -> new ArrayList<>()).add(product);
                item.productCreated = true;
                created.add(product.id);
            }
            item.productId = product.id;
        }
        for (UUID id : created) {
            Product product = products.findById(id).orElseThrow();
            List<ImportItem> sources = rows.stream().filter(item -> id.equals(item.productId)).toList();
            StringBuilder notes = new StringBuilder("Cadastro importado. Confira os dados e complete os campos ausentes.\n");
            for (ImportItem item : sources) {
                if (product.category.isBlank() && !item.category.isBlank()) product.category = item.category;
                if (sale(item) && product.salePrice.signum() == 0 && item.price != null) product.salePrice = item.price;
                if (!sale(item) && product.purchasePrice.signum() == 0 && item.price != null) product.purchasePrice = item.price;
                if (!item.reference.isBlank()) notes.append("Referência: ").append(item.reference).append(". ");
                notes.append(item.description).append(". Apresentação: ").append(item.packaging);
                if (!item.unit.isBlank()) notes.append(". Unidade: ").append(item.unit);
                if (item.quantity != null) notes.append(". Quantidade informada: ").append(item.quantity.toPlainString());
                notes.append(". Preço informado: ").append(item.price == null ? "não reconhecido" : "R$ " + item.price.toPlainString().replace('.', ',')).append(".\n");
                if (!item.sourceDetails.isBlank()) notes.append(item.sourceDetails).append('\n');
            }
            notes.append("Estoque da loja não informado pelo documento. Consulte a importação para conferir a origem dos dados.");
            product.notes = notes.substring(0, Math.min(4000, notes.length()));
        }
    }

    private String normalize(String value) {
        return Text.normalize(value).replaceAll("\\s+", " ");
    }

    private boolean sale(ImportItem item) {
        return Text.normalize(item.packaging).matches(".*\\b(venda|sugerido|sugerida)\\b.*");
    }
}
