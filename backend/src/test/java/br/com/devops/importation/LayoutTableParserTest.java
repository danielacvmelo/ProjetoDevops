package br.com.devops.importation;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class LayoutTableParserTest {
    private DocumentWord word(double x, double y, String text) {
        return new DocumentWord(x, y, text.length() * 8, 20, text);
    }

    @Test void identifiesArbitraryColumnOrderAndPreservesCategoryAndQuantity() {
        var words = List.of(word(20, 10, "Código"), word(200, 10, "Descrição"), word(500, 10, "Unid."), word(650, 10, "Qtd"), word(800, 10, "Valor"), word(1000, 10, "Categoria"),
                word(20, 100, "A-1"), word(200, 100, "MEL"), word(240, 100, "PURO"), word(500, 100, "UN"), word(650, 100, "6"), word(800, 100, "12,50"), word(1000, 100, "Naturais"));
        var result = new LayoutTableParser().read(words);
        assertThat(result.recognized()).isTrue();
        assertThat(result.items()).hasSize(1);
        var item = result.items().getFirst();
        assertThat(item.reference).isEqualTo("A-1");
        assertThat(item.description).isEqualTo("MEL PURO");
        assertThat(item.unit).isEqualTo("UN");
        assertThat(item.quantity).isEqualByComparingTo("6");
        assertThat(item.price).isEqualByComparingTo("12.50");
        assertThat(item.category).isEqualTo("Naturais");
    }

    @Test void readsPriceBeforeDescriptionWithoutSwappingPriceAndQuantity() {
        var result = new LayoutTableParser().read(List.of(word(10, 10, "Preço"), word(150, 10, "Ref."), word(300, 10, "Produto"), word(700, 10, "Quantidade"),
                word(10, 100, "35,90"), word(150, 100, "123"), word(300, 100, "CANELA"), word(370, 100, "25G"), word(700, 100, "2")));
        var item = result.items().getFirst();
        assertThat(item.price).isEqualByComparingTo("35.90");
        assertThat(item.quantity).isEqualByComparingTo("2");
        assertThat(item.description).isEqualTo("CANELA 25G");
        assertThat(item.unit).isEmpty();
    }

    @Test void preservesWrappedProductDescriptionAsOneProduct() {
        var result = new LayoutTableParser().read(List.of(word(20, 10, "Descrição"), word(500, 10, "Atacado"), word(700, 10, "Varejo"),
                word(20, 100, "FARINHA"), word(90, 100, "DE"), word(120, 100, "ARROZ"), word(20, 135, "1KG"), word(500, 120, "12,90"), word(700, 120, "17,50"),
                word(20, 220, "CANELA"), word(500, 220, "25,00"), word(700, 220, "30,00")));
        assertThat(result.items()).hasSize(4);
        assertThat(result.items().getFirst().description).isEqualTo("FARINHA DE ARROZ 1KG");
        assertThat(result.items().getFirst().price).isEqualByComparingTo("12.90");
    }
}
