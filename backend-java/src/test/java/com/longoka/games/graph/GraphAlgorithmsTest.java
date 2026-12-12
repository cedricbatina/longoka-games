package com.longoka.games.graph;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GraphAlgorithmsTest {
  private static java.util.Map<String, Set<String>> sample() {
    return GraphAlgorithms.adjacency(
        List.of("a","b","c","d","e"),
        List.of(
            new GraphAlgorithms.Edge("a","b"),
            new GraphAlgorithms.Edge("b","c"),
            new GraphAlgorithms.Edge("c","a"),
            new GraphAlgorithms.Edge("d","e")));
  }

  @Test void buildsDeterministicUndirectedAdjacency() {
    var g = sample();
    assertEquals(Set.of("b","c"), g.get("a"));
    assertEquals(Set.of("d"), g.get("e"));
  }

  @Test void findsComponentsAndShortestPaths() {
    var g = sample();
    assertEquals(2, GraphAlgorithms.connectedComponents(g).size());
    assertEquals(List.of("a","c"), GraphAlgorithms.shortestPath(g,"a","c"));
    assertEquals(List.of(), GraphAlgorithms.shortestPath(g,"a","e"));
    assertEquals(List.of("d"), GraphAlgorithms.shortestPath(g,"d","d"));
  }

  @Test void colorsWithoutConflicts() {
    var g = sample();
    var colors = GraphAlgorithms.greedyColoring(g);
    assertTrue(GraphAlgorithms.validColoring(g, colors));
    assertEquals(3, colors.values().stream().mapToInt(Integer::intValue).max().orElseThrow()+1);
  }

  @Test void rejectsInvalidEndpoints() {
    assertThrows(IllegalArgumentException.class,
        () -> new GraphAlgorithms.Edge("", "b"));
  }
}
