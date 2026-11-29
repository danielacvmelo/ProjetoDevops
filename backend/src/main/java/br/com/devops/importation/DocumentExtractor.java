package br.com.devops.importation;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class DocumentExtractor {
    private final OcrEngine ocr;
    private final TableParser tables;

    public DocumentExtractor(OcrEngine ocr, TableParser tables) {
        this.ocr = ocr;
        this.tables = tables;
    }

    public DocumentExtraction extract(byte[] bytes) throws IOException {
        String type = DocumentType.detect(bytes);
        List<ImportItem> items = new ArrayList<>();
        Set<String> methods = new HashSet<>();
        List<String> warnings = new ArrayList<>();
        long deadline = System.nanoTime() + Duration.ofSeconds(45).toNanos();
        if (!type.equals("application/pdf")) {
            items.addAll(image(ImagePreparation.decode(bytes), deadline));
            methods.add("OCR");
        } else {
            try (var document = Loader.loadPDF(bytes)) {
                if (!document.getCurrentAccessPermission().canExtractContent()) throw new IOException("PDF protegido contra extração.");
                if (document.getNumberOfPages() > 100) throw new IOException("O limite é de 100 páginas de texto.");
                PDFRenderer renderer = new PDFRenderer(document);
                int ocrPages = 0;
                for (int page = 0; page < document.getNumberOfPages(); page++) {
                    var stripper = new PDFTextStripper();
                    stripper.setSortByPosition(true);
                    stripper.setStartPage(page + 1);
                    stripper.setEndPage(page + 1);
                    String text = stripper.getText(document);
                    TableParser.Parsed parsed = tables.read(text);
                    if (parsed.recognized() && tables.identified(parsed) > 0) {
                        items.addAll(parsed.items());
                        methods.add("TEXT");
                    } else {
                        if (++ocrPages > 10) throw new IOException("O limite é de 10 páginas que precisam de OCR.");
                        var box = document.getPage(page).getCropBox();
                        double area = Math.abs((double) box.getWidth() * box.getHeight());
                        if (area <= 0) throw new IOException("Dimensões da página inválidas.");
                        float dpi = (float) Math.min(250, 72 * Math.sqrt(20000000 / area));
                        List<ImportItem> recovered = image(renderer.renderImageWithDPI(page, dpi), deadline);
                        if (recovered.isEmpty() && !text.isBlank()) recovered = parsed.items();
                        if (recovered.isEmpty()) {
                            ImportItem pending = new ImportItem();
                            pending.rawLine = "Página " + (page + 1) + " sem texto legível.";
                            pending.reviewRequired = true;
                            pending.extractionWarning = pending.rawLine;
                            recovered = List.of(pending);
                        }
                        items.addAll(recovered);
                        methods.add("OCR");
                        warnings.add("Página " + (page + 1) + " processada por OCR.");
                    }
                    if (items.size() > 2000) throw new IOException("O limite é de 2000 itens.");
                }
            }
        }
        if (items.size() > 2000) throw new IOException("O limite é de 2000 itens.");
        if (items.isEmpty()) throw new IOException("Nenhum texto legível foi encontrado. Envie uma imagem mais nítida.");
        for (int index = 0; index < items.size(); index++) items.get(index).lineNumber = index + 1;
        String method = methods.size() > 1 ? "MIXED" : methods.iterator().next();
        if (methods.contains("OCR")) warnings.add("OCR exige conferência humana de descrição, unidade, modalidade e preço.");
        String warning = String.join(" ", warnings);
        return new DocumentExtraction(type, method, warning.substring(0, Math.min(2000, warning.length())), items);
    }

    private List<ImportItem> image(BufferedImage image, long deadline) throws IOException {
        TableParser.Parsed best = new TableParser.Parsed(false, List.of());
        Double confidence = null;
        for (int angle : new int[]{0, 90, 180, 270}) {
            OcrEngine.Read read = ocr.read(ImagePreparation.prepare(image, angle), deadline);
            TableParser.Parsed parsed = tables.read(read.text());
            if (tables.identified(parsed) > tables.identified(best) || (best.items().isEmpty() && !parsed.items().isEmpty())) {
                best = parsed;
                confidence = read.confidence();
            }
            if (parsed.recognized() && tables.identified(parsed) > 0) {
                best = parsed;
                confidence = read.confidence();
                break;
            }
        }
        for (ImportItem item : best.items()) {
            item.reviewRequired = true;
            item.ocrConfidence = confidence;
            item.extractionWarning = "Item lido por OCR. Confira os campos antes de confirmar.";
        }
        return best.items();
    }
}
