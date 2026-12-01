package br.com.devops.importation;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.rendering.PDFRenderer;

final class OcrSamples {
    static byte[] image(String format, int rotation) throws Exception {
        return image("Fornecedor_1.pdf", format, rotation);
    }

    static byte[] image(String filename, String format, int rotation) throws Exception {
        try (var document = Loader.loadPDF(Files.readAllBytes(Path.of("../docs/exemplos").resolve(filename)));
             var output = new ByteArrayOutputStream()) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 220);
            ImageIO.write(ImagePreparation.rotate(page, rotation), format, output);
            return output.toByteArray();
        }
    }

    static byte[] scan(boolean mixed) throws Exception {
        try (var original = Loader.loadPDF(Files.readAllBytes(Path.of("../docs/exemplos/Fornecedor_1.pdf")));
             var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            if (mixed) document.importPage(original.getPage(0));
            PDPage page = new PDPage();
            document.addPage(page);
            var image = new PDFRenderer(original).renderImageWithDPI(0, 220);
            var object = LosslessFactory.createFromImage(document, image);
            try (var content = new PDPageContentStream(document, page)) {
                content.drawImage(object, 0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    static byte[] skewed() throws Exception {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(image("png", 0)));
        var output = new ByteArrayOutputStream();
        ImageIO.write(ImagePreparation.rotate(source, 3), "jpeg", output);
        return output.toByteArray();
    }

    static byte[] unreadable() throws Exception {
        BufferedImage image = new BufferedImage(600, 250, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 600, 250);
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font("SansSerif", Font.PLAIN, 30));
        graphics.drawString("Documento fora do formato", 20, 100);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
