package br.com.devops.importation;

import java.nio.file.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SupplierPdfTest {
    static byte[] pdf(int supplier) throws Exception {
        return Files.readAllBytes(Path.of("../docs/exemplos/Fornecedor_" + supplier + ".pdf"));
    }

    @Test
    void readsAllColumnsFromFirstSupplierWithoutInventingQuantities() throws Exception {
        var rows = new PdfExtractor().extract(pdf(1));
        assertThat(rows).hasSize(4);
        assertThat(rows).extracting(row -> row.reference).containsExactly("1076", "1076", "1077", "1077");
        assertThat(rows).extracting(row -> row.unit).containsExactly("KG", "KG", "UN", "UN");
        assertThat(rows).extracting(row -> row.packaging).containsExactly("Preço KG", "Preço Fardo", "Preço KG", "Preço Fardo");
        assertThat(rows).extracting(row -> row.price).containsExactly(new BigDecimal("32"), new BigDecimal("32"), new BigDecimal("78"), new BigDecimal("78"));
        assertThat(rows).allSatisfy(row -> assertThat(row.quantity).isNull());
        assertThat(rows.get(2).description).isEqualTo("DOCANTE STEVIA COLOR ANDINA 40G");
    }

    @Test
    void readsWholesaleAndRetailWithoutInferringUnitOrReference() throws Exception {
        var rows = new PdfExtractor().extract(pdf(2));
        assertThat(rows).hasSize(4);
        assertThat(rows).extracting(row -> row.packaging).containsExactly("ATACADO", "VAREJO", "ATACADO", "VAREJO");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.reference).isEmpty();
            assertThat(row.unit).isEmpty();
            assertThat(row.quantity).isNull();
        });
        assertThat(rows.get(0).description).isEqualTo("ACUCAR DE COCO");
        assertThat(rows.get(3).price).isEqualByComparingTo("78");
    }

    @Test
    void retainsUnrecognizedRowsAndAcceptsBrazilianDecimals() throws Exception {
        var rows = new PdfExtractor().parse("Descrição ATACADO VAREJO\nACUCAR DE COCO 1.234,56 78,90\nlinha incompleta");
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).price).isEqualByComparingTo("1234.56");
        assertThat(rows.get(1).price).isEqualByComparingTo("78.90");
        assertThat(rows.get(2).error).isNotBlank();
    }

    @Test
    void rejectsUnknownAndAmbiguousLayouts() {
        assertThatThrownBy(() -> new PdfExtractor().parse("Qualquer tabela")).isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> new PdfExtractor().parse("Ref. Interna Produto Unidade Preço KG Preço Fardo\nDescrição ATACADO VAREJO")).isInstanceOf(java.io.IOException.class);
    }
}
