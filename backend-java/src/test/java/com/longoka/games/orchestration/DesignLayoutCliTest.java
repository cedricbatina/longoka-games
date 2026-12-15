package com.longoka.games.orchestration;

import java.awt.Font;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.longoka.games.orchestration.DesignPlacement.*;
import static com.longoka.games.orchestration.DesignLayoutCli.*;

class DesignLayoutCliTest {
    final Font font=new Font("Serif",Font.PLAIN,30);
    Request request(String id,String version) {
        return new Request(version,new Rect(0,0,1920,1080),List.of(new Rect(1000,0,900,1080)),
            List.of(new Text("title","Les fondements du kikongo littéraire",id,40,10,
                List.of(new Candidate(new Rect(1000,20,800,200),0),new Candidate(new Rect(20,20,800,200),1)))),8,100);
    }
    @Test void consumesBothPrimitives(){
        var r=execute(request("approved","design-layout.v1"),font,"approved");
        assertEquals("design-layout-result.v1",r.schemaVersion());
        assertEquals("OPTIMAL",r.result().status());
        assertEquals(20,r.result().placements().get(0).box().x());
        assertTrue(r.result().measurements().get("title").fits());
    }
    @Test void rejectsUnapprovedFont(){
        assertThrows(IllegalArgumentException.class,()->execute(request("other","design-layout.v1"),font,"approved"));
    }
    @Test void rejectsUnknownSchema(){
        assertThrows(IllegalArgumentException.class,()->execute(request("approved","unknown"),font,"approved"));
    }
}
