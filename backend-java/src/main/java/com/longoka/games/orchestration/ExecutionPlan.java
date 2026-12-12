package com.longoka.games.orchestration;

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
 * It plans and fingerprints work; it does not execute external tools itself.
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
