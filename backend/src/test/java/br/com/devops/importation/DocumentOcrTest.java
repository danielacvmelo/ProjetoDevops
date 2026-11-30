package br.com.devops.importation;

import java.math.BigDecimal;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class DocumentOcrTest {
    private final DocumentExtractor extractor = new DocumentExtractor(new OcrEngine("tesseract", 15), new TableParser(new PdfExtractor()));

    private void valid(DocumentExtraction result) {
        assertThat(result.method()).isEqualTo("OCR");
        assertThat(result.items()).hasSize(4);
        assertThat(result.items()).extracting(item -> item.price).containsExactly(new BigDecimal("32"), new BigDecimal("32"), new BigDecimal("78"), new BigDecimal("78"));
        assertThat(result.items()).allSatisfy(item -> {
            assertThat(item.reviewRequired).isTrue();
            assertThat(item.ocrConfidence).isNotNull();
            assertThat(item.extractionWarning).contains("OCR");
        });
    }

    @Test void readsPngWithRealOcr() throws Exception { valid(extractor.extract(OcrSamples.image("png", 0))); }
    @Test void readsJpegWithRealOcr() throws Exception { valid(extractor.extract(OcrSamples.image("jpeg", 0))); }
    @Test void readsRotatedPhotos() throws Exception {
        for (int angle : new int[]{90, 180, 270}) {
            var result = extractor.extract(OcrSamples.image("jpeg", angle));
            assertThat(result.items()).as("Rotação " + angle + " " + result.items().stream().map(item -> item.rawLine).toList()).hasSize(4);
            valid(result);
        }
    }
    @Test void readsSkewedPhoto() throws Exception { valid(extractor.extract(OcrSamples.skewed())); }
    @Test void readsScannedPdf() throws Exception { valid(extractor.extract(OcrSamples.scan(false))); }

    @Test
    void readsSecondSupplierWithoutInventingUnit() throws Exception {
        var result = extractor.extract(OcrSamples.image("Fornecedor_2.pdf", "png", 0));
        valid(result);
        assertThat(result.items()).allSatisfy(item -> assertThat(item.unit).isEmpty());
        assertThat(result.items()).extracting(item -> item.packaging).containsExactly("ATACADO", "VAREJO", "ATACADO", "VAREJO");
    }

    @Test
    void readsEachPageInMixedPdfWithoutDiscardingImagePages() throws Exception {
        var result = extractor.extract(OcrSamples.scan(true));
        assertThat(result.method()).isEqualTo("MIXED");
        assertThat(result.items()).hasSize(8);
        assertThat(result.items().stream().filter(item -> item.reviewRequired).count()).isEqualTo(4);
    }

    @Test
    void preservesOriginalTextPdfBehavior() throws Exception {
        var result = extractor.extract(Files.readAllBytes(Path.of("../docs/exemplos/Fornecedor_1.pdf")));
        assertThat(result.method()).isEqualTo("TEXT");
        assertThat(result.items()).hasSize(4);
        assertThat(result.items()).allSatisfy(item -> assertThat(item.reviewRequired).isFalse());
    }

    @Test
    void keepsUnknownPhotoTextPendingWithoutInventingPrice() throws Exception {
        var result = extractor.extract(OcrSamples.unreadable());
        assertThat(result.method()).isEqualTo("OCR");
        assertThat(result.items()).isNotEmpty();
        assertThat(result.items()).allSatisfy(item -> {
            assertThat(item.reviewRequired).isTrue();
            assertThat(item.price).isNull();
        });
    }

    @Test
    void recognizesSimpleGenericTableAndRequiresReview() {
        var result = new TableParser(new PdfExtractor()).read("Codigo Descricao Unidade Quantidade Preco\n123 ACUCAR DE COCO KG 2 32,50");
        assertThat(result.recognized()).isTrue();
        assertThat(result.items()).hasSize(1);
        var item = result.items().get(0);
        assertThat(item.reference).isEqualTo("123");
        assertThat(item.description).isEqualTo("ACUCAR DE COCO");
        assertThat(item.quantity).isEqualByComparingTo("2");
        assertThat(item.price).isEqualByComparingTo("32.50");
        assertThat(item.reviewRequired).isTrue();
    }

    @Test
    void rejectsUnsupportedContentsAndReportsMissingOcr() {
        assertThatThrownBy(() -> DocumentType.detect("arquivo".getBytes())).isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> new OcrEngine("comando-inexistente-ocr", 1)
                .read(new java.awt.image.BufferedImage(100, 100, java.awt.image.BufferedImage.TYPE_INT_RGB), System.nanoTime() + 1000000000L))
                .isInstanceOf(java.io.IOException.class);
    }
}
