package br.com.devops.importation;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OcrEngine {
    public record Read(String text, Double confidence) {}
    private final String command;
    private final int timeout;
    private final Semaphore slot = new Semaphore(1);

    public OcrEngine(@Value("${app.ocr.command:tesseract}") String command,
                     @Value("${app.ocr.timeout-seconds:15}") int timeout) {
        this.command = command;
        this.timeout = Math.max(1, Math.min(timeout, 30));
    }

    public Read read(BufferedImage image, long deadline) throws IOException {
        Path directory = null;
        Process process = null;
        boolean acquired = false;
        try {
            acquired = slot.tryAcquire(Math.max(1, Math.min(5000, remaining(deadline))), TimeUnit.MILLISECONDS);
            if (!acquired) throw new IOException("OCR ocupado. Tente novamente após a importação atual.");
            directory = Files.createTempDirectory("devops-ocr-");
            Path source = directory.resolve("entrada.png");
            Path output = directory.resolve("saida");
            ImageIO.write(image, "png", source.toFile());
            process = new ProcessBuilder(command, source.toString(), output.toString(), "-l", "por+eng", "--psm", "6", "tsv")
                    .redirectErrorStream(true).redirectOutput(directory.resolve("processo.log").toFile()).start();
            if (!process.waitFor(Math.max(1, Math.min(Duration.ofSeconds(timeout).toMillis(), remaining(deadline))), TimeUnit.MILLISECONDS)) {
                throw new IOException("O OCR excedeu o tempo limite. Divida o documento em arquivos menores.");
            }
            if (process.exitValue() != 0) throw new IOException("O OCR não conseguiu ler a imagem. Confira a instalação e a qualidade do arquivo.");
            Path tsv = directory.resolve("saida.tsv");
            if (!Files.exists(tsv) || Files.size(tsv) > 5000000) throw new IOException("Saída do OCR inválida ou muito extensa.");
            StringBuilder text = new StringBuilder();
            String previous = "";
            double confidence = 0;
            int words = 0;
            for (String line : Files.readAllLines(tsv, StandardCharsets.UTF_8)) {
                String[] cells = line.split("\t", 12);
                if (cells.length != 12 || !cells[0].equals("5") || cells[11].isBlank()) continue;
                String key = String.join(":", cells[1], cells[2], cells[3], cells[4]);
                if (!key.equals(previous)) {
                    if (!text.isEmpty()) text.append('\n');
                    previous = key;
                } else text.append(' ');
                text.append(cells[11]);
                try {
                    double value = Double.parseDouble(cells[10]);
                    if (value >= 0) { confidence += value; words++; }
                } catch (NumberFormatException ignored) {}
            }
            return new Read(text.toString(), words == 0 ? null : confidence / words);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("OCR interrompido.", exception);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                try { process.waitFor(3, TimeUnit.SECONDS); } catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            }
            if (acquired) slot.release();
            if (directory != null) {
                try (var paths = Files.walk(directory)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                }
            }
        }
    }

    private long remaining(long deadline) throws IOException {
        long millis = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (millis <= 0) throw new IOException("Tempo máximo da importação OCR excedido. Divida o documento.");
        return millis;
    }
}
