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
 * Plans and fingerprints work; the read-only Prolog bridge never dispatches rendering.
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
        !"native-media-metrics.v1".equals(root.path("schema_version").asText()))
      throw new IllegalArgumentException("invalid native metrics envelope");
    boolean audio = root.has("audio");
    if (audio == root.has("image")) throw new IllegalArgumentException("expected one media kind");
    JsonNode m = root.path(audio ? "audio" : "image");
    if (!m.isObject() || m.size() != (audio ? 7 : 6))
      throw new IllegalArgumentException("invalid metrics shape");
    if (audio) {
      integral(m,"sample_rate",8000,192000);
      integral(m,"sample_count",1,1000000);
      bounded(m,"peak",0,1);
      bounded(m,"rms",0,1);
      bounded(m,"mean_absolute",0,1);
      bounded(m,"crest_factor",0,1000000);
      bounded(m,"zero_crossing_rate",0,1);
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
    ordered.put("schema_version","native-media-metrics.v1");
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
    StringBuilder canonical = new StringBuilder();
    for (String id : order) {
      Step step = steps.get(id);
      canonical.append(id).append('\n');
      new TreeSet<>(step.dependsOn()).forEach(dep -> canonical.append("dep=").append(dep).append('\n'));
      canonical.append("adapter=").append(step.adapter()).append('\n');
      canonical.append("payload=").append(step.payload()).append('\n');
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
    Process proc = new ProcessBuilder(swipl.toAbsolutePath().toString(), "-q",
        "-s",module.toAbsolutePath().toString(),"-g","planning_decision_cli","-t","halt")
        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
    var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
    try {
      var writer = pool.submit(() -> {
        try(var stdin = proc.getOutputStream()) { stdin.write(request); stdin.write(10); }
        return null;
      });
      var reader = pool.submit(() -> proc.getInputStream().readNBytes(16385));
      if(!proc.waitFor(10,java.util.concurrent.TimeUnit.SECONDS))
        throw new IOException("Prolog decision timeout");
      if(proc.exitValue()!=0) throw new IOException("Prolog failed: "+proc.exitValue());
      try {
        writer.get(1,java.util.concurrent.TimeUnit.SECONDS);
        byte[] response=reader.get(1,java.util.concurrent.TimeUnit.SECONDS);
        if(response.length>16384) throw new IOException("Prolog response too large");
        return parsePlanningDecision(sha, mapper.readTree(response));
      } catch(java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
        throw new IOException("Prolog exchange failed",e);
      }
    } finally {
      if(proc.isAlive()) proc.destroyForcibly();
      pool.shutdownNow();
    }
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
