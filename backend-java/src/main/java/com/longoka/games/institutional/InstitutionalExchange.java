package com.longoka.games.institutional;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.JsonParser;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.Money;

/** Bounded, read-only JSON exchange for existing institutional consumers. */
public final class InstitutionalExchange {
    private static final int MAX_BYTES = 262144, MAX_ROWS = 1000;
    private static final ObjectMapper JSON = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private InstitutionalExchange() {}
    private static void shape(JsonNode n, String... names) {
        if (n == null || !n.isObject() || n.size() != names.length)
            throw new IllegalArgumentException("Invalid object shape");
        for (String name : names) if (!n.hasNonNull(name))
            throw new IllegalArgumentException("Missing field: " + name);
    }
    private static String text(JsonNode n,String key) {
        var v=n.path(key);
        if (!v.isTextual() || v.textValue().isBlank() || v.textValue().length()>256)
            throw new IllegalArgumentException("Invalid text: "+key);
        return v.textValue();
    }
    private static List<JsonNode> rows(JsonNode n,String key) {
        var a=n.path(key);
        if (!a.isArray() || a.size()>MAX_ROWS) throw new IllegalArgumentException("Invalid rows: "+key);
        var r=new ArrayList<JsonNode>(); a.forEach(r::add); return r;
    }
    private static Money money(JsonNode n) {
        shape(n,"currency","amount");
        String amount=text(n,"amount");
        if (!amount.matches("[+-]?[0-9]{1,30}([.][0-9]{1,12})?"))
            throw new IllegalArgumentException("Invalid decimal amount");
        return Money.of(text(n,"currency"),amount);
    }
    private static Map<String,Object> moneyOut(Money m) {
        return Map.of("currency",m.currency().getCurrencyCode(),"amount",m.amount().toPlainString());
    }
    private static LocalDate date(JsonNode n,String key) {return LocalDate.parse(text(n,key));}
    private static Set<String> ids(JsonNode n,String key) {
        var s=new TreeSet<String>();
        for(var v:rows(n,key)) {
            if(!v.isTextual() || v.textValue().isBlank() || v.textValue().length()>256 || !s.add(v.textValue()))
                throw new IllegalArgumentException("Invalid or duplicate identifier");
        }
        return s;
    }
    private static PaymentReconciliation.Entry entry(JsonNode n) {
        shape(n,"id","reference","money");
        return new PaymentReconciliation.Entry(text(n,"id"),text(n,"reference"),money(n.path("money")));
    }
    public static byte[] evaluate(byte[] request) throws IOException {
        if(request.length>MAX_BYTES) throw new IllegalArgumentException("Input exceeds limit");
        var root=JSON.readTree(request);
        shape(root,"schema_version","request_id","operation","input");
        if(!"institutional-computation-request.v1".equals(text(root,"schema_version")))
            throw new IllegalArgumentException("Unsupported schema");
        String id=text(root,"request_id"), operation=text(root,"operation");
        var in=root.path("input");
        Object result=switch(operation) {
            case "reconcile" -> {
                shape(in,"invoices","payments");
                yield PaymentReconciliation.reconcile(rows(in,"invoices").stream().map(InstitutionalExchange::entry).toList(),
                    rows(in,"payments").stream().map(InstitutionalExchange::entry).toList());
            }
            case "project_cash" -> {
                shape(in,"opening","start","end","flows");
                var flows=new ArrayList<CashProjection.Flow>();
                for(var f:rows(in,"flows")) {
                    shape(f,"id","date","money");
                    flows.add(new CashProjection.Flow(text(f,"id"),date(f,"date"),money(f.path("money"))));
                }
                var p=CashProjection.project(money(in.path("opening")),date(in,"start"),date(in,"end"),flows);
                var resultMap=new LinkedHashMap<String,Object>();
                resultMap.put("closing",moneyOut(p.closing()));
                resultMap.put("minimum",moneyOut(p.minimum()));
                resultMap.put("first_negative",p.firstNegative()==null?null:p.firstNegative().toString());
                resultMap.put("days",p.days().stream().map(d->Map.of("date",d.date().toString(),"net",moneyOut(d.net()),"balance",moneyOut(d.balance()))).toList());
                yield resultMap;
            }
            case "plan_obligations" -> {
                shape(in,"as_of","obligations","completed");
                var obligations=new ArrayList<ObligationPlanning.Obligation>();
                for(var o:rows(in,"obligations")) {
                    shape(o,"id","deadline","priority","dependencies");
                    if(!o.path("priority").isInt()) throw new IllegalArgumentException("Invalid priority");
                    obligations.add(new ObligationPlanning.Obligation(text(o,"id"),date(o,"deadline"),o.path("priority").intValue(),ids(o,"dependencies")));
                }
                yield ObligationPlanning.ready(obligations,ids(in,"completed"),date(in,"as_of"));
            }
            default -> throw new IllegalArgumentException("Unsupported operation");
        };
        byte[] response=JSON.writeValueAsBytes(Map.of("schema_version","institutional-computation-result.v1",
            "request_id",id,"operation",operation,"execution_authorized",false,"result",result));
        if(response.length>MAX_BYTES) throw new IllegalArgumentException("Output exceeds limit");
        return response;
    }
    public static void main(String[] args) throws IOException {
        if(args.length!=0) throw new IllegalArgumentException("No arguments accepted");
        byte[] response=evaluate(System.in.readNBytes(MAX_BYTES+1));
        System.out.write(response); System.out.write('\n');
    }
}
