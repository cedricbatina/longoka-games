package com.longoka.games.orchestration;

import java.awt.Font;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.orchestration.DesignPlacement.*;
import static com.longoka.games.orchestration.DesignTextPlacement.TextItem;

class DesignTextPlacementTest {
    final Rect frame=new Rect(0,0,1920,1080);
    final Font font=new Font("Serif",Font.PLAIN,40);
    final String title="Les fondements du kikongo littéraire";
    Candidate c(int x,int y,int w,int h,int penalty){return new Candidate(new Rect(x,y,w,h),penalty);}
    @Test void refusesCheapButTruncatedTitle(){
        var t=new TextItem("title",title,font,10,List.of(c(20,20,50,40,0),c(20,20,800,200,5)));
        var r=DesignTextPlacement.select(frame,List.of(),List.of(t),8,100);
        assertEquals("OPTIMAL",r.status());assertEquals(5,r.penalty());
        assertTrue(r.measurements().get("title").fits());
    }
    @Test void protectsBookAndText(){
        var t=new TextItem("title",title,font,10,List.of(c(1000,20,800,200,0),c(20,20,800,200,5)));
        var r=DesignTextPlacement.select(frame,List.of(new Rect(1000,0,900,1080)),List.of(t),8,100);
        assertEquals("OPTIMAL",r.status());assertEquals(20,r.placements().get(0).box().x());
    }
    @Test void noSilentTextRemoval(){
        var t=new TextItem("title",title,font,10,List.of(c(20,20,50,40,0)));
        var r=DesignTextPlacement.select(frame,List.of(),List.of(t),8,100);
        assertEquals("TEXT_INFEASIBLE",r.status());assertEquals(List.of("title"),r.rejectedItems());
        assertTrue(r.placements().isEmpty());
    }
    @Test void portrait(){
        var t=new TextItem("title",title,font,10,List.of(c(20,20,1000,200,0)));
        var r=DesignTextPlacement.select(new Rect(0,0,1080,1920),List.of(new Rect(100,300,880,1200)),List.of(t),8,100);
        assertEquals("OPTIMAL",r.status());assertTrue(r.measurements().get("title").fits());
    }
}
