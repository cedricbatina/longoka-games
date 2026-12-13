package com.longoka.games.institutional;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.*;

class InstitutionalPrimitivesTest {
    @Test void exactMoney() {
        var a = Money.of("EUR", "0.10");
        var b = Money.of("EUR", "0.20");
        assertEquals(Money.of("EUR", "0.30"), a.add(b));
        assertEquals(a, a.add(b).subtract(b));
        assertEquals(-1, a.compare(b));
    }
    @Test void currencyAndPrecision() {
        assertThrows(IllegalArgumentException.class, () -> Money.of("EUR","1").add(Money.of("USD","1")));
        assertThrows(ArithmeticException.class, () -> Money.of("EUR","0.001"));
        assertEquals(Money.of("JPY","1"), Money.of("JPY","1.0"));
    }
    @Test void explicitRoundingAndRatio() {
        var a = Money.of("EUR","0.05");
        assertEquals(Money.of("EUR","0.02"), a.multiply(new BigDecimal("0.5"), RoundingMode.HALF_EVEN));
        assertEquals(new BigDecimal("0.250"), a.ratio(Money.of("EUR","0.20"),3,RoundingMode.HALF_UP));
        assertThrows(ArithmeticException.class, () -> a.ratio(Money.of("EUR","0"),3,RoundingMode.HALF_UP));
    }
    @Test void deadlineBands() {
        var d = LocalDate.of(2026,12,13);
        assertEquals(DeadlineBand.OVERDUE, deadlineBand(d,d.minusDays(1)));
        assertEquals(DeadlineBand.TODAY, deadlineBand(d,d));
        assertEquals(DeadlineBand.DUE_1, deadlineBand(d,d.plusDays(1)));
        assertEquals(DeadlineBand.DUE_7, deadlineBand(d,d.plusDays(7)));
        assertEquals(DeadlineBand.DUE_14, deadlineBand(d,d.plusDays(14)));
        assertEquals(DeadlineBand.LATER, deadlineBand(d,d.plusDays(15)));
        assertEquals(3, overdueDays(d,d.minusDays(3)));
        assertEquals(0, overdueDays(d,d.plusDays(3)));
    }
    @Test void monthlyAnchor() {
        var anchor=LocalDate.of(2024,1,31);
        assertEquals(LocalDate.of(2024,2,29),monthlyOccurrence(anchor,1));
        assertEquals(LocalDate.of(2024,3,31),monthlyOccurrence(anchor,2));
        assertThrows(IllegalArgumentException.class,()->monthlyOccurrence(anchor,-1));
    }
}
