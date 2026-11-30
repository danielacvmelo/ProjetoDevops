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
        double factor = Math.min(2, Math.min(1800.0 / gray.getWidth(), 1800.0 / gray.getHeight()));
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

    public static BufferedImage readable(BufferedImage image) {
        return normalizeHeaders(rotate(image, 0));
    }

    public static java.util.List<Rectangle> tableRows(BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        java.util.List<int[]> boundaries = new java.util.ArrayList<>();
        for (int y = 0; y < height; y++) {
            int run = 0, longest = 0, count = 0, left = width, right = 0;
            for (int x = 0; x < width; x++) {
                if (linePixel(image, x, y, true)) {
                    run++;
                    count++;
                    longest = Math.max(longest, run);
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                } else run = 0;
            }
            if (longest < width * 0.2 && count < width * 0.55) continue;
            if (!boundaries.isEmpty() && y - boundaries.getLast()[1] <= 3) {
                int[] previous = boundaries.getLast();
                previous[1] = y;
                previous[2] = Math.min(previous[2], left);
                previous[3] = Math.max(previous[3], right);
            } else boundaries.add(new int[]{y, y, left, right});
        }
        if (boundaries.size() < 4) return java.util.List.of();
        java.util.List<Integer> gaps = new java.util.ArrayList<>();
        for (int index = 1; index < boundaries.size(); index++) {
            int gap = boundaries.get(index)[0] - boundaries.get(index - 1)[1];
            if (gap > 8) gaps.add(gap);
        }
        if (gaps.isEmpty()) return java.util.List.of();
        gaps.sort(Integer::compareTo);
        int median = gaps.get(gaps.size() / 2);
        java.util.List<Rectangle> rows = new java.util.ArrayList<>();
        for (int index = 1; index < boundaries.size(); index++) {
            int[] previous = boundaries.get(index - 1), next = boundaries.get(index);
            boolean changedFrame = Math.abs(previous[2] - next[2]) > width * 0.05 || Math.abs(previous[3] - next[3]) > width * 0.05;
            if (index == boundaries.size() - 1 && changedFrame && next[0] - previous[1] > median * 1.4) continue;
            int top = previous[1] + 3, bottom = next[0] - 2;
            int left = Math.max(previous[2], next[2]) + 3, right = Math.min(previous[3], next[3]) - 2;
            if (bottom - top > 8 && bottom - top < median * 2 && right - left > width * 0.35) rows.add(new Rectangle(left, top, right - left, bottom - top));
        }
        return rows.size() <= 60 ? rows : java.util.List.of();
    }

    public static java.util.List<Rectangle> tableCells(BufferedImage image, Rectangle row) {
        java.util.List<int[]> separators = new java.util.ArrayList<>();
        for (int x = row.x; x < row.x + row.width; x++) {
            int dark = 0;
            for (int y = row.y; y < row.y + row.height; y++) if (linePixel(image, x, y, false)) dark++;
            if (dark < row.height * 0.9) continue;
            if (!separators.isEmpty() && x - separators.getLast()[1] <= 2) separators.getLast()[1] = x;
            else separators.add(new int[]{x, x});
        }
        java.util.List<Rectangle> cells = new java.util.ArrayList<>();
        int left = row.x;
        for (int[] separator : separators) {
            if (separator[1] - separator[0] > row.width * 0.05) continue;
            if (separator[0] - left > 12) cells.add(new Rectangle(left, row.y, separator[0] - left - 1, row.height));
            left = separator[1] + 2;
        }
        if (row.x + row.width - left > 12) cells.add(new Rectangle(left, row.y, row.x + row.width - left, row.height));
        return cells.isEmpty() || cells.size() > 16 ? java.util.List.of(row) : cells;
    }

    private static boolean linePixel(BufferedImage image, int x, int y, boolean horizontal) {
        int distance = Math.max(3, Math.min(image.getWidth(), image.getHeight()) / 250);
        int before = image.getRGB(horizontal ? x : Math.max(0, x - distance), horizontal ? Math.max(0, y - distance) : y) & 255;
        int after = image.getRGB(horizontal ? x : Math.min(image.getWidth() - 1, x + distance), horizontal ? Math.min(image.getHeight() - 1, y + distance) : y) & 255;
        return (image.getRGB(x, y) & 255) + 8 < (before + after) / 2;
    }

    private static BufferedImage normalizeHeaders(BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        boolean[] darkRows = new boolean[height];
        for (int y = 0; y < height; y++) {
            int dark = 0;
            for (int x = 0; x < width; x++) if ((image.getRGB(x, y) & 255) < 160) dark++;
            darkRows[y] = dark > width * 0.55;
        }
        for (int top = 0; top < height; top++) {
            if (!darkRows[top]) continue;
            int bottom = top;
            while (bottom < height && darkRows[bottom]) bottom++;
            if (bottom - top < 8) { top = bottom; continue; }
            int left = width, right = 0;
            for (int y = top; y < bottom; y++) for (int x = 0; x < width; x++) {
                if ((image.getRGB(x, y) & 255) < 160) { left = Math.min(left, x); right = Math.max(right, x); }
            }
            for (int y = top; y < bottom; y++) for (int x = left; x <= right; x++) {
                int value = 255 - (image.getRGB(x, y) & 255);
                image.setRGB(x, y, new Color(value, value, value).getRGB());
            }
            top = bottom;
        }
        return image;
    }

    public static BufferedImage document(BufferedImage original) {
        double scale = Math.min(1, 800.0 / Math.max(original.getWidth(), original.getHeight()));
        int width = Math.max(1, (int) (original.getWidth() * scale));
        int height = Math.max(1, (int) (original.getHeight() * scale));
        BufferedImage preview = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = preview.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(original, 0, 0, width, height, null);
        graphics.dispose();
        boolean[] visited = new boolean[width * height];
        int[] queue = new int[visited.length];
        int[] steps = {-1, 1, -width, width};
        int largest = 0;
        Rectangle bounds = null;
        for (int start = 0; start < visited.length; start++) {
            if (visited[start]) continue;
            visited[start] = true;
            if (!light(preview.getRGB(start % width, start / width))) continue;
            int head = 0, tail = 1;
            queue[0] = start;
            int left = width, right = 0, top = height, bottom = 0;
            while (head < tail) {
                int point = queue[head++], x = point % width, y = point / width;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
                for (int step : steps) {
                    int next = point + step;
                    if (next < 0 || next >= visited.length || (step == -1 && x == 0) || (step == 1 && x == width - 1) || visited[next]) continue;
                    visited[next] = true;
                    if (light(preview.getRGB(next % width, next / width))) queue[tail++] = next;
                }
            }
            if (tail > largest && right - left > width / 5 && bottom - top > height / 5) {
                largest = tail;
                bounds = new Rectangle(left, top, right - left + 1, bottom - top + 1);
            }
        }
        if (bounds == null || largest < visited.length * 0.12 || bounds.width * bounds.height > visited.length * 0.95) return original;
        if (bounds.width > width * 0.75 && bounds.height < height * 0.85) return original;
        int left = (int) (bounds.x / scale), top = (int) (bounds.y / scale);
        int right = Math.min(original.getWidth(), (int) ((bounds.x + bounds.width) / scale));
        int bottom = Math.min(original.getHeight(), (int) ((bounds.y + bounds.height) / scale));
        return original.getSubimage(left, top, right - left, bottom - top);
    }

    private static boolean light(int color) {
        return ((color >> 16) & 255) > 210 && ((color >> 8) & 255) > 210 && (color & 255) > 210;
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
