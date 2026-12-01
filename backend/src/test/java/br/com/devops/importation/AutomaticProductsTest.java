package br.com.devops.importation;

import br.com.devops.product.*;
import br.com.devops.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:automatic_products;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AutomaticProductsTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ProductRepository products;
    @Autowired ImportedProducts catalog;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ImportRepository batches;
    @Autowired ImportItemRepository items;
    @Autowired SupplierLinkRepository links;
    @Autowired PriceHistoryRepository history;
    @Autowired SupplierRepository suppliers;
    String supplier;

    @BeforeEach void setup() throws Exception {
        history.deleteAll();
        items.deleteAll();
        var previous = batches.findAll();
        previous.forEach(batch -> batch.duplicateOf = null);
        batches.saveAllAndFlush(previous);
        batches.deleteAll();
        links.deleteAll();
        products.deleteAll();
        suppliers.deleteAll();
        supplier = mapper.readTree(mvc.perform(post("/api/suppliers").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Cadastro automático\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    JsonNode upload(byte[] bytes) throws Exception {
        return mapper.readTree(mvc.perform(multipart("/api/imports").file(new MockMultipartFile("file", "tabela.pdf", "application/pdf", bytes)).param("supplierId", supplier))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test void createsProductsImmediatelyWithoutDuplicatingCommercialPresentations() throws Exception {
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        assertThat(products.count()).isEqualTo(2);
        assertThat(view.get("items").size()).isEqualTo(4);
        assertThat(view.at("/items/0/productId")).isEqualTo(view.at("/items/1/productId"));
        assertThat(view.at("/items/0/reviewRequired").asBoolean()).isTrue();
        Product product = products.findById(UUID.fromString(view.at("/items/0/productId").asText())).orElseThrow();
        assertThat(product.name).isEqualTo("ACUCAR DE COCO");
        assertThat(product.code).isEqualTo("1076");
        assertThat(product.unit).isEqualTo("KG");
        assertThat(product.purchasePrice).isEqualByComparingTo("32");
        assertThat(product.salePrice).isZero();
        assertThat(product.stock).isZero();
        assertThat(product.status).isEqualTo(ProductStatus.Inativo);
        assertThat(product.notes).contains("Preço KG", "Preço Fardo", "1076");
        assertThat(product.imported).isTrue();
        mvc.perform(post("/api/imports/" + view.at("/batch/id").asText() + "/confirm")).andExpect(status().isOk());
        assertThat(history.count()).isZero();
        upload(SupplierPdfTest.pdf(1));
        assertThat(products.count()).isEqualTo(2);
        mvc.perform(post("/api/imports/" + view.at("/batch/id").asText() + "/reprocess"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(4));
        assertThat(products.count()).isEqualTo(2);
    }

    @Test void preservesFieldsAndDoesNotTreatRetailPriceAsStoreSalePrice() {
        ImportItem wholesale = row("N-20", "Produto de teste", "UN", "ATACADO", "12.50");
        wholesale.category = "Naturais";
        wholesale.quantity = new BigDecimal("6");
        wholesale.sourceDetails = "Marca: Marca do documento; NCM: 12345678";
        ImportItem retail = row("N-20", "Produto de teste", "UN", "VAREJO", "18");
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> catalog.assign(List.of(wholesale, retail)));
        assertThat(products.count()).isEqualTo(1);
        Product product = products.findAll().getFirst();
        assertThat(product.category).isEqualTo("Naturais");
        assertThat(product.notes).contains("Quantidade informada: 6", "VAREJO", "18", "Marca do documento", "12345678");
        assertThat(product.salePrice).isZero();
        assertThat(product.stock).isZero();
    }

    @Test void fillsExplicitSalePriceAndPreventsDuplicatesForLongNames() {
        String name = "PRODUTO COM DESCRICAO LONGA ".repeat(8);
        ImportItem cost = row("", name, "UN", "Preço de compra", "10");
        ImportItem sale = row("", name, "UN", "Preço de venda", "17.90");
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> catalog.assign(List.of(cost, sale)));
        assertThat(products.count()).isEqualTo(1);
        Product product = products.findAll().getFirst();
        assertThat(product.name).hasSize(160);
        assertThat(product.notes).contains(name);
        assertThat(product.purchasePrice).isEqualByComparingTo("10");
        assertThat(product.salePrice).isEqualByComparingTo("17.90");
        ImportItem repeated = row("", name, "UN", "Preço de compra", "11");
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> catalog.assign(List.of(repeated)));
        assertThat(products.count()).isEqualTo(1);
        assertThat(repeated.productId).isEqualTo(product.id);
    }

    @Test void createsRecognizedProductWithMissingPriceWithoutInventingAValue() {
        ImportItem item = row("F-20", "Produto sem preço legível", "KG", "Preço KG", "0");
        item.price = null;
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> catalog.assign(List.of(item)));
        assertThat(products.count()).isEqualTo(1);
        Product product = products.findAll().getFirst();
        assertThat(product.code).isEqualTo("F-20");
        assertThat(product.purchasePrice).isZero();
        assertThat(product.notes).contains("não reconhecido");
        assertThat(item.price).isNull();
        assertThat(item.reviewRequired).isTrue();
    }

    @Test void reusesManualProductWithoutOverwritingItsFields() throws Exception {
        String body = """
                {"code":"LOJA-001","name":"ACUCAR DE COCO","category":"Loja","unit":"KG",
                 "purchasePrice":21,"salePrice":49,"stock":7,"minimumStock":2,"status":"Ativo","notes":"Cadastro conferido"}
                """;
        JsonNode manual = mapper.readTree(mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        assertThat(view.at("/items/0/productId").asText()).isEqualTo(manual.get("id").asText());
        assertThat(products.count()).isEqualTo(2);
        Product product = products.findById(UUID.fromString(manual.get("id").asText())).orElseThrow();
        assertThat(product.purchasePrice).isEqualByComparingTo("21");
        assertThat(product.salePrice).isEqualByComparingTo("49");
        assertThat(product.stock).isEqualByComparingTo("7");
        assertThat(product.notes).isEqualTo("Cadastro conferido");
        assertThat(product.imported).isFalse();
    }

    @Test void allowsReviewAndProtectsConfirmedHistoryFromReprocessing() throws Exception {
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        JsonNode item = view.at("/items/0");
        ObjectNode request = mapper.createObjectNode();
        for (String field : List.of("reference", "description", "unit", "packaging", "quantity", "price", "productId")) request.set(field, item.get(field));
        String id = view.at("/batch/id").asText();
        mvc.perform(put("/api/imports/" + id + "/items/" + item.get("id").asText()).contentType(MediaType.APPLICATION_JSON).content(request.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].reviewRequired").value(false));
        mvc.perform(post("/api/imports/" + id + "/confirm")).andExpect(status().isOk());
        assertThat(history.count()).isEqualTo(1);
        mvc.perform(post("/api/imports/" + id + "/reprocess")).andExpect(status().isConflict());
        assertThat(history.count()).isEqualTo(1);
        assertThat(items.count()).isEqualTo(4);
    }

    private ImportItem row(String code, String name, String unit, String packaging, String price) {
        ImportItem item = new ImportItem();
        item.reference = code;
        item.description = name;
        item.unit = unit;
        item.packaging = packaging;
        item.price = new BigDecimal(price);
        return item;
    }
}
