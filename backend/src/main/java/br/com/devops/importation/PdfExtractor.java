package br.com.devops.importation;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import br.com.devops.shared.Text;

@Component
public class PdfExtractor {
    private static final String AMOUNT = "(?:R\\$\\s*)?(-?[\\d.]+(?:,\\d{1,2})?)";
    private static final Pattern FIRST = Pattern.compile("^(\\S+)\\s+(.+?)\\s+(\\S+)\\s+" + AMOUNT + "\\s+" + AMOUNT + "$");
    private static final Pattern SECOND = Pattern.compile("^(.+?)\\s+" + AMOUNT + "\\s+" + AMOUNT + "$");

    public List<ImportItem> extract(byte[] bytes) throws IOException {
        try (var document = Loader.loadPDF(bytes)) {
            if (document.getNumberOfPages() > 100) throw new IOException("O limite é de 100 páginas.");
            if (!document.getCurrentAccessPermission().canExtractContent()) throw new IOException("O PDF não permite extração.");
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document);
            if (text.isBlank()) throw new IOException("O PDF não contém texto extraível. OCR não está disponível.");
            return parse(text);
        }
    }

    List<ImportItem> parse(String text) throws IOException {
        String normalized = Text.normalize(text);
        boolean first = normalized.contains("ref. interna") && normalized.contains("preco kg") && normalized.contains("preco fardo");
        boolean second = normalized.contains("descricao") && normalized.contains("atacado") && normalized.contains("varejo");
        if (first == second) throw new IOException("Layout não reconhecido ou ambíguo. Use um dos formatos do professor.");
        List<ImportItem> items = new ArrayList<>();
        int lineNumber = 0;
        for (String line : text.split("\\R")) {
            lineNumber++;
            String raw = line.strip();
            String header = Text.normalize(raw);
            if (raw.isBlank() || (first && header.startsWith("ref. interna")) ||
                    (second && header.startsWith("descricao") && header.contains("atacado"))) continue;
            Matcher match = (first ? FIRST : SECOND).matcher(raw);
            if (match.matches()) {
                String reference = first ? match.group(1) : "";
                String description = match.group(first ? 2 : 1).strip();
                String unit = first ? match.group(3) : "";
                String[] columns = first ? new String[]{"Preço KG", "Preço Fardo"} : new String[]{"ATACADO", "VAREJO"};
                int valueGroup = first ? 4 : 2;
                if (reference.length() <= 80 && description.length() <= 300 && unit.length() <= 30) {
                    for (int index = 0; index < 2; index++) {
                        ImportItem item = row(lineNumber, raw);
                        item.reference = reference;
                        item.description = description;
                        item.unit = unit;
                        item.packaging = columns[index];
                        try {
                            item.price = amount(match.group(valueGroup + index));
                        } catch (IllegalArgumentException exception) {
                            item.error = "Preço não reconhecido. Confira a linha original.";
                        }
                        items.add(item);
                    }
                } else items.add(row(lineNumber, raw));
            } else items.add(row(lineNumber, raw));
            if (items.size() > 2000) throw new IOException("O limite é de 2000 itens por documento.");
        }
        for (int index = 0; index < items.size(); index++) items.get(index).lineNumber = index + 1;
        return items;
    }

    private ImportItem row(int lineNumber, String raw) {
        ImportItem item = new ImportItem();
        item.lineNumber = lineNumber;
        item.rawLine = raw.substring(0, Math.min(2000, raw.length()));
        item.error = "Linha não reconhecida. Corrija os campos antes de confirmar.";
        return item;
    }

    private BigDecimal amount(String value) {
        String normalized = value.strip();
        if (normalized.contains(",")) normalized = normalized.replace(".", "").replace(",", ".");
        BigDecimal result = new BigDecimal(normalized);
        if (result.scale() > 2 || result.precision() - result.scale() > 12) throw new IllegalArgumentException();
        return result;
    }
}
