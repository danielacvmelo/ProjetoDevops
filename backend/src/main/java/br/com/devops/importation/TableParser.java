package br.com.devops.importation;

import br.com.devops.shared.Text;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import org.springframework.stereotype.Component;

@Component
public class TableParser {
    public record Parsed(boolean recognized, List<ImportItem> items) {}
    private static final String AMOUNT = "(?:R\\$\\s*)?(-?\\d+(?:[.,]\\d{3})*(?:[.,]\\d{1,2})?)";
    private static final Pattern HEADER = Pattern.compile("\\b(descricao|produto)\\b.*\\b(preco|valor)(?:\\s+unitario)?\\b");
    private final PdfExtractor pdf;

    public TableParser(PdfExtractor pdf) {
        this.pdf = pdf;
    }

    public Parsed read(List<DocumentWord> words) {
        Parsed positioned = new LayoutTableParser().read(words);
        Parsed textual = read(DocumentWord.text(words));
        boolean established = textual.recognized() && textual.items().stream().noneMatch(item -> item.reviewRequired);
        if (established && identified(textual) == textual.items().size() && identified(textual) >= identified(positioned)) return textual;
        return positioned.recognized() && !positioned.items().isEmpty() ? positioned : textual;
    }

    public Parsed read(String text) {
        try {
            return new Parsed(true, pdf.parse(text.replaceAll("(?iu)\\b(preço|preco)\\s*(kg|fardo)\\b", "$1 $2")));
        } catch (IOException ignored) {
            String[] lines = text.split("\\R");
            for (int index = 0; index < lines.length; index++) {
                String header = Text.normalize(lines[index]);
                if (!HEADER.matcher(header).find()) continue;
                boolean code = header.matches(".*\\b(codigo|cod|referencia|ref)\\b.*");
                boolean unit = header.matches(".*\\b(unidade|unid|und|un)\\b.*");
                boolean quantity = header.matches(".*\\b(quantidade|qtd|qtde)\\b.*");
                String pattern = "^" + (code ? "(\\S+)\\s+" : "") + "(.+?)\\s+" +
                        (unit ? "(KG|G|GR|UN|UND|UNID|CX|FD|PCT|PC|L|ML|LT)\\s+" : "") +
                        (quantity ? "(-?\\d+(?:[.,]\\d+)?)\\s+" : "") + AMOUNT + "$";
                Pattern row = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
                List<ImportItem> items = new ArrayList<>();
                for (int position = index + 1; position < lines.length; position++) {
                    String raw = lines[position].strip();
                    if (raw.isBlank() || HEADER.matcher(Text.normalize(raw)).find()) continue;
                    ImportItem item = raw(raw, items.size() + 1);
                    Matcher match = row.matcher(raw);
                    if (match.matches()) {
                        int group = 1;
                        item.reference = code ? match.group(group++) : "";
                        item.description = match.group(group++).strip();
                        item.unit = unit ? match.group(group++).toUpperCase(Locale.ROOT) : "";
                        item.packaging = "Preço informado";
                        try {
                            item.quantity = quantity ? number(match.group(group++), 3) : null;
                            item.price = number(match.group(group), 2);
                        } catch (IllegalArgumentException invalid) {
                            item.price = null;
                        }
                        if (item.reference.length() > 80 || item.description.length() > 300) {
                            item.reference = "";
                            item.description = raw.substring(0, Math.min(300, raw.length()));
                            item.price = null;
                        }
                    }
                    item.reviewRequired = true;
                    item.extractionWarning = "Tabela genérica: confira a ordem das colunas e a apresentação comercial.";
                    items.add(item);
                }
                return new Parsed(true, items);
            }
            List<ImportItem> items = new ArrayList<>();
            for (String line : lines) if (!line.isBlank()) items.add(raw(line.strip(), items.size() + 1));
            return new Parsed(false, items);
        }
    }

    private ImportItem raw(String line, int index) {
        ImportItem item = new ImportItem();
        item.lineNumber = index;
        item.rawLine = line.substring(0, Math.min(line.length(), 2000));
        item.description = line.substring(0, Math.min(line.length(), 300));
        item.reviewRequired = true;
        item.extractionWarning = "Layout ou linha não reconhecida. Confira e complete os campos.";
        return item;
    }

    private BigDecimal number(String text, int scale) {
        String value = text.strip();
        if (value.contains(",")) value = value.replace(".", "").replace(",", ".");
        BigDecimal result = new BigDecimal(value);
        if (result.scale() > scale || result.precision() - result.scale() > 12) throw new IllegalArgumentException();
        return result;
    }

    public long identified(Parsed parsed) {
        return parsed.items().stream().filter(item -> item.price != null && !item.packaging.isBlank()).count();
    }
}
