package br.com.devops.importation;

import java.io.IOException;
import java.util.*;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.*;

public final class PdfWords {
    private PdfWords() {}

    public static List<DocumentWord> read(PDDocument document, int page) throws IOException {
        List<TextPosition> positions = new ArrayList<>();
        var stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> letters) {
                positions.addAll(letters);
            }
        };
        stripper.setSortByPosition(true);
        stripper.setStartPage(page + 1);
        stripper.setEndPage(page + 1);
        stripper.getText(document);
        List<DocumentWord> words = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        double x = 0, y = 0, right = 0, height = 0;
        TextPosition previous = null;
        for (TextPosition letter : positions) {
            String value = letter.getUnicode();
            boolean separated = previous != null && (Math.abs(letter.getYDirAdj() - previous.getYDirAdj()) > 2 ||
                    letter.getXDirAdj() - (previous.getXDirAdj() + previous.getWidthDirAdj()) > Math.max(1, previous.getWidthOfSpace() * 0.4));
            if (value.isBlank() || separated) {
                if (!text.isEmpty()) words.add(new DocumentWord(x * 4, (y - height) * 4, (right - x) * 4, height * 4, text.toString()));
                text.setLength(0);
            }
            if (!value.isBlank()) {
                if (text.isEmpty()) { x = letter.getXDirAdj(); y = letter.getYDirAdj(); height = letter.getHeightDir(); }
                text.append(value);
                right = letter.getXDirAdj() + letter.getWidthDirAdj();
                height = Math.max(height, letter.getHeightDir());
            }
            previous = letter;
        }
        if (!text.isEmpty()) words.add(new DocumentWord(x * 4, (y - height) * 4, (right - x) * 4, height * 4, text.toString()));
        return words;
    }
}
