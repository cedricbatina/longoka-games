package com.longoka.games.orchestration;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ExecutionPlanTest {
  private static ExecutionPlan sample() {
    return new ExecutionPlan(List.of(
        new ExecutionPlan.Step("audio", Set.of(), "native-audio", "{\"source\":\"narration.wav\"}"),
        new ExecutionPlan.Step("image", Set.of(), "native-image", "{\"source\":\"frame.png\"}"),
        new ExecutionPlan.Step("compose", Set.of("audio", "image"), "composition", "{\"preset\":\"Organic\"}"),
        new ExecutionPlan.Step("craft", Set.of("compose"), "filmcraft", "{\"scene\":\"P02\"}"),
        new ExecutionPlan.Step("quality", Set.of("craft"), "quality", "{}")));
  }

  @Test void ordersDependenciesDeterministically() {
    assertEquals(List.of("audio", "image", "compose", "craft", "quality"),
        sample().orderedStepIds());
  }

  @Test void reportsReadyWorkWithoutExecutingTools() {
    var plan = sample();
    assertEquals(Set.of("audio", "image"), plan.readyAfter(Set.of()));
    assertEquals(Set.of("compose"), plan.readyAfter(Set.of("audio", "image")));
    assertEquals(Set.of("quality"), plan.readyAfter(Set.of("audio", "image", "compose", "craft")));
  }

  @Test void receiptIsDeterministicAndSensitiveToPayload() {
    var a = sample().receipt();
    var b = sample().receipt();
    assertEquals(a.planSha256(), b.planSha256());
    assertEquals(64, a.planSha256().length());

    var changed = new ExecutionPlan(List.of(
        new ExecutionPlan.Step("audio", Set.of(), "native-audio", "{\"source\":\"other.wav\"}")));
    assertNotEquals(a.planSha256(), changed.receipt().planSha256());
  }

  @Test void rejectsMissingDependencyDuplicateAndCycle() {
    assertThrows(IllegalArgumentException.class, () -> new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of("missing"), "x", ""))));
    assertThrows(IllegalArgumentException.class, () -> new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of(), "x", ""),
        new ExecutionPlan.Step("a", Set.of(), "y", ""))));
    var cyclic = new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of("b"), "x", ""),
        new ExecutionPlan.Step("b", Set.of("a"), "x", "")));
    assertThrows(IllegalStateException.class, cyclic::orderedStepIds);
  }

  @Test void consumesNativeAudioJson() throws Exception {
    String json="{\"schema_version\":\"native-media-metrics.v1\",\"audio\":{\"sample_rate\":48000,\"sample_count\":4,\"peak\":1,\"rms\":1,\"mean_absolute\":1,\"crest_factor\":1,\"zero_crossing_rate\":1}}";
    var step=ExecutionPlan.nativeMeasurement("audio",Set.of(),json);
    assertEquals("native-audio",step.adapter());
    assertEquals(List.of("audio"),new ExecutionPlan(List.of(step)).orderedStepIds());
    assertEquals(step.payload(),ExecutionPlan.nativeMeasurement("audio",Set.of()," "+json+" ").payload());
    assertThrows(IllegalArgumentException.class,()->ExecutionPlan.nativeMeasurement("audio",Set.of(),json.replace("\"peak\":1","\"peak\":2")));
    assertThrows(IllegalArgumentException.class,()->ExecutionPlan.nativeMeasurement("audio",Set.of(),json.replace("\"peak\":1","\"unknown\":1")));
  }

  @Test void consumesNativeImageJson() throws Exception {
    String json="{\"schema_version\":\"native-media-metrics.v1\",\"image\":{\"width\":3,\"height\":3,\"mean\":0.3333333333333333,\"contrast_stddev\":0.47,\"sharpness\":16,\"edge_density\":1}}";
    var step=ExecutionPlan.nativeMeasurement("image",Set.of(),json);
    assertEquals("native-image",step.adapter());
    assertThrows(IllegalArgumentException.class,()->ExecutionPlan.nativeMeasurement("image",Set.of(),json.replace("\"width\":3","\"width\":0")));
  }


  @Test void rejectsUnboundOrAuthorizingPrologResponse() throws Exception {
    var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
    String sha=sample().receipt().planSha256();
    var response=mapper.createObjectNode();
    response.put("schema_version","creative-planning-decision.v1");
    response.put("plan_sha256",sha);
    response.put("decision","PLAN_COMPATIBLE");
    response.put("reason","constraints_satisfied");
    response.put("execution_authorized",false);
    assertEquals("PLAN_COMPATIBLE",ExecutionPlan.parsePlanningDecision(sha,response).decision());
    response.put("execution_authorized",true);
    assertThrows(java.io.IOException.class,()->ExecutionPlan.parsePlanningDecision(sha,response));
    response.put("execution_authorized",false);
    response.put("plan_sha256","other");
    assertThrows(java.io.IOException.class,()->ExecutionPlan.parsePlanningDecision(sha,response));
  }

  @Test void callsRealPrologWhenConfigured() throws Exception {
    String executable=System.getenv("CREATIVE_SWIPL");
    String module=System.getenv("CREATIVE_PROLOG_MODULE");
    org.junit.jupiter.api.Assumptions.assumeTrue(executable!=null && module!=null);
    var plan=sample();
    var stages=List.of("native_analysis","orchestration","constraints","craft","quality_machine");
    var result=plan.checkConstraints(java.nio.file.Path.of(executable),java.nio.file.Path.of(module),
        stages,"canonical","brand_identity","filmcraft");
    assertEquals("PLAN_COMPATIBLE",result.decision());
    assertEquals(plan.receipt().planSha256(),result.planSha256());
    assertEquals("BLOCKED",plan.checkConstraints(java.nio.file.Path.of(executable),java.nio.file.Path.of(module),
        stages,"original_created","brand_identity","filmcraft").decision());
  }

}
