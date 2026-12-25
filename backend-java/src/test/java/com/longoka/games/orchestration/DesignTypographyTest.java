package com.longoka.games.orchestration;

import java.awt.Font;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DesignTypographyTest {
    private final Font font = new Font("Serif", Font.PLAIN, 30);
    private final String title = "Les fondements du kikongo littéraire";
    @Test void fittingTitle() {
        var result = DesignTypography.measure(title, font, 500, 200);
        assertTrue(result.fits());
        assertFalse(result.lines().isEmpty());
    }
    @Test void rejectsOverflow() {
        assertFalse(DesignTypography.measure(title, font, 100, 20).fits());
    }
    @Test void rejectsOversizedGlyph() {
        assertFalse(DesignTypography.measure("W", font, 1, 100).fits());
    }
    @Test void preservesParagraphs() {
        assertEquals(2, DesignTypography.measure("Kikongo\nLongoka", font, 500, 200).lines().size());
    }
    @Test void reproducible() {
        assertEquals(DesignTypography.measure(title, font, 500, 200),
                     DesignTypography.measure(title, font, 500, 200));
    }
    @Test void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> DesignTypography.measure("x", font, Float.NaN, 200));
    }
}
