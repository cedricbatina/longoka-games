package com.longoka.games.institutional;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.Money;
import static com.longoka.games.institutional.CashProjection.*;
class CashProjectionTest {
    private final LocalDate d=LocalDate.of(2026,12,13);
    private Money m(String n){return Money.of("EUR",n);}
    @Test void exactChronologicalProjection(){
        var s=project(m("10"),d,d.plusDays(3),List.of(new Flow("b",d.plusDays(2),m("20")),new Flow("a",d.plusDays(1),m("-15.01"))));
        assertEquals(m("14.99"),s.closing());
        assertEquals(m("-5.01"),s.minimum());
        assertEquals(d.plusDays(1),s.firstNegative());
    }
    @Test void sameDayNetNotInventedIntradayOrder(){
        var s=project(m("0"),d,d,List.of(new Flow("a",d,m("-10")),new Flow("b",d,m("10"))));
        assertNull(s.firstNegative());assertEquals(1,s.days().size());
    }
    @Test void openingDeficit(){assertEquals(d,project(m("-1"),d,d,List.of()).firstNegative());}
    @Test void rejectsDuplicateOutsideAndCurrency(){
        var a=new Flow("a",d,m("1"));
        assertThrows(IllegalArgumentException.class,()->project(m("0"),d,d,List.of(a,a)));
        assertThrows(IllegalArgumentException.class,()->project(m("0"),d,d,List.of(new Flow("b",d.plusDays(1),m("1")))));
        assertThrows(IllegalArgumentException.class,()->project(m("0"),d,d,List.of(new Flow("c",d,Money.of("USD","1")))));
    }
}
