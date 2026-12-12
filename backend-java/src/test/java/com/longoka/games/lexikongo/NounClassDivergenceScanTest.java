package com.longoka.games.lexikongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;

class NounClassDivergenceScanTest {
  @Test void onlyExplicitAsciiRootsAreAdmitted() {
    assertEquals("nzo", NounClassDivergenceScan.structuralRoot(" Nzo "));
    assertEquals("ana", NounClassDivergenceScan.structuralRoot("ana"));
    assertEquals("kisanu", NounClassDivergenceScan.structuralRoot("kisanu"));
    assertNull(NounClassDivergenceScan.structuralRoot(null));
    assertNull(NounClassDivergenceScan.structuralRoot(""));
    assertNull(NounClassDivergenceScan.structuralRoot("n'zo"));
    assertNull(NounClassDivergenceScan.structuralRoot("nzo nzo"));
    assertNull(NounClassDivergenceScan.structuralRoot("nzô"));
  }
  @Test void groupsOnlyEqualRecordedRootsAndRejectsDuplicateIds() {
    var export = new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode();
    export.put("source", "synthetic-test");
    var entries = export.putArray("entries");
    entries.addObject().put("word_id", 9).put("recorded_root", " Nzo ").put("radical", "nzo");
    entries.addObject().put("word_id", 2).put("recorded_root", "nzo").put("radical", "nzo");
    entries.addObject().put("word_id", 3).put("recorded_root", "ana").put("radical", "ana");
    var index = NounClassDivergenceScan.indexRecordedRoots(export);
    assertEquals(3, index.path("counts").path("indexed").asInt());
    assertEquals(2, index.path("counts").path("distinct_roots").asInt());
    assertEquals(1, index.path("counts").path("shared_roots").asInt());
    assertEquals("[2,9]", index.path("groups").get(1).path("word_ids").toString());
    var graph = index.path("graph");
    assertEquals(5, graph.path("nodes").size());
    assertEquals(3, graph.path("edges").size());
    assertEquals(2, graph.path("connected_components").asInt());
    assertEquals("word:2", graph.path("edges").get(1).path("source").asText());
    assertEquals("root:nzo", graph.path("edges").get(1).path("target").asText());
    entries.addObject().put("word_id", 2).put("recorded_root", "ana").put("radical", "ana");
    org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
        () -> NounClassDivergenceScan.indexRecordedRoots(export));
  }
}
