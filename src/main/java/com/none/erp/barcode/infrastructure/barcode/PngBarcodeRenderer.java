package com.none.erp.barcode.infrastructure.barcode;

import org.springframework.stereotype.Component;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Renders Code 128 module sequences into printable PNG label sheets (item 55). Labels are
 * stacked vertically on one sheet; each label shows the barcode bars plus the mandatory text
 * lines: organization name, product title, barcode value, MRP, and effective MRP / our price.
 * Blank lines are skipped so organizations can hide fields via their barcode configuration.
 * Uses only the JDK (BufferedImage/ImageIO), so no additional dependency is introduced.
 */
@Component
public class PngBarcodeRenderer {

    public enum LabelSize {
        SMALL,
        MEDIUM,
        LARGE
    }

    public record Label(
            String bits,
            String organizationName,
            String title,
            String subtitle,
            String mrpLine,
            String priceLine) {

        public Label(String bits, String title, String subtitle) {
            this(bits, null, title, subtitle, null, null);
        }
    }

    private record LabelMetrics(
            int moduleWidthPx,
            int barHeightPx,
            Font orgFont,
            Font titleFont,
            Font subtitleFont,
            Font priceFont,
            int orgBandPx,
            int titleBandPx,
            int subtitleBandPx,
            int priceBandPx) {
    }

    private static final int QUIET_ZONE_MODULES = 10;
    private static final int TEXT_GAP_PX = 6;
    private static final int LABEL_GAP_PX = 28;

    public byte[] renderPng(List<Label> labels) {
        return renderPng(labels, LabelSize.MEDIUM);
    }

    public byte[] renderPng(List<Label> labels, LabelSize size) {
        if (labels == null || labels.isEmpty()) {
            throw new IllegalArgumentException("At least one label is required");
        }
        LabelMetrics metrics = metricsFor(size == null ? LabelSize.MEDIUM : size);
        int quietZonePx = QUIET_ZONE_MODULES * metrics.moduleWidthPx();
        int textHeight = metrics.orgBandPx() + metrics.titleBandPx()
                + metrics.subtitleBandPx() + 2 * metrics.priceBandPx();
        int labelHeight = quietZonePx + metrics.barHeightPx() + TEXT_GAP_PX + textHeight;
        int longestBits = labels.stream().mapToInt(label -> label.bits().length()).max().orElse(0);
        int imageWidth = longestBits * metrics.moduleWidthPx() + 2 * quietZonePx;
        int imageHeight = labels.size() * labelHeight + (labels.size() - 1) * LABEL_GAP_PX;

        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = image.createGraphics();
        try {
            g2.setColor(Color.WHITE);
            g2.fillRect(0, 0, imageWidth, imageHeight);
            int yTop = 0;
            for (Label label : labels) {
                int barOffsetX = (imageWidth - label.bits().length() * metrics.moduleWidthPx()) / 2;
                drawBars(g2, label.bits(), metrics.moduleWidthPx(), barOffsetX, yTop, metrics.barHeightPx());
                int baseline = yTop + quietZonePx + metrics.barHeightPx() + TEXT_GAP_PX;
                baseline = drawLine(g2, label.organizationName(), metrics.orgFont(),
                        imageWidth, baseline, metrics.orgBandPx());
                baseline = drawLine(g2, label.title(), metrics.titleFont(),
                        imageWidth, baseline, metrics.titleBandPx());
                baseline = drawLine(g2, label.subtitle(), metrics.subtitleFont(),
                        imageWidth, baseline, metrics.subtitleBandPx());
                baseline = drawLine(g2, label.mrpLine(), metrics.priceFont(),
                        imageWidth, baseline, metrics.priceBandPx());
                drawLine(g2, label.priceLine(), metrics.priceFont(),
                        imageWidth, baseline, metrics.priceBandPx());
                yTop += labelHeight + LABEL_GAP_PX;
            }
        } finally {
            g2.dispose();
        }
        return toPngBytes(image);
    }

    private LabelMetrics metricsFor(LabelSize size) {
        return switch (size) {
            case SMALL -> new LabelMetrics(1, 60,
                    new Font(Font.SANS_SERIF, Font.BOLD, 11),
                    new Font(Font.SANS_SERIF, Font.BOLD, 11),
                    new Font(Font.SANS_SERIF, Font.PLAIN, 10),
                    new Font(Font.SANS_SERIF, Font.BOLD, 10),
                    14, 14, 12, 12);
            case LARGE -> new LabelMetrics(3, 110,
                    new Font(Font.SANS_SERIF, Font.BOLD, 16),
                    new Font(Font.SANS_SERIF, Font.BOLD, 18),
                    new Font(Font.SANS_SERIF, Font.PLAIN, 15),
                    new Font(Font.SANS_SERIF, Font.BOLD, 16),
                    20, 22, 18, 20);
            default -> new LabelMetrics(2, 80,
                    new Font(Font.SANS_SERIF, Font.BOLD, 12),
                    new Font(Font.SANS_SERIF, Font.BOLD, 14),
                    new Font(Font.SANS_SERIF, Font.PLAIN, 12),
                    new Font(Font.SANS_SERIF, Font.BOLD, 13),
                    15, 18, 15, 16);
        };
    }

    private int drawLine(Graphics2D g2, String text, Font font, int imageWidth,
                         int bandTop, int bandHeight) {
        if (text != null && !text.isBlank()) {
            drawCenteredText(g2, text, font, imageWidth, bandTop + bandHeight - 3);
        }
        return bandTop + bandHeight;
    }

    private void drawBars(Graphics2D g2, String bits, int moduleWidthPx, int offsetX, int yTop,
                          int barHeightPx) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setColor(Color.BLACK);
        int runStart = -1;
        for (int i = 0; i <= bits.length(); i++) {
            boolean bar = i < bits.length() && bits.charAt(i) == '1';
            if (bar && runStart < 0) {
                runStart = i;
            } else if (!bar && runStart >= 0) {
                g2.fillRect(offsetX + runStart * moduleWidthPx, yTop,
                        (i - runStart) * moduleWidthPx, barHeightPx);
                runStart = -1;
            }
        }
    }

    private void drawCenteredText(Graphics2D g2, String text, Font font, int imageWidth, int baselineY) {
        if (text == null || text.isBlank()) {
            return;
        }
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setFont(font);
        g2.setColor(Color.BLACK);
        FontMetrics metrics = g2.getFontMetrics();
        g2.drawString(text, Math.max((imageWidth - metrics.stringWidth(text)) / 2, 0), baselineY);
    }

    private byte[] toPngBytes(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not render barcode PNG", e);
        }
    }
}
