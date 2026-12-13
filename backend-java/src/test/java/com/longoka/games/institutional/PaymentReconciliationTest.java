package com.longoka.games.institutional;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.institutional.PaymentReconciliation.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.Money;

class PaymentReconciliationTest {
    private Entry e(String id,String ref,String value) {return new Entry(id,ref,Money.of("EUR",value));}
    @Test void exactMatch() {
        var result=reconcile(List.of(e("i","A","10.00")),List.of(e("p","A","10")));
        assertEquals(new Result("i",Status.EXACT,List.of("p")),result.get(0));
    }
    @Test void wrongReferenceOrCurrencyOrAmount() {
        var result=reconcile(List.of(e("i","A","10")),List.of(e("p1","B","10"),e("p2","A","11"),new Entry("p3","A",Money.of("USD","10"))));
        assertEquals(Status.UNMATCHED,result.get(0).status());
    }
    @Test void noDoubleAllocation() {
        var result=reconcile(List.of(e("i1","A","10"),e("i2","A","10")),List.of(e("p","A","10")));
        assertTrue(result.stream().allMatch(r->r.status()==Status.AMBIGUOUS));
    }
    @Test void multiplePaymentsAmbiguous() {
        assertEquals(Status.AMBIGUOUS,reconcile(List.of(e("i","A","10")),List.of(e("p1","A","10"),e("p2","A","10"))).get(0).status());
    }
    @Test void duplicateIdsRejected() {
        assertThrows(IllegalArgumentException.class,()->reconcile(List.of(e("i","A","10"),e("i","B","20")),List.of()));
    }
}
