package com.longoka.games.orchestration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Deterministic dependency planner for existing Creative Systems adapters.
 * Read-only media measurement and constraint checks; no render dispatch.
 */
public final class ExecutionPlan {
  public record Step(String id, Set<String> dependsOn, String adapter, String payload) {
    public Step {
      if (id == null || id.isBlank()) throw new IllegalArgumentException("blank step id");
      if (adapter == null || adapter.isBlank()) throw new IllegalArgumentException("blank adapter");
      dependsOn = dependsOn == null ? Set.of() : Set.copyOf(dependsOn);
      payload = payload == null ? "" : payload;
      if (dependsOn.contains(id)) throw new IllegalArgumentException("self dependency");
    }
  }

  public record Receipt(String planSha256, List<String> orderedSteps) {}

  private final Map<String, Step> steps;

  public ExecutionPlan(Collection<Step> input) {
    if (input == null || input.isEmpty()) throw new IllegalArgumentException("empty execution plan");
    Map<String, Step> collected = new LinkedHashMap<>();
    for (Step step : input) {
      if (step == null) throw new IllegalArgumentException("null step");
      if (collected.putIfAbsent(step.id(), step) != null)
        throw new IllegalArgumentException("duplicate step: " + step.id());
    }
    for (Step step : collected.values()) {
      for (String dep : step.dependsOn()) {
        if (!collected.containsKey(dep))
          throw new IllegalArgumentException("missing dependency " + dep + " for " + step.id());
      }
    }
    steps = Collections.unmodifiableMap(collected);
  }

  /** Bind a native measurement to a plan step; does not execute or authorize rendering. */
  public static Step nativeMeasurement(String id, Set<String> dependencies, String json) throws IOException {
    if (json == null || json.length() > 65536) throw new IllegalArgumentException("invalid metrics length");
    var mapper = new ObjectMapper();
    mapper.enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    mapper.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    JsonNode root = mapper.readTree(json);
    if (root == null || !root.isObject() || root.size() != 2 ||
        !Set.of("native-media-metrics.v1","native-media-metrics.v2").contains(root.path("schema_version").asText()))
      throw new IllegalArgumentException("invalid native metrics envelope");
    boolean v2 = "native-media-metrics.v2".equals(root.path("schema_version").asText());
    boolean audio = root.has("audio");
    if(v2 && !audio) throw new IllegalArgumentException("v2 requires audio");
    if (audio == root.has("image")) throw new IllegalArgumentException("expected one media kind");
    JsonNode m = root.path(audio ? "audio" : "image");
    if (!m.isObject() || m.size() != (audio ? (v2 ? 13 : 7) : 6))
      throw new IllegalArgumentException("invalid metrics shape");
    if (audio) {
      integral(m,"sample_rate",8000,192000);
      integral(m,"sample_count",1,v2?65536:1000000);
      bounded(m,"peak",0,1);
      bounded(m,"rms",0,1);
      bounded(m,"mean_absolute",0,1);
      bounded(m,"crest_factor",0,1000000);
      bounded(m,"zero_crossing_rate",0,1);
      if(v2){
        int n=m.path("sample_count").intValue(),rate=m.path("sample_rate").intValue();
        bounded(m,"dominant_hz",0,rate/2.0);
        bounded(m,"centroid_hz",0,rate/2.0);
        bounded(m,"dominant_magnitude",0,n+1e-8);
        integral(m,"block_samples",rate/100,rate/100);
        int block=rate/100, count=(n+block-1)/block;
        for(String key:List.of("block_rms","onset_strength")){
          JsonNode a=m.path(key);
          if(!a.isArray() || a.size()!=count) throw new IllegalArgumentException("invalid "+key);
          for(JsonNode x:a)if(!x.isNumber()||!Double.isFinite(x.doubleValue())||x.doubleValue()<0||x.doubleValue()>1)
            throw new IllegalArgumentException("invalid envelope value");
        }
      }
    } else {
      integral(m,"width",3,4096);
      integral(m,"height",3,4096);
      bounded(m,"mean",0,1);
      bounded(m,"contrast_stddev",0,1);
      bounded(m,"sharpness",0,32);
      bounded(m,"edge_density",0,1);
    }
    // Sort keys recursively so whitespace and field order cannot change the plan.
    var ordered = new java.util.TreeMap<String,Object>();
    var fields = new java.util.TreeMap<String,JsonNode>();
    m.fields().forEachRemaining(e -> fields.put(e.getKey(),e.getValue()));
    ordered.put("schema_version",root.path("schema_version").asText());
    ordered.put(audio?"audio":"image",fields);
    return new Step(id, dependencies, audio?"native-audio":"native-image",
        mapper.writeValueAsString(ordered));
  }

  private static void bounded(JsonNode m,String key,double min,double max) {
    JsonNode n=m.path(key);
    if (!n.isNumber() || !Double.isFinite(n.doubleValue()) ||
        n.doubleValue()<min || n.doubleValue()>max)
      throw new IllegalArgumentException("invalid metric: "+key);
  }

  private static void integral(JsonNode m,String key,int min,int max) {
    if (!m.path(key).isIntegralNumber()) throw new IllegalArgumentException("noninteger: "+key);
    bounded(m,key,min,max);
  }

  /**
   * Decode one bounded window of an existing local audio file and measure it
   * with the existing native CLI. Offsets are measured in seconds from media start.
   * No renderer, no network input, no output media. Caller controls scheduling.
   */
  public static Step measureAudioWindow(String id, Set<String> dependencies,
      java.nio.file.Path ffmpeg, java.nio.file.Path nativeCli, java.nio.file.Path source,
      double offsetSeconds, int sampleCount) throws IOException, InterruptedException {
    for(var file:List.of(ffmpeg,nativeCli,source))
      if(!java.nio.file.Files.isRegularFile(file)) throw new IOException("missing configured local file");
    if(!Double.isFinite(offsetSeconds)||offsetSeconds<0||sampleCount<1||sampleCount>65536)
      throw new IllegalArgumentException("invalid audio window");
    final int rate=48000;
    // A small fixed-duration decode bounds memory even for very long inputs.
    String duration=String.format(java.util.Locale.ROOT,"%.9f",(double)sampleCount/rate);
    byte[] pcm=boundedProcess(List.of(ffmpeg.toAbsolutePath().toString(),"-nostdin","-hide_banner",
        "-loglevel","error","-threads","1","-protocol_whitelist","file,pipe",
        "-ss",Double.toString(offsetSeconds),"-i",source.toAbsolutePath().toString(),
        "-map","0:a:0","-vn","-sn","-dn","-t",duration,"-ac","1","-ar",Integer.toString(rate),
        "-c:a","pcm_f32le","-f","f32le","pipe:1"),new byte[0],sampleCount*4+4096,30);
    if(pcm.length==0||pcm.length%4!=0)throw new IOException("empty or incomplete PCM window");
    int n=Math.min(sampleCount,pcm.length/4);
    var buf=java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    StringBuilder in=new StringBuilder(n*16+32).append(rate).append(' ').append(n);
    for(int i=0;i<n;++i){
      float x=buf.getFloat();
      if(!Float.isFinite(x)||x<-1||x>1)throw new IOException("decoded sample outside normalized range");
      in.append(' ').append(Float.toString(x));
    }
    byte[] json=boundedProcess(List.of(nativeCli.toAbsolutePath().toString(),"audio-spectrum"),
        in.toString().getBytes(StandardCharsets.UTF_8),65536,15);
    Step measured=nativeMeasurement(id,dependencies,new String(json,StandardCharsets.UTF_8));
    // Bind window provenance without treating the decoded mono peak as original multichannel peak.
    var mapper=new ObjectMapper();
    var payload=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(measured.payload());
    payload.put("offset_seconds",offsetSeconds);
    payload.put("channel_mode","mono_downmix");
    return new Step(id,dependencies,measured.adapter(),mapper.writeValueAsString(payload));
  }

  private static byte[] boundedProcess(List<String> args, byte[] input, int limit, int seconds)
      throws IOException, InterruptedException {
    Process proc=new ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    var workers=java.util.concurrent.Executors.newFixedThreadPool(2);
    try {
      var writer=workers.submit(()->{try(var out=proc.getOutputStream()){out.write(input);}return null;});
      var reader=workers.submit(()->{try(var in=proc.getInputStream()){
        byte[] result=in.readNBytes(limit+1);
        if(result.length>limit){proc.destroyForcibly();throw new IOException("process output limit");}
        return result;
      }});
      if(!proc.waitFor(seconds,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("media process timeout");
      if(proc.exitValue()!=0)throw new IOException("media process failed: "+proc.exitValue());
      try{
        writer.get(1,java.util.concurrent.TimeUnit.SECONDS);
        return reader.get(1,java.util.concurrent.TimeUnit.SECONDS);
      }catch(java.util.concurrent.ExecutionException|java.util.concurrent.TimeoutException e){
        throw new IOException("media exchange failed",e);
      }
    }finally{
      if(proc.isAlive())proc.destroyForcibly();
      workers.shutdownNow();
    }
  }

  public Map<String, Step> steps() {
    return steps;
  }

  public List<String> orderedStepIds() {
    Map<String, Integer> indegree = new HashMap<>();
    Map<String, Set<String>> dependents = new HashMap<>();
    for (String id : steps.keySet()) {
      indegree.put(id, 0);
      dependents.put(id, new TreeSet<>());
    }
    for (Step step : steps.values()) {
      indegree.put(step.id(), step.dependsOn().size());
      for (String dep : step.dependsOn()) dependents.get(dep).add(step.id());
    }

    TreeSet<String> ready = new TreeSet<>();
    indegree.forEach((id, degree) -> { if (degree == 0) ready.add(id); });
    List<String> ordered = new ArrayList<>(steps.size());

    while (!ready.isEmpty()) {
      String id = ready.pollFirst();
      ordered.add(id);
      for (String next : dependents.get(id)) {
        int degree = indegree.merge(next, -1, Integer::sum);
        if (degree == 0) ready.add(next);
      }
    }

    if (ordered.size() != steps.size()) throw new IllegalStateException("dependency cycle");
    return Collections.unmodifiableList(ordered);
  }

  public Set<String> readyAfter(Collection<String> completedIds) {
    Set<String> completed = completedIds == null ? Set.of() : new HashSet<>(completedIds);
    for (String id : completed)
      if (!steps.containsKey(id)) throw new IllegalArgumentException("unknown completed step: " + id);

    TreeSet<String> ready = new TreeSet<>();
    for (Step step : steps.values()) {
      if (!completed.contains(step.id()) && completed.containsAll(step.dependsOn()))
        ready.add(step.id());
    }
    return Collections.unmodifiableSet(ready);
  }

  public Receipt receipt() {
    List<String> order = orderedStepIds();
    StringBuilder canonical = new StringBuilder("execution-plan.v2:");
    for (String id : order) {
      Step step = steps.get(id);
      appendField(canonical,id);
      canonical.append(step.dependsOn().size()).append(':');
      new TreeSet<>(step.dependsOn()).forEach(dep -> appendField(canonical,dep));
      appendField(canonical,step.adapter());
      appendField(canonical,step.payload());
    }
    return new Receipt(sha256(canonical.toString()), order);
  }

  public record PlanningDecision(String planSha256, String decision, String reason) {}

  /**
   * Ask the existing SWI module for a planning decision. Executable and module
   * are supplied by the trusted host configuration, not by a recipe.
   */
  public PlanningDecision checkConstraints(java.nio.file.Path swipl,
      java.nio.file.Path module, List<String> stages, String assetStatus,
      String assetRole, String adapter) throws IOException, InterruptedException {
    if (!java.nio.file.Files.isRegularFile(swipl) ||
        !java.nio.file.Files.isRegularFile(module))
      throw new IOException("missing configured Prolog runtime or module");
    if (stages == null || stages.size() > 7 ||
        assetStatus == null || assetRole == null || adapter == null)
      throw new IllegalArgumentException("invalid planning request");
    if (steps.values().stream().noneMatch(s -> adapter.equals(s.adapter())))
      throw new IllegalArgumentException("target adapter absent from plan");
    var mapper = new ObjectMapper();
    mapper.enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    mapper.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    String sha = receipt().planSha256();
    byte[] request = mapper.writeValueAsBytes(Map.of(
        "schema_version","creative-planning-request.v1",
        "plan_sha256",sha,"stages",stages,"asset_status",assetStatus,
        "asset_role",assetRole,"adapter",adapter));
    if(request.length > 4096) throw new IllegalArgumentException("planning request too large");
    byte[] response=boundedProcess(List.of(swipl.toAbsolutePath().toString(), "-q",
        "-s",module.toAbsolutePath().toString(),"-g","planning_decision_cli","-t","halt"),
        request,16384,10);
    return parsePlanningDecision(sha, mapper.readTree(response));
  }


  static PlanningDecision parsePlanningDecision(String sha, JsonNode result) throws IOException {
    if(result==null || !result.isObject() ||
       !"creative-planning-decision.v1".equals(result.path("schema_version").asText()) ||
       !sha.equals(result.path("plan_sha256").asText()) ||
       !result.path("execution_authorized").isBoolean() ||
       result.path("execution_authorized").booleanValue() ||
       !result.path("reason").isTextual())
      throw new IOException("invalid or unbound Prolog decision");
    String decision=result.path("decision").asText();
    if(!Set.of("PLAN_COMPATIBLE","BLOCKED").contains(decision))
      throw new IOException("unknown Prolog decision");
    return new PlanningDecision(sha,decision,result.path("reason").asText());
  }


  /**
   * Read-only process entry point. Runtime paths are supplied by the trusted
   * launcher; stdin supplies a plan, never a purported Prolog decision.
   */
  public static void main(String[] args) throws Exception {
    if(args.length!=2) throw new IllegalArgumentException("expected configured SWI and module paths");
    byte[] input=System.in.readNBytes(65537);
    if(input.length>65536) throw new IllegalArgumentException("planning input too large");
    var mapper=new ObjectMapper();
    mapper.enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    mapper.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    JsonNode root=mapper.readTree(input);
    if(root==null || !root.isObject() || root.size()!=7 ||
       !"creative-java-planning-input.v1".equals(root.path("schema_version").asText()) ||
       !root.path("steps").isArray() || root.path("steps").size()>256 ||
       !root.path("contract_sha256").asText().matches("[a-f0-9]{64}"))
      throw new IllegalArgumentException("invalid planning input");
    List<Step> steps=new ArrayList<>();
    for(JsonNode node:root.path("steps")){
      if(!node.isObject() || node.size()!=4 || !node.path("id").isTextual() ||
         !node.path("adapter").isTextual() || !node.path("payload").isTextual() ||
         !node.path("dependsOn").isArray()) throw new IllegalArgumentException("invalid step");
      steps.add(new Step(node.path("id").textValue(),Set.copyOf(textArray(node.path("dependsOn"))),
        node.path("adapter").textValue(),node.path("payload").textValue()));
    }
    String adapter=requiredText(root,"adapter"), contractSha=requiredText(root,"contract_sha256");
    // The target payload must bind the exact L6 contract digest.
    if(steps.stream().filter(s->adapter.equals(s.adapter())).count()!=1 ||
       steps.stream().noneMatch(s->adapter.equals(s.adapter()) && contractSha.equals(s.payload())))
      throw new IllegalArgumentException("target payload does not bind contract");
    var plan=new ExecutionPlan(steps);
    var stages=textArray(root.path("stages"));
    String status=requiredText(root,"asset_status"),role=requiredText(root,"asset_role");
    var decision=plan.checkConstraints(java.nio.file.Path.of(args[0]),java.nio.file.Path.of(args[1]),
      stages,status,role,adapter);
    var request=Map.of("schema_version","creative-planning-request.v1","plan_sha256",plan.receipt().planSha256(),
      "stages",stages,"asset_status",status,"asset_role",role,"adapter",adapter);
    System.out.println(mapper.writeValueAsString(Map.of("schema_version","creative-java-planning-result.v1",
      "contract_sha256",contractSha,"evaluated_request",request,"decision",decision,"execution_authorized",false)));
  }

  private static String requiredText(JsonNode root,String key){
    if(!root.path(key).isTextual() || root.path(key).textValue().isBlank())
      throw new IllegalArgumentException("missing "+key);
    return root.path(key).textValue();
  }

  private static List<String> textArray(JsonNode node){
    if(!node.isArray()) throw new IllegalArgumentException("expected array");
    List<String> values=new ArrayList<>();
    for(JsonNode item:node){
      if(!item.isTextual()) throw new IllegalArgumentException("expected string");
      values.add(item.textValue());
    }
    return List.copyOf(values);
  }

  private static void appendField(StringBuilder out,String value){
    out.append(value.length()).append(':').append(value);
  }

  private static String sha256(String value) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
      StringBuilder out = new StringBuilder(digest.length * 2);
      for (byte b : digest) out.append(String.format("%02x", b));
      return out.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }
}
