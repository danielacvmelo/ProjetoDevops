package br.com.devops.importation;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

public final class ImagePreparation {
    private ImagePreparation() {}

    public static BufferedImage decode(byte[] bytes) throws IOException {
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Imagem inválida.");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > 24000000 || pixels < 100) throw new IOException("A imagem deve ter no máximo 24 megapixels.");
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    public static BufferedImage prepare(BufferedImage original, int rotation) {
        BufferedImage turned = rotate(original, rotation);
        BufferedImage gray = new BufferedImage(turned.getWidth(), turned.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = gray.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, gray.getWidth(), gray.getHeight());
        graphics.drawImage(turned, 0, 0, null);
        graphics.dispose();
        int left = gray.getWidth(), top = gray.getHeight(), right = 0, bottom = 0;
        for (int y = 0; y < gray.getHeight(); y++) {
            for (int x = 0; x < gray.getWidth(); x++) {
                if (gray.getRaster().getSample(x, y, 0) < 150) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        if (right > left && bottom > top) gray = gray.getSubimage(left, top, right - left + 1, bottom - top + 1);
        double factor = Math.min(3, Math.min(3200.0 / gray.getWidth(), 3200.0 / gray.getHeight()));
        int width = Math.max(1, (int) (gray.getWidth() * factor));
        int height = Math.max(1, (int) (gray.getHeight() * factor));
        BufferedImage scaled = new BufferedImage(width + 60, height + 60, BufferedImage.TYPE_BYTE_GRAY);
        graphics = scaled.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, scaled.getWidth(), scaled.getHeight());
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(gray, 30, 30, width, height, null);
        graphics.dispose();
        double angle = skew(scaled);
        return Math.abs(angle) < 0.2 ? scaled : rotate(scaled, angle);
    }

    public static BufferedImage rotate(BufferedImage image, double degrees) {
        double radians = Math.toRadians(degrees);
        double sin = Math.abs(Math.sin(radians)), cos = Math.abs(Math.cos(radians));
        int width = (int) Math.ceil(image.getWidth() * cos + image.getHeight() * sin);
        int height = (int) Math.ceil(image.getWidth() * sin + image.getHeight() * cos);
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.translate(width / 2.0, height / 2.0);
        graphics.rotate(radians);
        graphics.translate(-image.getWidth() / 2.0, -image.getHeight() / 2.0);
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return result;
    }

    private static double skew(BufferedImage image) {
        int step = Math.max(2, image.getWidth() / 700);
        double bestAngle = 0, bestScore = -1;
        for (double angle = -5; angle <= 5; angle += 0.5) {
            double sin = Math.sin(Math.toRadians(angle)), cos = Math.cos(Math.toRadians(angle));
            int[] rows = new int[image.getHeight() + image.getWidth() + 10];
            for (int y = 0; y < image.getHeight(); y += step) {
                for (int x = 0; x < image.getWidth(); x += step) {
                    if ((image.getRGB(x, y) & 255) < 120) {
                        int row = (int) (x * sin + y * cos + image.getWidth() / 2.0);
                        if (row >= 0 && row < rows.length) rows[row]++;
                    }
                }
            }
            double score = 0;
            for (int count : rows) score += (double) count * count;
            if (score > bestScore) {
                bestScore = score;
                bestAngle = angle;
            }
        }
        return bestAngle;
    }
}
