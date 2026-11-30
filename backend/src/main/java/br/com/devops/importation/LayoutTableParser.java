package br.com.devops.importation;

import br.com.devops.shared.Text;
import java.math.BigDecimal;
import java.util.*;

public final class LayoutTableParser {
    public record Header(List<DocumentWord> words, int prices, double bottom) {}
    private enum Field { DESCRIPTION, REFERENCE, UNIT, QUANTITY, PACKAGING, CATEGORY, PRICE, TOTAL, DETAIL }
    private record Column(Field field, String label, double left, double right) {
        double center() { return (left + right) / 2; }
    }
    private record Cell(Column column, String text) {}

    public boolean priceCell(Header table, java.awt.Rectangle cell) {
        return header(table.words()).stream().filter(column -> column.field() == Field.PRICE)
                .anyMatch(column -> column.center() >= cell.x && column.center() <= cell.x + cell.width);
    }

    public Optional<Header> tableHeader(List<DocumentWord> words) {
        var rows = DocumentWord.rows(words);
        for (int index = 0; index < rows.size(); index++) {
            List<DocumentWord> row = expandedHeader(rows, index);
            List<Column> columns = header(row);
            int prices = (int) columns.stream().filter(column -> column.field() == Field.PRICE).count();
            if (prices > 0 && columns.stream().anyMatch(column -> column.field() == Field.DESCRIPTION))
                return Optional.of(new Header(row, prices, row.stream().mapToDouble(word -> word.y() + word.height()).max().orElse(0)));
        }
        return Optional.empty();
    }

    public TableParser.Parsed read(List<DocumentWord> words) {
        List<List<DocumentWord>> lines = DocumentWord.rows(words);
        for (int index = 0; index < lines.size(); index++) {
            List<Column> columns = header(expandedHeader(lines, index));
            if (columns.stream().noneMatch(column -> column.field() == Field.DESCRIPTION) ||
                    columns.stream().noneMatch(column -> column.field() == Field.PRICE)) continue;
            double top = lines.get(index).stream().mapToDouble(word -> word.y() + word.height()).max().orElse(0);
            List<DocumentWord> body = new ArrayList<>();
            for (int row = index + 1; row < lines.size(); row++) {
                String normalized = Text.normalize(DocumentWord.line(lines.get(row)));
                if (row <= index + 2 && normalized.matches("interna|interno|unitario|unitaria")) continue;
                if (normalized.matches("^(observacao|condicoes|subtotal|total geral|frete|pagina |page |valores sujeitos).*")) break;
                body.addAll(lines.get(row));
            }
            List<DocumentWord> anchors = body.stream().filter(word -> columns.stream().anyMatch(column ->
                    column.field() != Field.DESCRIPTION && column.field() != Field.CATEGORY && column.field() != Field.PACKAGING && column.field() != Field.DETAIL &&
                            belongs(word, column, columns) && valueWord(word, column.field()))).toList();
            List<List<DocumentWord>> anchorRows = DocumentWord.rows(anchors);
            List<Double> centers = anchorRows.stream().map(row -> row.stream().mapToDouble(DocumentWord::centerY).average().orElse(0)).toList();
            if (centers.isEmpty()) continue;
            List<Double> distances = new ArrayList<>();
            for (int row = 1; row < centers.size(); row++) distances.add(centers.get(row) - centers.get(row - 1));
            distances.sort(Double::compareTo);
            double spacing = distances.isEmpty() ? body.stream().mapToDouble(DocumentWord::height).average().orElse(20) * 3 : distances.get(distances.size() / 2);
            List<ImportItem> items = new ArrayList<>();
            Set<DocumentWord> assigned = new HashSet<>();
            for (double center : centers) {
                List<DocumentWord> row = body.stream().filter(word -> word.centerY() > top && Math.abs(word.centerY() - center) <= spacing * 0.48).toList();
                if (row.isEmpty()) continue;
                assigned.addAll(row);
                items.addAll(items(row, columns, items.size() + 1));
            }
            for (List<DocumentWord> row : DocumentWord.rows(body.stream().filter(word -> !assigned.contains(word)).toList())) {
                String raw = DocumentWord.line(row);
                if (!raw.matches(".*\\p{L}{3}.*")) continue;
                ImportItem pending = new ImportItem();
                pending.rawLine = limit(raw, 2000);
                pending.description = limit(raw, 300);
                pending.reviewRequired = true;
                pending.extractionWarning = "Linha sem colunas suficientes. Confira os dados no documento original.";
                items.add(pending);
            }
            return new TableParser.Parsed(true, items);
        }
        return new TableParser.Parsed(false, List.of());
    }

    private List<ImportItem> items(List<DocumentWord> row, List<Column> columns, int number) {
        List<Cell> cells = new ArrayList<>();
        Set<DocumentWord> consumed = new HashSet<>();
        for (Column column : columns) {
            if (column.field() == Field.DESCRIPTION) continue;
            List<DocumentWord> selected = row.stream().filter(word -> belongs(word, column, columns) && valueWord(word, column.field()))
                    .sorted(Comparator.comparingDouble(DocumentWord::x)).limit(column.field() == Field.REFERENCE ? 1 : Long.MAX_VALUE).toList();
            cells.add(new Cell(column, DocumentWord.line(selected)));
            consumed.addAll(selected);
        }
        String description = DocumentWord.text(row.stream().filter(word -> !consumed.contains(word)).toList()).replaceAll("\\s+", " ").strip();
        if (!description.matches(".*\\p{L}.*")) return List.of();
        List<ImportItem> result = new ArrayList<>();
        for (Cell price : cells) {
            if (price.column().field() != Field.PRICE) continue;
            ImportItem item = new ImportItem();
            item.lineNumber = number + result.size();
            item.rawLine = limit(DocumentWord.text(row).replaceAll("\\s+", " "), 2000);
            item.description = limit(description, 300);
            item.reference = limit(cell(cells, Field.REFERENCE), 80);
            item.unit = limit(cell(cells, Field.UNIT), 30);
            item.category = limit(cell(cells, Field.CATEGORY), 100);
            item.packaging = limit(priceLabel(price.column().label()), 100);
            String packaging = cell(cells, Field.PACKAGING);
            if (!packaging.isBlank()) item.packaging = limit(item.packaging + " · " + packaging, 100);
            item.quantity = number(cell(cells, Field.QUANTITY), 3);
            item.price = number(price.text(), 2);
            item.sourceDetails = limit(cells.stream().filter(cell -> !cell.text().isBlank())
                    .map(cell -> cell.column().label() + ": " + cell.text()).collect(java.util.stream.Collectors.joining("; ")), 4000);
            item.reviewRequired = true;
            item.extractionWarning = "Colunas identificadas pela posição. Confira os campos antes de confirmar.";
            result.add(item);
        }
        return result;
    }

    private boolean belongs(DocumentWord word, Column column, List<Column> columns) {
        int index = columns.indexOf(column);
        Column previous = index == 0 ? null : columns.get(index - 1);
        Column next = index + 1 == columns.size() ? null : columns.get(index + 1);
        double margin = Math.max(8, (column.right() - column.left()) / 4);
        double left = previous == null ? Double.NEGATIVE_INFINITY : previous.field() == Field.DESCRIPTION ? column.left() - margin : (previous.center() + column.center()) / 2;
        double right = next == null ? Double.POSITIVE_INFINITY : next.field() == Field.DESCRIPTION && column.field() != Field.REFERENCE ? column.right() + margin : (next.center() + column.center()) / 2;
        return word.centerX() >= left && word.centerX() < right;
    }

    private List<DocumentWord> expandedHeader(List<List<DocumentWord>> rows, int index) {
        List<DocumentWord> result = new ArrayList<>();
        if (index > 0 && Text.normalize(DocumentWord.line(rows.get(index - 1))).matches("ref\\.?|referencia|codigo|cod\\.?")) result.addAll(rows.get(index - 1));
        result.addAll(rows.get(index));
        return result;
    }

    private boolean valueWord(DocumentWord word, Field field) {
        String text = DocumentWord.clean(word.text());
        if (text.isBlank()) return false;
        if (field == Field.PRICE || field == Field.TOTAL || field == Field.QUANTITY) return text.matches("(?i)(?:R[$S]*)?[-+−\\d.,]+|R[$S]*|\\$");
        return text.matches(".*[\\p{L}\\p{N}].*");
    }

    private List<Column> header(List<DocumentWord> words) {
        List<Column> columns = new ArrayList<>();
        for (DocumentWord word : words.stream().sorted(Comparator.comparingDouble(DocumentWord::x)).toList()) {
            String value = Text.normalize(word.text()).replaceAll("[^a-z0-9]", "");
            if (value.isBlank()) continue;
            Field field = switch (value) {
                case "descricao", "produto", "produtos", "item", "mercadoria", "nome" -> Field.DESCRIPTION;
                case "ref", "referencia", "refinterna", "referenciainterna", "codigo", "cod", "codinterno", "codigointerno", "sku" -> Field.REFERENCE;
                case "unidade", "unid", "und", "un", "medida" -> Field.UNIT;
                case "quantidade", "qtd", "qtde", "quant" -> Field.QUANTITY;
                case "embalagem", "apresentacao", "conteudo", "volume" -> Field.PACKAGING;
                case "categoria", "grupo" -> Field.CATEGORY;
                case "marca", "fabricante", "ncm", "ean", "gtin", "validade", "origem", "estoque", "disponibilidade" -> Field.DETAIL;
                case "preco", "precos", "valor", "valores", "custo", "atacado", "varejo", "precokg", "precofardo" -> Field.PRICE;
                case "total", "subtotal" -> Field.TOTAL;
                default -> fuzzyField(value);
            };
            if (field == null) {
                if (!columns.isEmpty()) {
                    Column previous = columns.removeLast();
                    columns.add(new Column(previous.field(), previous.label() + " " + DocumentWord.clean(word.text()), previous.left(), word.x() + word.width()));
                }
            } else if (!columns.isEmpty() && columns.getLast().field() == Field.DESCRIPTION && field == Field.DESCRIPTION) {
                Column previous = columns.removeLast();
                columns.add(new Column(field, previous.label() + " " + DocumentWord.clean(word.text()), previous.left(), word.x() + word.width()));
            } else columns.add(new Column(field, DocumentWord.clean(word.text()), word.x(), word.x() + word.width()));
        }
        return columns;
    }

    private Field fuzzyField(String value) {
        if (value.length() < 4) return null;
        Map<String, Field> aliases = Map.of("preco", Field.PRICE, "valor", Field.PRICE, "custo", Field.PRICE,
                "descricao", Field.DESCRIPTION, "produto", Field.DESCRIPTION, "unidade", Field.UNIT,
                "quantidade", Field.QUANTITY, "codigo", Field.REFERENCE, "atacado", Field.PRICE, "varejo", Field.PRICE);
        for (var alias : aliases.entrySet()) {
            if (similar(value, alias.getKey())) return alias.getValue();
            if (alias.getValue() == Field.PRICE && value.length() > alias.getKey().length() && similar(value.substring(0, alias.getKey().length()), alias.getKey())) return Field.PRICE;
        }
        return null;
    }

    private boolean similar(String first, String second) {
        if (Math.abs(first.length() - second.length()) > 1) return false;
        int left = 0, right = 0, differences = 0;
        while (left < first.length() && right < second.length()) {
            if (first.charAt(left) == second.charAt(right)) { left++; right++; continue; }
            if (++differences > 1) return false;
            if (first.length() >= second.length()) left++;
            if (second.length() >= first.length()) right++;
        }
        return differences + first.length() - left + second.length() - right <= 1;
    }

    private String cell(List<Cell> cells, Field field) {
        return cells.stream().filter(cell -> cell.column().field() == field).map(Cell::text).findFirst().orElse("");
    }

    private String priceLabel(String label) {
        String normalized = Text.normalize(label).replaceAll("\\s+", " ");
        if (normalized.equals("atacado") || normalized.equals("varejo")) return normalized.toUpperCase(Locale.ROOT);
        if (normalized.matches("preco\\s*kg")) return "Preço KG";
        if (normalized.matches("preco\\s*fardo")) return "Preço Fardo";
        return label;
    }

    private BigDecimal number(String text, int scale) {
        if (text.isBlank()) return null;
        String value = text.replaceAll("\\s", "").replaceAll("(?i)^r[$s]*", "").replace('−', '-');
        if (!value.matches("-?\\d+(?:[.,]\\d{3})*(?:[.,]\\d{1,3})?")) return null;
        if (value.contains(",")) value = value.replace(".", "").replace(",", ".");
        try {
            BigDecimal result = new BigDecimal(value);
            return result.scale() <= scale && result.precision() - result.scale() <= 12 ? result : null;
        } catch (NumberFormatException invalid) { return null; }
    }

    private String limit(String value, int length) { return value.substring(0, Math.min(value.length(), length)); }
}
