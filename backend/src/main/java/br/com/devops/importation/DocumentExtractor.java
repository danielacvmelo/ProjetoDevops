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
                    TableParser.Parsed parsed = tables.read(PdfWords.read(document, page));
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
        image = ImagePreparation.document(image);
        TableParser.Parsed best = new TableParser.Parsed(false, List.of());
        Double confidence = null;
        for (int angle : new int[]{0, 90, 180, 270}) {
            BufferedImage prepared = ImagePreparation.prepare(image, angle);
            BufferedImage readable = ImagePreparation.readable(prepared);
            OcrEngine.Read first = null;
            for (int mode : new int[]{3, 6}) {
                OcrEngine.Read read = ocr.read(readable, deadline, mode);
                List<DocumentWord> longWords = read.words().stream().filter(word -> word.text().length() >= 4).toList();
                if (longWords.size() >= 3 && longWords.stream().filter(word -> word.width() < word.height()).count() > longWords.size() * 0.6) continue;
                if (first == null) first = read;
                else if (new LayoutTableParser().tableHeader(first.words()).isEmpty() && new LayoutTableParser().tableHeader(read.words()).isPresent()) first = read;
                TableParser.Parsed parsed = tables.read(read.words());
                if (tables.identified(parsed) > tables.identified(best) || (best.items().isEmpty() && !parsed.items().isEmpty())) {
                    best = parsed;
                    confidence = read.confidence();
                }
            }
            var bands = ImagePreparation.tableRows(prepared);
            var header = first == null ? Optional.<LayoutTableParser.Header>empty() : new LayoutTableParser().tableHeader(first.words());
            if (!bands.isEmpty()) {
                LayoutTableParser.Header discovered = null;
                List<DocumentWord> recovered = new ArrayList<>();
                double totalConfidence = 0;
                int samples = 0;
                for (var band : bands) {
                    if (discovered == null && header.isPresent() && band.getCenterY() > header.get().bottom()) {
                        discovered = header.get();
                        recovered.addAll(discovered.words());
                    }
                    if (discovered != null && band.getCenterY() <= discovered.bottom()) continue;
                    List<DocumentWord> bandWords = new ArrayList<>();
                    boolean headerCandidate = discovered == null && header.isPresent() && band.getCenterY() >= header.get().words().stream().mapToDouble(DocumentWord::y).min().orElse(0);
                    var cells = discovered == null && !headerCandidate ? List.of(band) : ImagePreparation.tableCells(prepared, band);
                    for (var cell : cells) {
                        BufferedImage crop = new BufferedImage(cell.width + 20, cell.height + 20, BufferedImage.TYPE_INT_RGB);
                        var graphics = crop.createGraphics();
                        graphics.setColor(java.awt.Color.WHITE);
                        graphics.fillRect(0, 0, crop.getWidth(), crop.getHeight());
                        graphics.drawImage(readable.getSubimage(cell.x, cell.y, cell.width, cell.height), 10, 10, null);
                        graphics.dispose();
                        boolean numeric = discovered != null && new LayoutTableParser().priceCell(discovered, cell);
                        OcrEngine.Read read = ocr.read(crop, deadline, !numeric && discovered != null && cell.width < band.width * 0.25 ? 7 : 6, numeric);
                        for (DocumentWord word : read.words()) bandWords.add(new DocumentWord(word.x() + cell.x - 10, word.y() + cell.y - 10, word.width(), word.height(), word.text()));
                        if (read.confidence() != null) { totalConfidence += read.confidence(); samples++; }
                    }
                    if (discovered == null) {
                        discovered = new LayoutTableParser().tableHeader(bandWords).orElse(null);
                        if (discovered != null) recovered.addAll(discovered.words());
                    } else recovered.addAll(bandWords);
                }
                TableParser.Parsed parsed = tables.read(recovered);
                if (tables.identified(parsed) >= tables.identified(best) && !parsed.items().isEmpty()) {
                    best = parsed;
                    confidence = samples == 0 ? null : totalConfidence / samples;
                }
                if (discovered != null) {
                    int expected = 0;
                    for (var band : bands) if (band.getCenterY() > discovered.bottom()) expected += discovered.prices();
                    if (expected > 0 && tables.identified(best) >= expected && best.items().stream().allMatch(item -> item.price != null)) break;
                }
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
