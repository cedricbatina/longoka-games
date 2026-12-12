package com.longoka.games.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Deterministic algorithms over an undirected string graph.
 * No persistence, no canon writes, no graph storage engine.
 */
public final class GraphAlgorithms {
  private GraphAlgorithms() {}

  public record Edge(String source, String target) {
    public Edge {
      if (source == null || source.isBlank() || target == null || target.isBlank())
        throw new IllegalArgumentException("blank graph endpoint");
    }
  }

  public static Map<String, Set<String>> adjacency(
      Collection<String> nodes, Collection<Edge> edges) {
    Map<String, Set<String>> graph = new LinkedHashMap<>();
    for (String node : new TreeSet<>(nodes)) {
      if (node == null || node.isBlank()) throw new IllegalArgumentException("blank node");
      graph.put(node, new TreeSet<>());
    }
    for (Edge edge : edges) {
      graph.computeIfAbsent(edge.source(), key -> new TreeSet<>());
      graph.computeIfAbsent(edge.target(), key -> new TreeSet<>());
      graph.get(edge.source()).add(edge.target());
      graph.get(edge.target()).add(edge.source());
    }
    Map<String, Set<String>> frozen = new LinkedHashMap<>();
    graph.forEach((key, value) -> frozen.put(key, Collections.unmodifiableSet(value)));
    return Collections.unmodifiableMap(frozen);
  }

  public static List<Set<String>> connectedComponents(Map<String, Set<String>> graph) {
    List<Set<String>> components = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String start : new TreeSet<>(graph.keySet())) {
      if (!seen.add(start)) continue;
      Set<String> component = new LinkedHashSet<>();
      Deque<String> queue = new ArrayDeque<>();
      queue.add(start);
      while (!queue.isEmpty()) {
        String node = queue.removeFirst();
        component.add(node);
        for (String next : graph.getOrDefault(node, Set.of()))
          if (seen.add(next)) queue.addLast(next);
      }
      components.add(Collections.unmodifiableSet(component));
    }
    return Collections.unmodifiableList(components);
  }

  public static List<String> shortestPath(
      Map<String, Set<String>> graph, String start, String goal) {
    if (!graph.containsKey(start) || !graph.containsKey(goal)) return List.of();
    Deque<String> queue = new ArrayDeque<>();
    Map<String, String> parent = new HashMap<>();
    Set<String> seen = new HashSet<>();
    queue.add(start);
    seen.add(start);
    while (!queue.isEmpty()) {
      String node = queue.removeFirst();
      if (node.equals(goal)) break;
      for (String next : new TreeSet<>(graph.getOrDefault(node, Set.of()))) {
        if (seen.add(next)) {
          parent.put(next, node);
          queue.addLast(next);
        }
      }
    }
    if (!seen.contains(goal)) return List.of();
    List<String> path = new ArrayList<>();
    for (String at = goal; at != null; at = parent.get(at)) path.add(at);
    Collections.reverse(path);
    return Collections.unmodifiableList(path);
  }

  public static Map<String, Integer> greedyColoring(Map<String, Set<String>> graph) {
    Map<String, Integer> color = new LinkedHashMap<>();
    List<String> order = new ArrayList<>(graph.keySet());
    order.sort((a, b) -> {
      int degree = Integer.compare(
          graph.getOrDefault(b, Set.of()).size(),
          graph.getOrDefault(a, Set.of()).size());
      return degree != 0 ? degree : a.compareTo(b);
    });
    for (String node : order) {
      Set<Integer> forbidden = new HashSet<>();
      for (String neighbor : graph.getOrDefault(node, Set.of())) {
        Integer c = color.get(neighbor);
        if (c != null) forbidden.add(c);
      }
      int candidate = 0;
      while (forbidden.contains(candidate)) candidate++;
      color.put(node, candidate);
    }
    return Collections.unmodifiableMap(color);
  }

  public static boolean validColoring(
      Map<String, Set<String>> graph, Map<String, Integer> colors) {
    if (!colors.keySet().containsAll(graph.keySet())) return false;
    for (var entry : graph.entrySet()) {
      Integer c = colors.get(entry.getKey());
      if (c == null || c < 0) return false;
      for (String neighbor : entry.getValue())
        if (c.equals(colors.get(neighbor))) return false;
    }
    return true;
  }
}
