package br.com.devops.importation;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class RealDocumentsTest {
    private final DocumentExtractor extractor = new DocumentExtractor(new OcrEngine("tesseract", 15), new TableParser(new PdfExtractor()));

    private byte[] sample(String file) throws Exception {
        try (var input = getClass().getResourceAsStream("/imports/" + file)) {
            assertThat(input).isNotNull();
            return input.readAllBytes();
        }
    }

    private DocumentExtraction valid(String file, String prices) throws Exception {
        var result = extractor.extract(sample(file));
        assertThat(result.items()).as(file + " " + result.items().stream().map(item -> item.description + " = " + item.price).toList()).hasSize(prices.split(" ").length);
        String[] expected = prices.split(" ");
        for (int index = 0; index < expected.length; index++) {
            var item = result.items().get(index);
            assertThat(item.description).as(file + " item " + index).isNotBlank();
            assertThat(item.price).as(file + " " + item.description + " " + item.packaging).isEqualByComparingTo(new BigDecimal(expected[index]));
            assertThat(item.description).doesNotContain(".pdf", "DISTRIBUIDORA", "CATÁLOGO");
        }
        return result;
    }

    @Test void readsBrowserScreenshotWithoutBrowserControlsOrDecimalLoss() throws Exception {
        var result = valid("catalogo-tabela.jpeg", "42 54 34.50 44.90 46 58 28.90 38 52 68.50 49 64 26.50 35.90 38 49.90 14.50 19.90 9.80 13.50");
        assertThat(result.method()).isEqualTo("OCR");
        assertThat(result.items()).allSatisfy(item -> assertThat(item.reviewRequired).isTrue());
    }

    @Test void readsScreenshotWithCurrencySymbolsAndReference() throws Exception {
        var result = valid("tabela-captura.jpeg", "44 39.50 58 53 36.50 33 49 45 52 47.50 41 37 46.50 42 29 25.50 48 43.50 74 68");
        assertThat(result.items().getFirst().reference).isEqualTo("3101");
    }

    @Test void readsPaperPhotoWithDifferentColumnNames() throws Exception {
        var result = valid("tabela-fotografada.jpeg", "68.50 64 92 87.50 34.90 31.50 76 71 19.80 17.90 148 139 135 128 89 84 28.50 26 24 21.50");
        assertThat(result.items().getFirst().reference).isEqualTo("2041");
        assertThat(result.items()).allSatisfy(item -> assertThat(item.unit).isEqualTo("KG"));
    }

    @Test void joinsWrappedDescriptionsWithPricesOnAnotherBaseline() throws Exception {
        var result = valid("descricao-quebrada.jpeg", "18.50 24 12.90 17.50 26 33 29.50 36.90 31 39 21 27.50 23.50 29.90 17.80 23 27 34.50 16.40 21.90");
        assertThat(result.items().getFirst().description).contains("FARINHA DE GRAO DE BICO", "1KG");
    }

    @Test void readsLongNativePdfWithTitlesAndFooter() throws Exception {
        var result = extractor.extract(sample("referencia-terra-viva.pdf"));
        assertThat(result.items()).as(result.items().stream().filter(item -> item.price == null).map(item -> item.rawLine).toList().toString()).hasSize(40);
        assertThat(result.items()).allSatisfy(item -> assertThat(item.price).isPositive());
        assertThat(result.items().getFirst().reference).isEqualTo("4001");
    }

    @Test void readsLongNativeWholesaleAndRetailPdf() throws Exception {
        var result = extractor.extract(sample("referencia-raiz-do-campo.pdf"));
        assertThat(result.items()).hasSize(40);
        assertThat(result.items()).allSatisfy(item -> assertThat(item.price).isPositive());
    }
}
