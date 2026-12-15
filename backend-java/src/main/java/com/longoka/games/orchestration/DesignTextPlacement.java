package com.longoka.games.orchestration;

import java.awt.Font;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.longoka.games.orchestration.DesignPlacement.*;

/** Couples measured text with bounded placement. Text is never silently removed or shrunk. */
public final class DesignTextPlacement {
    private DesignTextPlacement() {}
    public record TextItem(String id,String text,Font font,int padding,List<Candidate> candidates) {
        public TextItem {
            if(id==null || id.isBlank() || text==null || text.isBlank() || text.length()>8192 ||
               font==null || padding<0 || padding>1000 || candidates==null ||
               candidates.isEmpty() || candidates.size()>64)
                throw new IllegalArgumentException("invalid text item");
            candidates=List.copyOf(candidates);
        }
    }
    public record Result(String status,List<Placed> placements,long penalty,int visited,
                         Map<String,DesignTypography.Measurement> measurements,List<String> rejectedItems) {}
    public static Result select(Rect frame,List<Rect> protectedRegions,List<TextItem> texts,int gap,int budget) {
        if(texts==null || texts.isEmpty() || texts.size()>16)
            throw new IllegalArgumentException("invalid text items");
        var items=new ArrayList<Item>();
        var byId=new HashMap<String,TextItem>();
        var rejected=new ArrayList<String>();
        for(TextItem t:texts) {
            if(byId.putIfAbsent(t.id(),t)!=null) throw new IllegalArgumentException("duplicate id");
            var admissible=new ArrayList<Candidate>();
            for(Candidate c:t.candidates()) {
                int w=c.box().w()-2*t.padding(), h=c.box().h()-2*t.padding();
                if(w<1 || h<1) continue;
                if(DesignTypography.measure(t.text(),t.font(),w,h).fits()) admissible.add(c);
            }
            if(admissible.isEmpty()) rejected.add(t.id());
            else items.add(new Item(t.id(),admissible));
        }
        if(!rejected.isEmpty()) return new Result("TEXT_INFEASIBLE",List.of(),-1,0,Map.of(),List.copyOf(rejected));
        var selected=DesignPlacement.select(frame,protectedRegions,items,gap,budget);
        var measures=new HashMap<String,DesignTypography.Measurement>();
        for(Placed p:selected.placements()){
            TextItem t=byId.get(p.id());
            measures.put(p.id(),DesignTypography.measure(t.text(),t.font(),
                p.box().w()-2*t.padding(),p.box().h()-2*t.padding()));
        }
        return new Result(selected.status(),selected.placements(),selected.penalty(),selected.visited(),
            Map.copyOf(measures),List.of());
    }
}
