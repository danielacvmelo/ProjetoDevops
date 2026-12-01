package br.com.devops.importation;

import java.util.*;
import java.util.stream.Collectors;

public record DocumentWord(double x, double y, double width, double height, String text) {
    public double centerX() { return x + width / 2; }
    public double centerY() { return y + height / 2; }

    public static List<List<DocumentWord>> rows(List<DocumentWord> words) {
        List<DocumentWord> sorted = new ArrayList<>(words.stream().filter(word -> !clean(word.text()).isBlank()).toList());
        sorted.sort(Comparator.comparingDouble(DocumentWord::centerY).thenComparingDouble(DocumentWord::x));
        List<List<DocumentWord>> rows = new ArrayList<>();
        for (DocumentWord word : sorted) {
            List<DocumentWord> row = rows.isEmpty() ? null : rows.getLast();
            if (row == null || Math.abs(row.getFirst().centerY() - word.centerY()) > Math.max(8, Math.max(row.getFirst().height(), word.height()) * 0.6)) {
                row = new ArrayList<>();
                rows.add(row);
            }
            row.add(word);
        }
        return rows;
    }

    public static String line(List<DocumentWord> words) {
        return words.stream().sorted(Comparator.comparingDouble(DocumentWord::x)).map(DocumentWord::text)
                .map(DocumentWord::clean).filter(text -> !text.isBlank())
                .collect(Collectors.joining(" ")).replaceAll("(?<=\\d)\\s*([,.])\\s*(?=\\d)", "$1");
    }

    public static String clean(String text) {
        return text.replaceAll("^[|¦\\[\\](){}“”‘’;:]+|[|¦\\[\\](){}“”‘’;:]+$", "").strip();
    }

    public static String text(List<DocumentWord> words) {
        return rows(words).stream().map(DocumentWord::line).collect(Collectors.joining("\n"));
    }
}
