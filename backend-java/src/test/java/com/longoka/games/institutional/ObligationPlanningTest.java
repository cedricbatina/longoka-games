package com.longoka.games.institutional;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.institutional.ObligationPlanning.*;
class ObligationPlanningTest {
    private final LocalDate d=LocalDate.of(2026,12,13);
    @Test void dependenciesAndPriority(){
        var input=List.of(new Obligation("a",d.plusDays(2),1,Set.of()),new Obligation("b",d,0,Set.of("a")),new Obligation("c",d.minusDays(1),1,Set.of()));
        assertEquals(List.of("c","a"),ready(input,Set.of(),d).stream().map(Candidate::id).toList());
        assertEquals(List.of("b","c"),ready(input,Set.of("a"),d).stream().map(Candidate::id).toList());
    }
    @Test void cyclesRejected(){
        var input=List.of(new Obligation("a",d,1,Set.of("b")),new Obligation("b",d,1,Set.of("a")));
        assertThrows(IllegalStateException.class,()->ready(input,Set.of(),d));
    }
    @Test void inconsistentCompletionRejected(){
        var input=List.of(new Obligation("a",d,1,Set.of()),new Obligation("b",d,1,Set.of("a")));
        assertThrows(IllegalArgumentException.class,()->ready(input,Set.of("b"),d));
    }
    @Test void missingDependencyRejected(){
        assertThrows(IllegalArgumentException.class,()->ready(List.of(new Obligation("a",d,1,Set.of("missing"))),Set.of(),d));
    }
}
