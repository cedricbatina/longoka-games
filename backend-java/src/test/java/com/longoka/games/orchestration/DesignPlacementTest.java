package com.longoka.games.orchestration;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.orchestration.DesignPlacement.*;

class DesignPlacementTest {
    final Rect frame=new Rect(0,0,100,100);
    Candidate c(int x,int y,int penalty){return new Candidate(new Rect(x,y,20,20),penalty);}
    @Test void avoidsProtectedBook(){
        var r=select(frame,List.of(new Rect(0,0,50,100)),List.of(new Item("title",List.of(c(0,0,0),c(60,0,5)))),2,100);
        assertEquals("OPTIMAL",r.status());assertEquals(60,r.placements().get(0).box().x());
    }
    @Test void choosesGlobalMinimum(){
        var a=new Item("a",List.of(c(0,0,0),c(40,0,2)));
        var b=new Item("b",List.of(c(0,0,0),c(40,0,10)));
        var r=select(frame,List.of(),List.of(a,b),0,100);
        assertEquals(2,r.penalty());assertEquals("OPTIMAL",r.status());
    }
    @Test void rejectsCollision(){assertEquals("INFEASIBLE",select(frame,List.of(),List.of(new Item("a",List.of(c(0,0,0))),new Item("b",List.of(c(0,0,0)))),0,100).status());}
    @Test void rejectsOverflow(){assertEquals("INFEASIBLE",select(frame,List.of(),List.of(new Item("a",List.of(c(90,0,0)))),0,100).status());}
    @Test void distinguishesBudget(){assertEquals("LIMIT_NO_SOLUTION",select(frame,List.of(),List.of(new Item("a",List.of(c(0,0,0)))),0,1).status());}
    @Test void deterministic(){var items=List.of(new Item("a",List.of(c(40,0,0),c(0,0,0))));assertEquals(select(frame,List.of(),items,0,100),select(frame,List.of(),items,0,100));}
}
