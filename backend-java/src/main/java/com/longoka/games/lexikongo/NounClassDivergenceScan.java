package com.longoka.games.lexikongo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.longoka.games.app.DbConfig;
import com.longoka.games.graph.GraphAlgorithms;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;

/**
 * Lecture seule du lexique approuvé. Le fichier produit est consommable
 * comme liste de contradictions. Il n'est pas une écriture du canon.
 */
public final class NounClassDivergenceScan {

  private NounClassDivergenceScan() {}

  public static void main(String[] args) throws Exception {
    if (args.length > 0 && "--root-index-from-export".equals(args[0])) {
      if (args.length != 3) throw new IllegalArgumentException("--root-index-from-export <input-json> <output-json>");
      Path input = Path.of(args[1]), output = Path.of(args[2]);
      if (input.toRealPath().equals(output.toAbsolutePath().normalize()) ||
          (Files.exists(output) && Files.isSameFile(input, output)))
        throw new IllegalArgumentException("input and output must differ");
      ObjectMapper mapper = new ObjectMapper();
      var raw = mapper.readTree(input.toFile());
      if (!(raw instanceof ObjectNode snapshot) ||
          !"1.0".equals(snapshot.path("schema_version").asText()) ||
          !"longoka-games:Lexikongo.words.root".equals(snapshot.path("source").asText()) ||
          !snapshot.path("canon").isBoolean() || snapshot.path("canon").asBoolean() ||
          !snapshot.path("entries").isArray() ||
          snapshot.path("counts").path("exported").asInt(-1) != snapshot.path("entries").size())
        throw new IllegalArgumentException("invalid recorded-root snapshot");
      ObjectNode index = indexRecordedRoots(snapshot);
      Files.createDirectories(output.toAbsolutePath().getParent());
      mapper.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), index);
      return;
    }
    boolean rootIndex = args.length > 0 && "--root-index".equals(args[0]);
    if (rootIndex && args.length != 2) throw new IllegalArgumentException("--root-index <local-json-path>");
    boolean exportRoots = args.length > 0 && "--nzeyitu-export".equals(args[0]);
    if (exportRoots && args.length != 2) throw new IllegalArgumentException("--nzeyitu-export <local-json-path>");
    Path output = Path.of(exportRoots || rootIndex ? args[1] : args.length > 0 ? args[0] : "target/noun-class-divergence.v1.json");
    ObjectNode report = rootIndex ? indexRecordedRoots(exportRecordedRoots()) : exportRoots ? exportRecordedRoots() : scan();
    Files.createDirectories(output.getParent() == null ? Path.of(".") : output.getParent());
    new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
    System.out.println((exportRoots ? "nzeyitu-input " : "noun-class-divergence ") + report.get("counts") + " -> " + output.toAbsolutePath());
  }

  // Machine exchange, not a linguistic approval or a lexicon mutation.
  static ObjectNode exportRecordedRoots() throws Exception {
    ObjectNode report = new ObjectMapper().createObjectNode();
    report.put("schema_version", "1.0");
    report.put("source", "longoka-games:Lexikongo.words.root");
    report.put("field", "root");
    report.put("language", "kg");
    report.put("created_at", Instant.now().toString());
    report.put("canon", false);
    report.put("ai_calls", 0);
    report.put("root_status", "recorded_not_independently_validated");
    ArrayNode entries = report.putArray("entries");
    ArrayNode surfaces = report.putArray("surfaces");
    int approved = 0, missing = 0, unsupported = 0;
    String sql = "SELECT word_id, root, singular, plural FROM words WHERE is_approved = 1 ORDER BY word_id";
    try (Connection connection = DbConfig.openLexikongoConnection()) {
      connection.setReadOnly(true);
      try (PreparedStatement statement = connection.prepareStatement(sql);
          ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          approved++;
          ObjectNode surface = surfaces.addObject();
          surface.put("word_id", rows.getInt("word_id"));
          surface.put("singular", rows.getString("singular"));
          surface.put("plural", rows.getString("plural"));
          String root = rows.getString("root");
          String candidate = structuralRoot(root);
          if (root == null || root.isBlank()) { missing++; continue; }
          if (candidate == null) { unsupported++; continue; }
          ObjectNode entry = entries.addObject();
          entry.put("word_id", rows.getInt("word_id"));
          entry.put("radical", candidate);
          entry.put("recorded_root", root);
        }
      }
    }
    ObjectNode counts = report.putObject("counts");
    counts.put("approved", approved);
    counts.put("exported", entries.size());
    counts.put("missing_root", missing);
    counts.put("unsupported_root", unsupported);
    return report;
  }

  // Separate derived index: identical recorded roots, not etymological families.
  static ObjectNode indexRecordedRoots(ObjectNode export) {
    ObjectNode index = new ObjectMapper().createObjectNode();
    index.put("schema_version", "1.0");
    index.put("source", export.path("source").asText());
    index.put("canon_write", false);
    index.put("ai_calls", 0);
    index.put("relation", "same_normalized_recorded_root");
    java.util.Map<String, java.util.SortedSet<Integer>> groups = new java.util.TreeMap<>();
    java.util.Set<Integer> seen = new java.util.HashSet<>();
    for (var entry : export.path("entries")) {
      String root = structuralRoot(entry.path("recorded_root").asText(null));
      int id = entry.path("word_id").asInt(-1);
      if (root == null || !root.equals(entry.path("radical").asText()) || id <= 0 || !seen.add(id))
        throw new IllegalArgumentException("invalid or duplicate recorded root entry");
      groups.computeIfAbsent(root, key -> new java.util.TreeSet<>()).add(id);
    }
    ArrayNode rows = index.putArray("groups");
    int shared = 0;
    var graph = index.putObject("graph");
    graph.put("type", "bipartite_recorded_root_membership");
    var nodes = graph.putArray("nodes");
    var edges = graph.putArray("edges");
    for (var group : groups.entrySet()) {
      ObjectNode row = rows.addObject();
      row.put("radical", group.getKey());
      ArrayNode ids = row.putArray("word_ids");
      String rootNode = "root:" + group.getKey();
      nodes.addObject().put("id", rootNode).put("type", "recorded_root");
      for (int id : group.getValue()) {
        ids.add(id);
        String wordNode = "word:" + id;
        nodes.addObject().put("id", wordNode).put("type", "word");
        edges.addObject().put("source", wordNode).put("target", rootNode);
      }
      if (ids.size() > 1) shared++;
    }
    ObjectNode counts = index.putObject("counts");
    counts.put("indexed", seen.size());
    counts.put("distinct_roots", groups.size());
    counts.put("shared_roots", shared);
    java.util.List<String> graphNodes = new java.util.ArrayList<>();
    for (var node : nodes) graphNodes.add(node.path("id").asText());
    java.util.List<GraphAlgorithms.Edge> graphEdges = new java.util.ArrayList<>();
    for (var edge : edges) graphEdges.add(new GraphAlgorithms.Edge(edge.path("source").asText(), edge.path("target").asText()));
    var adjacency = GraphAlgorithms.adjacency(graphNodes, graphEdges);
    graph.put("connected_components", GraphAlgorithms.connectedComponents(adjacency).size());
    graph.put("node_count", nodes.size());
    graph.put("edge_count", edges.size());
    return index;
  }

  static String structuralRoot(String root) {
    if (root == null) return null;
    String value = root.trim().toLowerCase(java.util.Locale.ROOT);
    // No prefix stripping, no transliteration, no fallback to singular/plural.
    return value.matches("[a-z]+") ? value : null;
  }

  static ObjectNode scan() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    ObjectNode report = mapper.createObjectNode();
    report.put("schema_version", "1.0");
    report.put("external_id", "lexikongo:noun-class-divergence");
    report.put("source", "longoka-games");
    report.put("created_at", Instant.now().toString());
    report.put("canon_write", false);
    report.put("idempotent", true);
    ArrayNode contradictions = report.putArray("contradictions");
    ArrayNode unmappedRows = report.putArray("unmapped");
    ArrayNode prepared = report.putArray("prepared_corrections");
    ArrayNode shifts = report.putArray("agreement_shifts");
    int approved = 0;
    int agreement = 0;
    int compatible = 0;
    int contradiction = 0;
    int unmapped = 0;
    int settled = 0;
    int preparedCount = 0;
    int unclassified = 0;

    String sql = """
        SELECT DISTINCT w.singular, w.plural, c.class_name
        FROM words w
        LEFT JOIN nominal_classes c ON c.class_id = w.class_id
        WHERE w.is_approved = 1
          AND w.singular IS NOT NULL
          AND w.singular <> ''
        ORDER BY w.singular, w.plural
        """;
    try (Connection connection = DbConfig.openLexikongoConnection();
        PreparedStatement statement = connection.prepareStatement(sql);
        ResultSet rows = statement.executeQuery()) {
      while (rows.next()) {
        approved++;
        String singular = rows.getString("singular");
        String plural = rows.getString("plural");
        String approvedClass = rows.getString("class_name");
        String relation = NounClassMorphology.relation(approvedClass, singular, plural);
        String beforeTheme = NounClassMorphology.relationBeforeThemeRule(approvedClass, singular, plural);
        String atTheme = NounClassMorphology.relationAtThemeRule(approvedClass, singular, plural);
        if ("agreement".equals(beforeTheme) && !"agreement".equals(atTheme)) {
          ObjectNode shift = shifts.addObject();
          shift.put("singular", singular);
          shift.put("plural", plural == null ? "" : plural);
          shift.put("lexicon_class", approvedClass == null ? "" : approvedClass);
          shift.put("before", beforeTheme);
          shift.put("after_theme_rule", atTheme);
        }
        switch (relation) {
          case "agreement" -> agreement++;
          case "compatible" -> compatible++;
          case "settled" -> settled++;
          case "prepared" -> {
            preparedCount++;
            NounClassMorphology.FounderDecision decision = NounClassMorphology.founderDecision(singular, plural);
            ObjectNode correction = prepared.addObject();
            correction.put("singular", singular);
            correction.put("plural", plural == null ? "" : plural);
            correction.put("from", approvedClass == null ? "" : approvedClass);
            correction.put("to", decision == null ? "" : decision.nounClass());
            correction.put("basis", decision == null ? "" : decision.basis());
            correction.put("applied", false);
            correction.put("consumable_as_canon", false);
          }
          case "contradiction" -> {
            contradiction++;
            addReviewed(contradictions, singular, plural, approvedClass, relation);
          }
          case "unmapped" -> {
            unmapped++;
            addReviewed(unmappedRows, singular, plural, approvedClass, relation);
          }
          default -> unclassified++;
        }
      }
    }

    ObjectNode counts = report.putObject("counts");
    counts.put("approved", approved);
    counts.put("agreement", agreement);
    counts.put("compatible", compatible);
    counts.put("contradiction", contradiction);
    counts.put("unmapped", unmapped);
    counts.put("settled", settled);
    counts.put("prepared", preparedCount);
    counts.put("unclassified", unclassified);
    return report;
  }

  private static void addReviewed(ArrayNode target, String singular, String plural, String approvedClass, String relation) {
    NounClassMorphology.Analysis analysis = NounClassMorphology.analyzePair(singular, plural);
    ObjectNode row = target.addObject();
    row.put("singular", singular);
    row.put("plural", plural == null ? "" : plural);
    row.put("lexicon_class", approvedClass == null ? "" : approvedClass);
    row.put("morphology_status", analysis.status());
    row.put("morphology_class", analysis.nounClass() == null ? "" : analysis.nounClass());
    row.put("relation", relation);
    row.put("review", NounClassMorphology.review(approvedClass, singular, plural));
    row.put("consumable_as_canon", false);
    row.put("usable_in_grammar_game", NounClassMorphology.usableInGrammarGame(approvedClass, singular, plural));
  }
}
