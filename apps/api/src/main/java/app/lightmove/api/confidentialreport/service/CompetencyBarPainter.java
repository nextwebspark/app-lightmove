package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.model.TemplateImage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import javax.imageio.ImageIO;

/**
 * A score out of ten as the Standard template draws it: ten segments, as many filled in the accent colour as the score
 * rounds to, the rest in a pale track. A picture rather than shaded table cells, so Word and the PDF converter draw it
 * the same; painted at twice the size it is shown, so it stays sharp in print.
 */
final class CompetencyBarPainter {

    static final int SEGMENTS = 10;
    static final int WIDTH_PX = 400;
    static final int HEIGHT_PX = 20;
    private static final int GAP_PX = 4;
    private static final Color TRACK = new Color(0xE9, 0xEC, 0xEF);

    private CompetencyBarPainter() {
    }

    static TemplateImage paint(BigDecimal score, String accentColour) {
        int filled = score.setScale(0, RoundingMode.HALF_UP).max(BigDecimal.ZERO).min(BigDecimal.TEN).intValue();
        Color accent = Color.decode(accentColour);
        BufferedImage bar = new BufferedImage(WIDTH_PX, HEIGHT_PX, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = bar.createGraphics();
        try {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                int from = Math.round(segment * (WIDTH_PX + GAP_PX) / (float) SEGMENTS);
                int to = Math.round((segment + 1) * (WIDTH_PX + GAP_PX) / (float) SEGMENTS) - GAP_PX;
                graphics.setColor(segment < filled ? accent : TRACK);
                graphics.fillRect(from, 0, to - from, HEIGHT_PX);
            }
        } finally {
            graphics.dispose();
        }
        return new TemplateImage(png(bar), "image/png", WIDTH_PX, HEIGHT_PX);
    }

    private static byte[] png(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException failure) {
            throw new UncheckedIOException("a rating bar could not be painted", failure);
        }
    }
}
