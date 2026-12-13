package com.longoka.games.institutional;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class InstitutionalExchangeTest {
    private byte[] request(String op,String input){
        return ("{\"schema_version\":\"institutional-computation-request.v1\",\"request_id\":\"test\",\"operation\":\""+op+"\",\"input\":"+input+"}").getBytes(StandardCharsets.UTF_8);
    }
    @Test void exactCashExchange() throws Exception {
        var bytes=InstitutionalExchange.evaluate(request("project_cash","{\"opening\":{\"currency\":\"EUR\",\"amount\":\"0.10\"},\"start\":\"2026-12-13\",\"end\":\"2026-12-13\",\"flows\":[{\"id\":\"f\",\"date\":\"2026-12-13\",\"money\":{\"currency\":\"EUR\",\"amount\":\"0.20\"}}]}"));
        var result=new ObjectMapper().readTree(bytes);
        assertEquals("0.30",result.path("result").path("closing").path("amount").asText());
        assertEquals("test",result.path("request_id").asText());
        assertFalse(result.path("execution_authorized").asBoolean());
    }
    @Test void reconciliationExchange() throws Exception {
        var r=new ObjectMapper().readTree(InstitutionalExchange.evaluate(request("reconcile","{\"invoices\":[],\"payments\":[]}")));
        assertTrue(r.path("result").isArray());
        assertEquals(0,r.path("result").size());
    }
    @Test void planExchange() throws Exception {
        var r=new ObjectMapper().readTree(InstitutionalExchange.evaluate(request("plan_obligations","{\"as_of\":\"2026-12-13\",\"completed\":[],\"obligations\":[{\"id\":\"x\",\"deadline\":\"2026-12-12\",\"priority\":0,\"dependencies\":[]}]}")));
        assertEquals("OVERDUE",r.path("result").get(0).path("band").asText());
    }
    @Test void refusesUnknownAndOversize(){
        assertThrows(IllegalArgumentException.class,()->InstitutionalExchange.evaluate(request("execute","{}")));
        assertThrows(IllegalArgumentException.class,()->InstitutionalExchange.evaluate(new byte[262145]));
    }
    @Test void refusesFloatAndExtraFields(){
        assertThrows(IllegalArgumentException.class,()->InstitutionalExchange.evaluate(request("project_cash","{\"opening\":{\"currency\":\"EUR\",\"amount\":0.1},\"start\":\"2026-12-13\",\"end\":\"2026-12-13\",\"flows\":[]}")));
        assertThrows(IllegalArgumentException.class,()->InstitutionalExchange.evaluate(request("reconcile","{\"invoices\":[],\"payments\":[],\"apply\":true}")));
    }
}
