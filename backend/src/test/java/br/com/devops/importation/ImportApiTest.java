package br.com.devops.importation;

import br.com.devops.product.ProductRepository;
import br.com.devops.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:imports;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ImportApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PriceHistoryRepository history;
    @Autowired ImportItemRepository items;
    @Autowired ImportRepository batches;
    @Autowired SupplierLinkRepository links;
    @Autowired ProductRepository products;
    @Autowired SupplierRepository suppliers;
    String supplierId;
    String productId;

    @BeforeEach
    void setup() throws Exception {
        history.deleteAll();
        items.deleteAll();
        var previousBatches = batches.findAll();
        previousBatches.forEach(batch -> batch.duplicateOf = null);
        batches.saveAllAndFlush(previousBatches);
        batches.deleteAll();
        links.deleteAll();
        products.deleteAll();
        suppliers.deleteAll();
        supplierId = create("/api/suppliers", "{\"name\":\"Fornecedor de teste\"}");
        productId = create("/api/products", """
                {"code":"INT-01","name":"Produto interno","category":"Naturais","unit":"kg",
                 "purchasePrice":10,"salePrice":50,"stock":2,"minimumStock":1,"status":"Ativo"}
                """);
    }

    String create(String path, String body) throws Exception {
        return mapper.readTree(mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    JsonNode upload(byte[] bytes) throws Exception {
        var file = new MockMultipartFile("file", "tabela.pdf", "application/pdf", bytes);
        return mapper.readTree(mvc.perform(multipart("/api/imports").file(file).param("supplierId", supplierId))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    JsonNode associate(JsonNode view, JsonNode item, String unit, String price) throws Exception {
        ObjectNode request = mapper.createObjectNode();
        for (String field : List.of("reference", "description", "unit", "packaging", "quantity", "price"))
            request.set(field, item.get(field));
        request.put("productId", productId);
        if (unit != null) request.put("unit", unit);
        if (price != null) request.put("price", new BigDecimal(price));
        return mapper.readTree(mvc.perform(put("/api/imports/" + view.at("/batch/id").asText() + "/items/" + item.get("id").asText())
                .contentType(MediaType.APPLICATION_JSON).content(request.toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    JsonNode confirm(String id) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/imports/" + id + "/confirm")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void confirmsFirstSupplierAndKeepsSeparateColumnsAndImmutableHistory() throws Exception {
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        assertThat(view.at("/batch/status").asText()).isEqualTo("PENDENTE");
        for (JsonNode item : view.get("items")) associate(view, item, null, null);
        String id = view.at("/batch/id").asText();
        assertThat(confirm(id).at("/batch/status").asText()).isEqualTo("CONCLUIDA");
        assertThat(history.count()).isEqualTo(4);
        assertThat(history.findAll()).extracting(row -> row.itemKey).doesNotHaveDuplicates();
        confirm(id);
        assertThat(history.count()).isEqualTo(4);
        mvc.perform(put("/api/imports/" + id + "/items/" + view.get("items").get(0).get("id").asText())
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"reference":"x","description":"x","unit":"kg","packaging":"kg","price":10}
                """)).andExpect(status().isConflict());
        mvc.perform(get("/api/imports/" + id + "/file")).andExpect(status().isOk())
                .andExpect(content().bytes(SupplierPdfTest.pdf(1)));
        mvc.perform(get("/api/imports/history").param("importId", id)).andExpect(jsonPath("$.length()").value(4));
        assertThat(products.findById(UUID.fromString(productId)).orElseThrow().salePrice).isEqualByComparingTo("50");
    }

    @Test
    void secondSupplierNeedsManualUnitBeforeConfirmation() throws Exception {
        JsonNode view = upload(SupplierPdfTest.pdf(2));
        for (JsonNode item : view.get("items")) associate(view, item, null, null);
        String id = view.at("/batch/id").asText();
        JsonNode pending = confirm(id);
        assertThat(history.count()).isZero();
        assertThat(pending.get("items").get(0).get("error").asText()).contains("unidade");
        for (JsonNode item : view.get("items")) associate(view, item, "UN", null);
        assertThat(confirm(id).at("/batch/status").asText()).isEqualTo("CONCLUIDA");
        assertThat(history.count()).isEqualTo(4);
    }

    @Test
    void recordsDuplicateAttemptAndKeepsOriginalBytes() throws Exception {
        byte[] bytes = SupplierPdfTest.pdf(1);
        JsonNode original = upload(bytes);
        JsonNode duplicate = upload(bytes);
        assertThat(duplicate.at("/batch/status").asText()).isEqualTo("DUPLICADA");
        assertThat(duplicate.at("/batch/duplicateOf").asText()).isEqualTo(original.at("/batch/id").asText());
        assertThat(batches.count()).isEqualTo(2);
        mvc.perform(post("/api/imports/" + duplicate.at("/batch/id").asText() + "/confirm")).andExpect(status().isConflict());
        assertThat(history.count()).isZero();
    }

    @Test
    void sameFileFromAnotherSupplierIsNotDuplicateAndDoesNotReuseLinks() throws Exception {
        JsonNode first = upload(SupplierPdfTest.pdf(1));
        for (JsonNode item : first.get("items")) associate(first, item, null, null);
        supplierId = create("/api/suppliers", "{\"name\":\"Outro fornecedor\"}");
        JsonNode second = upload(SupplierPdfTest.pdf(1));
        assertThat(second.at("/batch/status").asText()).isEqualTo("PENDENTE");
        assertThat(second.get("items").get(0).get("productId").asText()).isNotBlank().isNotEqualTo(productId);
    }

    @Test
    void recordsInvalidPdfAndBlocksConfirmation() throws Exception {
        JsonNode view = upload("arquivo invalido".getBytes());
        assertThat(view.at("/batch/status").asText()).isEqualTo("FALHA");
        assertThat(batches.count()).isEqualTo(1);
        mvc.perform(post("/api/imports/" + view.at("/batch/id").asText() + "/confirm")).andExpect(status().isConflict());
    }

    @Test
    void zeroAndNegativePricesStayPendingAndCanBeCorrected() throws Exception {
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        for (int index = 0; index < view.get("items").size(); index++)
            associate(view, view.get("items").get(index), null, index == 0 ? "0" : index == 1 ? "-1" : null);
        JsonNode partial = confirm(view.at("/batch/id").asText());
        assertThat(partial.at("/batch/status").asText()).isEqualTo("PARCIAL");
        assertThat(history.count()).isEqualTo(2);
        associate(partial, partial.get("items").get(0), null, "32");
        associate(partial, partial.get("items").get(1), null, "32");
        confirm(view.at("/batch/id").asText());
        assertThat(history.count()).isEqualTo(4);
    }

    @Test
    void missingSupplierOrUnrelatedItemReturnsNotFound() throws Exception {
        var file = new MockMultipartFile("file", "tabela.pdf", "application/pdf", SupplierPdfTest.pdf(1));
        mvc.perform(multipart("/api/imports").file(file).param("supplierId", UUID.randomUUID().toString())).andExpect(status().isNotFound());
        JsonNode view = upload(SupplierPdfTest.pdf(1));
        mvc.perform(put("/api/imports/" + view.at("/batch/id").asText() + "/items/" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"reference":"X","description":"x","unit":"kg","packaging":"kg","price":10}
                """)).andExpect(status().isNotFound());
    }

    @Test
    void comparesLaterConfirmationUsingRealLayoutAndRetainsPendingItem() throws Exception {
        JsonNode first = upload(SupplierPdfTest.pdf(1));
        for (JsonNode item : first.get("items")) associate(first, item, null, null);
        confirm(first.at("/batch/id").asText());
        byte[] revision;
        try (var document = org.apache.pdfbox.Loader.loadPDF(SupplierPdfTest.pdf(1));
             var output = new java.io.ByteArrayOutputStream()) {
            document.getDocumentInformation().setCustomMetadataValue("teste", "reexportacao");
            document.save(output);
            revision = output.toByteArray();
        }
        JsonNode second = upload(revision);
        assertThat(second.get("items").get(0).get("productId").asText()).isEqualTo(productId);
        associate(second, second.get("items").get(0), null, "35");
        associate(second, second.get("items").get(1), null, "30");
        associate(second, second.get("items").get(3), null, "0");
        JsonNode result = confirm(second.at("/batch/id").asText());
        assertThat(result.at("/batch/status").asText()).isEqualTo("PARCIAL");
        assertThat(result.get("items")).extracting(row -> row.get("classification").asText())
                .containsExactly("AUMENTOU", "DIMINUIU", "SEM_ALTERACAO", "PENDENTE");
        assertThat(history.count()).isEqualTo(7);
        var record = history.findAll().stream().filter(row -> row.importId.toString().equals(second.at("/batch/id").asText()) && row.price.intValue() == 35).findFirst().orElseThrow();
        assertThat(record.previousPrice).isEqualByComparingTo("32");
        assertThat(record.percentage).isEqualByComparingTo("9.38");
    }

    private JsonNode nextTable(String edition) throws Exception {
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(SupplierPdfTest.pdf(1));
             var output = new java.io.ByteArrayOutputStream()) {
            pdf.getDocumentInformation().setCustomMetadataValue("edicao", edition);
            pdf.save(output);
            return upload(output.toByteArray());
        }
    }

    @Test
    void listsOnlyConfirmedSupplierQuotesFromNewestImportFirst() throws Exception {
        JsonNode first = nextTable("1");
        String firstId = first.at("/batch/id").asText();
        associate(first, first.at("/items/0"), null, "12");
        String otherSupplier = create("/api/suppliers", "{\"name\":\"Outro fornecedor\"}");
        String firstSupplier = supplierId;
        supplierId = otherSupplier;
        JsonNode second = nextTable("2");
        String secondId = second.at("/batch/id").asText();
        associate(second, second.at("/items/0"), null, "15");
        associate(second, second.at("/items/1"), null, "8");
        confirm(secondId);
        confirm(firstId);
        mvc.perform(get("/api/imports/supplier-quotes").param("productId", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].supplierId").value(otherSupplier))
                .andExpect(jsonPath("$[1].importId").value(secondId))
                .andExpect(jsonPath("$[2].supplierId").value(firstSupplier))
                .andExpect(jsonPath("$[2].importId").value(firstId))
                .andExpect(jsonPath("$[2].packaging").value("Preço KG"))
                .andExpect(jsonPath("$[2].unit").value("KG"))
                .andExpect(jsonPath("$[2].price").value(12));
        mvc.perform(get("/api/imports/supplier-quotes").param("productId", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void followsReviewedProductAcrossRenamesAbsenceAndReturn() throws Exception {
        JsonNode first = nextTable("1");
        for (JsonNode row : first.get("items")) associate(first, row, null, null);
        confirm(first.at("/batch/id").asText());

        JsonNode second = nextTable("2");
        String secondId = second.at("/batch/id").asText();
        ObjectNode renamed = second.at("/items/0").deepCopy();
        renamed.put("description", "Nova descrição comercial").put("reference", "NOVA-REF");
        associate(second, renamed, null, "35");
        ObjectNode newPack = second.at("/items/1").deepCopy();
        newPack.put("packaging", "Caixa");
        associate(second, newPack, null, "0");
        JsonNode partial = confirm(secondId);
        assertThat(partial.at("/batch/status").asText()).isEqualTo("PARCIAL");
        assertThat(partial.get("absentItems").size()).isZero();
        assertThat(partial.at("/items/0/classification").asText()).isEqualTo("AUMENTOU");

        associate(second, newPack, null, "45");
        JsonNode completed = confirm(secondId);
        assertThat(completed.at("/batch/status").asText()).isEqualTo("CONCLUIDA");
        assertThat(completed.at("/items/1/classification").asText()).isEqualTo("NOVO");
        assertThat(completed.get("absentItems").size()).isOne();
        assertThat(completed.at("/absentItems/0/id")).isEqualTo(first.at("/items/1/id"));
        assertThat(confirm(secondId).get("absentItems")).isEqualTo(completed.get("absentItems"));
        assertThat(history.count()).isEqualTo(8);

        JsonNode third = nextTable("3");
        for (JsonNode row : third.get("items")) associate(third, row, null, null);
        JsonNode returned = confirm(third.at("/batch/id").asText());
        assertThat(returned.at("/items/0/classification").asText()).isEqualTo("DIMINUIU");
        assertThat(returned.at("/items/1/classification").asText()).isEqualTo("SEM_ALTERACAO");
        mvc.perform(get("/api/imports/" + secondId)).andExpect(jsonPath("$.absentItems.length()").value(1));
    }

    @Test
    void priceChangesAreComparedWithinSameCommercialPresentation() throws Exception {
        JsonNode first = upload(SupplierPdfTest.pdf(1));
        String firstId = first.at("/batch/id").asText();
        for (JsonNode item : first.get("items")) associate(first, item, null, null);
        confirm(firstId);
        var key = history.findAll().get(0).itemKey;
        var rows = items.findByImportIdOrderByLineNumberAsc(UUID.fromString(firstId));
        assertThat(links.findBySupplierIdAndItemKey(UUID.fromString(supplierId), ImportService.key(rows.get(0)))).isPresent();
        assertThat(key).isNotBlank();
        assertThat(PriceComparison.compare(new BigDecimal("32"), new BigDecimal("35")).classification()).isEqualTo("AUMENTOU");
        assertThat(PriceComparison.compare(new BigDecimal("78"), new BigDecimal("75")).classification()).isEqualTo("DIMINUIU");
        assertThat(PriceComparison.compare(new BigDecimal("32"), new BigDecimal("32")).classification()).isEqualTo("SEM_ALTERACAO");
        assertThat(PriceComparison.compare(null, new BigDecimal("32")).classification()).isEqualTo("NOVO");
        assertThat(PriceComparison.compare(BigDecimal.ZERO, BigDecimal.ONE).percentage()).isNull();
        assertThatThrownBy(() -> PriceComparison.compare(BigDecimal.ONE, BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
}
