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


  @Test void decodesActualWavThroughNativeFftWhenConfigured() throws Exception {
    String ffmpeg=System.getenv("CREATIVE_FFMPEG"),nativeCli=System.getenv("CREATIVE_NATIVE_METRICS");
    org.junit.jupiter.api.Assumptions.assumeTrue(ffmpeg!=null && nativeCli!=null);
    var file=java.nio.file.Files.createTempFile("native-audio-unit-",".wav");
    try {
      int n=48000;
      var wav=java.nio.ByteBuffer.allocate(44+n*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
      wav.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(36+n*2)
        .put("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(16)
        .putShort((short)1).putShort((short)1).putInt(48000).putInt(96000)
        .putShort((short)2).putShort((short)16)
        .put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(n*2);
      for(int i=0;i<n;++i)wav.putShort((short)Math.round(16000*Math.sin(2*Math.PI*440*i/48000)));
      java.nio.file.Files.write(file,wav.array());
      var step=ExecutionPlan.measureAudioWindow("audio",Set.of(),java.nio.file.Path.of(ffmpeg),
          java.nio.file.Path.of(nativeCli),file,0,48000);
      var json=new com.fasterxml.jackson.databind.ObjectMapper().readTree(step.payload());
      assertEquals("native-media-metrics.v2",json.path("schema_version").asText());
      assertEquals(440,json.path("audio").path("dominant_hz").doubleValue(),0.01);
      assertEquals(100,json.path("audio").path("block_rms").size());
      assertEquals(48000,json.path("audio").path("sample_count").intValue());
      assertEquals("mono_downmix",json.path("channel_mode").asText());
    } finally {java.nio.file.Files.deleteIfExists(file);}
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


  @Test void framedFingerprintRejectsLegacyDelimiterCollision(){
    var a=new ExecutionPlan(List.of(new ExecutionPlan.Step("a",Set.of(),"x","one\nadapter=y\npayload=two")));
    var b=new ExecutionPlan(List.of(new ExecutionPlan.Step("a",Set.of(),"x\npayload=one\nadapter=y","two")));
    assertNotEquals(a.receipt().planSha256(),b.receipt().planSha256());
  }

  @Test void callsRealPlanningProcessWhenConfigured() throws Exception {
    String swipl=System.getenv("CREATIVE_SWIPL"),module=System.getenv("CREATIVE_PROLOG_MODULE");
    org.junit.jupiter.api.Assumptions.assumeTrue(swipl!=null && module!=null);
    var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
    String digest="c".repeat(64);
    var input=mapper.createObjectNode();
    input.put("schema_version","creative-java-planning-input.v1");
    input.put("contract_sha256",digest);
    input.put("adapter","filmcraft");
    input.put("asset_status","canonical");
    input.put("asset_role","brand_identity");
    input.putArray("stages").add("native_analysis").add("orchestration").add("constraints").add("craft").add("quality_machine");
    var target=input.putArray("steps").addObject();
    target.put("id","craft");target.put("adapter","filmcraft");target.put("payload",digest);
    target.putArray("dependsOn");
    var javaExe=java.nio.file.Path.of(System.getProperty("java.home"),"bin",
        System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();
    var process=new ProcessBuilder(javaExe,"-cp",System.getProperty("java.class.path"),
        ExecutionPlan.class.getName(),swipl,module).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    try{
      try(var out=process.getOutputStream()){out.write(mapper.writeValueAsBytes(input));}
      assertTrue(process.waitFor(20,java.util.concurrent.TimeUnit.SECONDS));
      assertEquals(0,process.exitValue());
      var result=mapper.readTree(process.getInputStream().readNBytes(16385));
      assertEquals("creative-java-planning-result.v1",result.path("schema_version").asText());
      assertEquals(digest,result.path("contract_sha256").asText());
      assertEquals("PLAN_COMPATIBLE",result.path("decision").path("decision").asText());
      assertEquals(result.path("evaluated_request").path("plan_sha256").asText(),
          result.path("decision").path("planSha256").asText());
      assertFalse(result.path("execution_authorized").asBoolean(true));
    }finally{if(process.isAlive())process.destroyForcibly();}
  }

}
