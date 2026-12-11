package com.longoka.games.lexikongo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.longoka.games.app.DbConfig;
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
    boolean exportRoots = args.length > 0 && "--nzeyitu-export".equals(args[0]);
    if (exportRoots && args.length != 2) throw new IllegalArgumentException("--nzeyitu-export <local-json-path>");
    Path output = Path.of(exportRoots ? args[1] : args.length > 0 ? args[0] : "target/noun-class-divergence.v1.json");
    ObjectNode report = exportRoots ? exportRecordedRoots() : scan();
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
