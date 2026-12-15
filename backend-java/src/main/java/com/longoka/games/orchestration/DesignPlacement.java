package com.longoka.games.orchestration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Bounded deterministic selection of supplied layout candidates. No rendering authority. */
public final class DesignPlacement {
    private DesignPlacement() {}
    public record Rect(int x,int y,int w,int h) {
        public Rect {
            if(x<0 || y<0 || w<1 || h<1 || (long)x+w>100000 || (long)y+h>100000)
                throw new IllegalArgumentException("invalid rectangle");
        }
        boolean inside(Rect r) { return x>=r.x && y>=r.y && x+w<=r.x+r.w && y+h<=r.y+r.h; }
        boolean conflicts(Rect r,int gap) {
            return x < r.x+r.w+gap && r.x < x+w+gap &&
                   y < r.y+r.h+gap && r.y < y+h+gap;
        }
    }
    public record Candidate(Rect box,int penalty) {
        public Candidate {
            if(box==null || penalty<0 || penalty>1000000) throw new IllegalArgumentException("invalid candidate");
        }
    }
    public record Item(String id,List<Candidate> candidates) {
        public Item {
            if(id==null || id.isBlank() || candidates==null || candidates.isEmpty() || candidates.size()>64)
                throw new IllegalArgumentException("invalid item");
            candidates=List.copyOf(candidates);
        }
    }
    public record Placed(String id,Rect box) {}
    public record Result(String status,List<Placed> placements,long penalty,int visited) {}
    /** Fixed protected regions are excluded; candidate penalty is a caller-defined preference, not an aesthetic score. */
    public static Result select(Rect frame,List<Rect> protectedRegions,List<Item> items,int gap,int budget) {
        if(frame==null || protectedRegions==null || protectedRegions.size()>128 || items==null ||
           items.isEmpty() || items.size()>16 || gap<0 || gap>1000 || budget<1 || budget>1000000)
            throw new IllegalArgumentException("invalid layout request");
        var ids=new HashSet<String>();
        for(Item item:items) if(!ids.add(item.id())) throw new IllegalArgumentException("duplicate id");
        var ordered=new ArrayList<>(items);
        ordered.sort(Comparator.comparingInt((Item i)->i.candidates().size()).thenComparing(Item::id));
        var search=new Search(frame,List.copyOf(protectedRegions),ordered,gap,budget);
        search.visit(0,0,new ArrayList<>());
        String status=search.exhausted ? (search.best==null?"LIMIT_NO_SOLUTION":"FEASIBLE_LIMIT") :
            (search.best==null?"INFEASIBLE":"OPTIMAL");
        return new Result(status,search.best==null?List.of():search.best,
                search.best==null?-1:search.cost,search.visited);
    }
    private static final class Search {
        final Rect frame; final List<Rect> blocked; final List<Item> items;
        final int gap,budget; int visited; boolean exhausted;
        List<Placed> best; long cost=Long.MAX_VALUE;
        Search(Rect frame,List<Rect> blocked,List<Item> items,int gap,int budget) {
            this.frame=frame;this.blocked=blocked;this.items=items;this.gap=gap;this.budget=budget;
        }
        void visit(int depth,long penalty,List<Placed> placed) {
            if(penalty>=cost) return;
            if(visited>=budget){exhausted=true;return;}
            visited++;
            if(depth==items.size()){cost=penalty;best=List.copyOf(placed);return;}
            Item item=items.get(depth);
            var choices=new ArrayList<>(item.candidates());
            choices.sort(Comparator.comparingInt(Candidate::penalty).thenComparingInt(c->c.box().x())
                .thenComparingInt(c->c.box().y()).thenComparingInt(c->c.box().w()).thenComparingInt(c->c.box().h()));
            for(Candidate c:choices){
                Rect b=c.box();
                if(!b.inside(frame) || blocked.stream().anyMatch(r->b.conflicts(r,gap)) ||
                    placed.stream().anyMatch(p->b.conflicts(p.box(),gap))) continue;
                placed.add(new Placed(item.id(),b));
                visit(depth+1,penalty+c.penalty(),placed);
                placed.remove(placed.size()-1);
                if(exhausted) return;
            }
        }
    }
}
