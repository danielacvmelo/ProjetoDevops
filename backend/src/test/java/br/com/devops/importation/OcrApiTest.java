package br.com.devops.importation;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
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

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:ocr_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OcrApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private String create(String path, String body) throws Exception {
        return mapper.readTree(mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void blocksOcrConfirmationUntilExplicitReviewAndDownloadsOriginalImage() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString();
        String supplier = create("/api/suppliers", "{\"name\":\"OCR " + suffix + "\"}");
        String product = create("/api/products", """
                {"code":"%s","name":"ACUCAR DE COCO","unit":"KG","category":"Teste",
                 "purchasePrice":0,"salePrice":50,"stock":0,"minimumStock":0,"status":"Ativo"}
                """.formatted(suffix));
        byte[] bytes = OcrSamples.image("png", 0);
        var file = new MockMultipartFile("file", "foto-com-extensao-errada.pdf", "application/pdf", bytes);
        JsonNode view = mapper.readTree(mvc.perform(multipart("/api/imports").file(file).param("supplierId", supplier))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String id = view.at("/batch/id").asText();
        assertThat(view.at("/batch/extractionMethod").asText()).isEqualTo("OCR");
        assertThat(view.at("/batch/mediaType").asText()).isEqualTo("image/png");
        assertThat(view.get("items").size()).isEqualTo(4);
        mvc.perform(post("/api/imports/" + id + "/confirm")).andExpect(status().isOk());
        mvc.perform(get("/api/imports/history").param("importId", id)).andExpect(jsonPath("$.length()").value(0));
        JsonNode item = view.get("items").get(0);
        ObjectNode request = mapper.createObjectNode();
        for (String field : new String[]{"reference", "description", "unit", "packaging", "quantity", "price"}) request.set(field, item.get(field));
        request.put("productId", product);
        JsonNode updated = mapper.readTree(mvc.perform(put("/api/imports/" + id + "/items/" + item.get("id").asText())
                .contentType(MediaType.APPLICATION_JSON).content(request.toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(updated.get("items").get(0).get("reviewRequired").asBoolean()).isFalse();
        mvc.perform(post("/api/imports/" + id + "/confirm")).andExpect(jsonPath("$.batch.status").value("PARCIAL"));
        mvc.perform(get("/api/imports/history").param("importId", id)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post("/api/imports/" + id + "/confirm")).andExpect(status().isOk());
        mvc.perform(get("/api/imports/history").param("importId", id)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/imports/" + id + "/file")).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".png")))
                .andExpect(content().bytes(bytes));
        mvc.perform(multipart("/api/imports").file(file).param("supplierId", supplier))
                .andExpect(jsonPath("$.batch.status").value("DUPLICADA"));
        var jpeg = new MockMultipartFile("file", "foto.jpg", "image/jpeg", OcrSamples.image("jpeg", 0));
        JsonNode linked = mapper.readTree(mvc.perform(multipart("/api/imports").file(jpeg).param("supplierId", supplier))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(linked.at("/items/0/productId").asText()).isEqualTo(product);
        assertThat(linked.at("/items/0/reviewRequired").asBoolean()).isTrue();
        String linkedId = linked.at("/batch/id").asText();
        mvc.perform(post("/api/imports/" + linkedId + "/confirm")).andExpect(status().isOk());
        mvc.perform(get("/api/imports/history").param("importId", linkedId)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void failedExtractionDoesNotPreventRetryOfSameFile() throws Exception {
        String supplier = create("/api/suppliers", "{\"name\":\"Retry " + java.util.UUID.randomUUID() + "\"}");
        var file = new MockMultipartFile("file", "invalido.png", "image/png", "arquivo invalido".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        JsonNode first = mapper.readTree(mvc.perform(multipart("/api/imports").file(file).param("supplierId", supplier))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.batch.status").value("FALHA"))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(multipart("/api/imports").file(file).param("supplierId", supplier))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.batch.status").value("FALHA"))
                .andExpect(jsonPath("$.batch.id", org.hamcrest.Matchers.not(first.at("/batch/id").asText())));
    }
}
