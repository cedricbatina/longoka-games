package com.longoka.games.orchestration;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

/** Headless Java 17 typography measurements in pixel coordinates; no rendering authority. */
public final class DesignTypography {
    private DesignTypography() {}
    private static final FontRenderContext FRC = new FontRenderContext(new AffineTransform(), true, true);
    public record Line(String text, float advance, float inkLeft, float inkRight, float baseline, float inkTop, float inkBottom) {}
    public record Measurement(List<Line> lines, float width, float height, boolean fits) {}

    /** Measures wrapped text, including actual ink overhangs and explicit paragraph breaks. */
    public static Measurement measure(String text, Font font, float width, float height) {
        if (text == null || text.isBlank() || text.length() > 8192 || font == null ||
            !Float.isFinite(width) || !Float.isFinite(height) || width < 1 || height < 1 ||
            !Float.isFinite(font.getSize2D()) || font.getSize2D() < 1 || font.getSize2D() > 512)
            throw new IllegalArgumentException("invalid typography input");
        if (font.canDisplayUpTo(text.replace("\n", "").replace("\r", "")) != -1)
            throw new IllegalArgumentException("unsupported glyph");
        List<Line> lines = new ArrayList<>();
        float y = 0, max = 0;
        boolean fits = true;
        for (String paragraph : text.split("\\R", -1)) {
            if (paragraph.isEmpty()) { y += font.getLineMetrics(" ", FRC).getHeight(); continue; }
            AttributedString attributed = new AttributedString(paragraph);
            attributed.addAttribute(TextAttribute.FONT, font);
            LineBreakMeasurer measurer = new LineBreakMeasurer(attributed.getIterator(), FRC);
            while (measurer.getPosition() < paragraph.length()) {
                int start = measurer.getPosition();
                TextLayout line = measurer.nextLayout(width);
                int end = measurer.getPosition();
                if (line == null || end <= start) throw new IllegalStateException("line measurement stalled");
                var ink = line.getBounds();
                float baseline = y + line.getAscent();
                float left = (float)ink.getMinX(), right = (float)ink.getMaxX();
                float top = baseline + (float)ink.getMinY(), bottom = baseline + (float)ink.getMaxY();
                float occupied = Math.max(line.getAdvance(), right) - Math.min(0, left);
                max = Math.max(max, occupied);
                fits &= left >= -0.01f && right <= width + 0.01f && top >= -0.01f && bottom <= height + 0.01f && line.getAdvance() <= width + 0.01f;
                lines.add(new Line(paragraph.substring(start,end), line.getAdvance(),left,right,baseline,top,bottom));
                y = baseline + line.getDescent() + line.getLeading();
            }
        }
        return new Measurement(List.copyOf(lines), max, y, fits && y <= height + 0.01f);
    }
}
