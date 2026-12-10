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
    Path output = Path.of(args.length > 0 ? args[0] : "target/noun-class-divergence.v1.json");
    ObjectNode report = scan();
    Files.createDirectories(output.getParent() == null ? Path.of(".") : output.getParent());
    new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
    System.out.println("noun-class-divergence " + report.get("counts") + " -> " + output.toAbsolutePath());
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
    int approved = 0;
    int agreement = 0;
    int compatible = 0;
    int contradiction = 0;
    int unmapped = 0;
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
        switch (relation) {
          case "agreement" -> agreement++;
          case "compatible" -> compatible++;
          case "contradiction" -> {
            contradiction++;
            NounClassMorphology.Analysis analysis = NounClassMorphology.analyzePair(singular, plural);
            ObjectNode row = contradictions.addObject();
            row.put("singular", singular);
            row.put("plural", plural == null ? "" : plural);
            row.put("lexicon_class", approvedClass == null ? "" : approvedClass);
            row.put("morphology_status", analysis.status());
            row.put("morphology_class", analysis.nounClass() == null ? "" : analysis.nounClass());
            row.put("relation", "contradiction");
            row.put("consumable_as_canon", false);
          }
          case "unmapped" -> unmapped++;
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
    counts.put("unclassified", unclassified);
    return report;
  }
}
