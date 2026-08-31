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
 * Renders Code 128 module sequences into printable PNG label sheets. Labels are stacked
 * vertically on one sheet; each label shows the barcode bars plus two centered text lines.
 * Uses only the JDK (BufferedImage/ImageIO), so no additional dependency is introduced.
 */
@Component
public class PngBarcodeRenderer {

    private static final int MODULE_WIDTH_PX = 2;
    private static final int QUIET_ZONE_MODULES = 10;
    private static final int QUIET_ZONE_PX = QUIET_ZONE_MODULES * MODULE_WIDTH_PX;
    private static final int BAR_HEIGHT_PX = 80;
    private static final int TEXT_GAP_PX = 6;
    private static final int TITLE_BAND_PX = 18;
    private static final int SUBTITLE_BAND_PX = 15;
    private static final int LABEL_GAP_PX = 28;
    private static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 14);
    private static final Font SUBTITLE_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

    public record Label(String bits, String title, String subtitle) {
    }

    public byte[] renderPng(List<Label> labels) {
        if (labels == null || labels.isEmpty()) {
            throw new IllegalArgumentException("At least one label is required");
        }
        int labelHeight = QUIET_ZONE_PX + BAR_HEIGHT_PX + TEXT_GAP_PX + TITLE_BAND_PX + SUBTITLE_BAND_PX;
        int longestBits = labels.stream().mapToInt(label -> label.bits().length()).max().orElse(0);
        int imageWidth = longestBits * MODULE_WIDTH_PX + 2 * QUIET_ZONE_PX;
        int imageHeight = labels.size() * labelHeight + (labels.size() - 1) * LABEL_GAP_PX;

        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = image.createGraphics();
        try {
            g2.setColor(Color.WHITE);
            g2.fillRect(0, 0, imageWidth, imageHeight);
            int yTop = 0;
            for (Label label : labels) {
                int barOffsetX = (imageWidth - label.bits().length() * MODULE_WIDTH_PX) / 2;
                drawBars(g2, label.bits(), barOffsetX, yTop);
                int textTop = yTop + QUIET_ZONE_PX + BAR_HEIGHT_PX + TEXT_GAP_PX;
                drawCenteredText(g2, label.title(), TITLE_FONT, imageWidth, textTop + 13);
                drawCenteredText(g2, label.subtitle(), SUBTITLE_FONT, imageWidth, textTop + TITLE_BAND_PX + 12);
                yTop += labelHeight + LABEL_GAP_PX;
            }
        } finally {
            g2.dispose();
        }
        return toPngBytes(image);
    }

    private void drawBars(Graphics2D g2, String bits, int offsetX, int yTop) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setColor(Color.BLACK);
        int runStart = -1;
        for (int i = 0; i <= bits.length(); i++) {
            boolean bar = i < bits.length() && bits.charAt(i) == '1';
            if (bar && runStart < 0) {
                runStart = i;
            } else if (!bar && runStart >= 0) {
                g2.fillRect(offsetX + runStart * MODULE_WIDTH_PX, yTop,
                        (i - runStart) * MODULE_WIDTH_PX, BAR_HEIGHT_PX);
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
