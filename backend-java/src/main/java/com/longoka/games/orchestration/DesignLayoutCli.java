package com.longoka.games.orchestration;

import java.awt.Font;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.core.JsonParser;
import static com.longoka.games.orchestration.DesignPlacement.*;

/** JSON adapter for the existing Java backend, not a renderer or a publication gate. */
public final class DesignLayoutCli {
    private DesignLayoutCli() {}
    public record Text(String id,String text,String fontId,float size,int padding,List<Candidate> candidates) {}
    public record Request(String schemaVersion,Rect frame,List<Rect> protectedRegions,List<Text> texts,int gap,int budget) {}
    public record Response(String schemaVersion,DesignTextPlacement.Result result) {}

    /** Font files are host-owned arguments, never paths provided by the JSON request. */
    public static Response execute(Request request,Font approvedFont,String fontId) {
        if(request==null || !"design-layout.v1".equals(request.schemaVersion()) ||
           approvedFont==null || fontId==null || fontId.isBlank() || request.texts()==null ||
           request.texts().isEmpty() || request.texts().size()>16)
            throw new IllegalArgumentException("invalid layout envelope");
        var texts=new ArrayList<DesignTextPlacement.TextItem>();
        long work=0;
        for(Text t:request.texts()){
            if(t==null || !fontId.equals(t.fontId()) || !Float.isFinite(t.size()) ||
               t.size()<1 || t.size()>512 || t.text()==null || t.candidates()==null)
                throw new IllegalArgumentException("invalid font or text");
            work+=(long)t.text().length()*t.candidates().size();
            if(work>262144) throw new IllegalArgumentException("measurement work limit");
            texts.add(new DesignTextPlacement.TextItem(t.id(),t.text(),approvedFont.deriveFont(t.size()),t.padding(),t.candidates()));
        }
        return new Response("design-layout-result.v1",DesignTextPlacement.select(
            request.frame(),request.protectedRegions(),texts,request.gap(),request.budget()));
    }

    public static void main(String[] args) throws Exception {
        if(args.length!=2 || args[0].isBlank()) throw new IllegalArgumentException("usage: DesignLayoutCli font-id approved-font-file");
        Path path=Path.of(args[1]);
        if(!path.isAbsolute() || !Files.isRegularFile(path) || Files.size(path)>33554432)
            throw new IOException("invalid configured font file");
        Font font=Font.createFont(Font.TRUETYPE_FONT,path.toFile());
        byte[] input=System.in.readNBytes(262145);
        if(input.length>262144) throw new IOException("layout input limit");
        var mapper=new ObjectMapper();
        mapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        mapper.enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
        mapper.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        mapper.writeValue(System.out,execute(mapper.readValue(input,Request.class),font,args[0]));
    }
}
