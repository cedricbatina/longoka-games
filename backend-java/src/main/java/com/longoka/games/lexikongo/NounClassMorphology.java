package com.longoka.games.lexikongo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hypothèses de classe reprises du moteur Node existant.
 * Une forme graphique ne devient jamais une attestation.
 */
public final class NounClassMorphology {

  private NounClassMorphology() {}

  public static List<String> candidatesForForm(String form) {
    String value = normalize(form);
    if (value.isEmpty()) return List.of();
    if (value.matches("^[nm][bfpvlmy].*") || value.matches("^[nm][dtgksz].*")) return List.of("n-zi");
    if (value.startsWith("di")) return List.of("di-ma");
    if (value.startsWith("ki")) return List.of("ki-bi");
    if (value.startsWith("bu")) return List.of("bu-ma");
    if (value.startsWith("ku")) return List.of("ku-ma");
    if (value.startsWith("fi")) return List.of("fi-bi");
    if (value.startsWith("mu")) return List.of("mu-ba", "mu-mi");
    if (value.startsWith("lu")) return List.of("lu-tu", "lu-zi", "lu-ma");
    if (value.startsWith("ba")) return List.of("mu-ba");
    if (value.startsWith("mi")) return List.of("mu-mi");
    if (value.startsWith("tu")) return List.of("lu-tu");
    if (value.startsWith("zi")) return List.of("n-zi", "lu-zi");
    if (value.startsWith("bi")) return List.of("ki-bi", "fi-bi");
    if (value.startsWith("ma")) return List.of("di-ma", "bu-ma", "lu-ma", "ku-ma");
    return List.of();
  }

  public static Analysis analyzePair(String singular, String plural) {
    return analyzePairWith(singular, plural, true, false);
  }

  private static Analysis analyzePairWith(String singular, String plural, boolean themeRule, boolean legacyNasal) {
    String singularPrefix = themeRule && singularPrefixIsTheme(singular, plural)
        ? ""
        : prefixFor(singular, false, legacyNasal);
    String pluralPrefix = prefixFor(plural, true, legacyNasal);
    List<String> candidates = new ArrayList<>();
    for (ClassPair pair : ClassPair.values()) {
      boolean singularMatches = singularPrefix.isEmpty()
          || pair.singular.equals(singularPrefix)
          || ("mu'".equals(singularPrefix) && (pair == ClassPair.MU_BA || pair == ClassPair.MU_MI));
      boolean pluralMatches = pluralPrefix.isEmpty()
          || pair.plural.equals(pluralPrefix)
          || (pair == ClassPair.N_ZI && "n".equals(pluralPrefix));
      if (singularMatches && pluralMatches) candidates.add(pair.id);
    }
    String status = candidates.size() == 1 ? "likely" : candidates.isEmpty() ? "unknown" : "ambiguous";
    return new Analysis(status, candidates.size() == 1 ? candidates.get(0) : null, List.copyOf(candidates));
  }

  /**
   * Décision déjà consignée. Elle ne rouvre pas une hypothèse morphologique.
   * Elle ne réécrit pas la fiche.
   */
  public static FounderDecision founderDecision(String singular, String plural) {
    String sg = normalize(singular);
    String pl = normalize(plural);
    if ("diambu".equals(sg) && (pl.isEmpty() || "maambu".equals(pl))) {
      return new FounderDecision("diambu", "di-ma", "founder-2026-12-11");
    }
    if (("kisanu".equals(sg) || "sanu".equals(sg)) && "bisanu".equals(pl)) {
      return new FounderDecision("kisanu", "ki-bi", "founder-2026-12-11");
    }
    if ("bundu".equals(sg) && "mabundu".equals(pl)) {
      return new FounderDecision("bundu", "di-ma", "journal-2026-08-15");
    }
    if ("lubamba".equals(sg) && "zimbamba".equals(pl)) {
      return new FounderDecision("lubamba", "lu-zi", "journal-2026-08-15");
    }
    int space = sg.indexOf(' ');
    String head = space < 0 ? sg : sg.substring(0, space);
    if ("kumi".equals(head)) {
      return new FounderDecision("kumi", "di-ma", "founder-2026-12-11");
    }
    return null;
  }

  /**
   * Compare une classe déjà approuvée à l'analyse.
   * settled et prepared viennent d'une décision consignée.
   * agreement et compatible ne promeuvent rien.
   */
  public static String relation(String approvedClass, String singular, String plural) {
    String approved = normalizeClass(approvedClass);
    FounderDecision founder = founderDecision(singular, plural);
    if (founder != null) {
      return approved.equals(founder.nounClass()) ? "settled" : "prepared";
    }
    if (approved.isEmpty()) return "unclassified";
    if (isOutsideNominalPair(singular)) return "unmapped";
    Analysis analysis = analyzePair(singular, plural);
    if (pluralMissing(plural)) {
      if (analysis.candidates().size() == ClassPair.values().length) return "unmapped";
      if ("likely".equals(analysis.status()) && approved.equals(analysis.nounClass())) return "agreement";
      if ("ambiguous".equals(analysis.status()) && analysis.candidates().contains(approved)) return "compatible";
      return "unmapped";
    }
    return relateProbable(approved, analysis);
  }

  /** Relation du 10 décembre avant la règle ma + thème. Sert à nommer les deux accords déplacés. */
  public static String relationBeforeThemeRule(String approvedClass, String singular, String plural) {
    String approved = normalizeClass(approvedClass);
    if (approved.isEmpty()) return "unclassified";
    Analysis analysis = analyzePairWith(singular, plural, false, true);
    return relateProbable(approved, analysis);
  }

  /** Relation du commit 185718c, avant les décisions closes et la sous-classe. */
  public static String relationAtThemeRule(String approvedClass, String singular, String plural) {
    String approved = normalizeClass(approvedClass);
    if (approved.isEmpty()) return "unclassified";
    Analysis analysis = analyzePair(singular, plural);
    return relateProbable(approved, analysis);
  }

  public static String review(String approvedClass, String singular, String plural) {
    String kind = relation(approvedClass, singular, plural);
    Analysis analysis = analyzePair(singular, plural);
    return switch (kind) {
      case "settled" -> "founder";
      case "prepared" -> "lexical-error";
      case "unmapped" -> isOutsideNominalPair(singular) ? "source-data" : "data-gap";
      case "compatible" -> "probable";
      case "contradiction" -> "ambiguous".equals(analysis.status()) ? "real-ambiguity" : "lexical-candidate";
      default -> kind;
    };
  }

  public static boolean usableInGrammarGame(String approvedClass, String singular, String plural) {
    String kind = relation(approvedClass, singular, plural);
    return "agreement".equals(kind) || "compatible".equals(kind) || "settled".equals(kind);
  }

  private static String relateProbable(String approved, Analysis analysis) {
    if ("unknown".equals(analysis.status())) return "unmapped";
    if ("likely".equals(analysis.status())) {
      return approved.equals(analysis.nounClass()) ? "agreement" : "contradiction";
    }
    return analysis.candidates().contains(approved) ? "compatible" : "contradiction";
  }

  private static boolean pluralMissing(String plural) {
    return normalize(plural).isEmpty();
  }

  private static boolean isOutsideNominalPair(String singular) {
    String sg = normalize(singular);
    if (sg.isEmpty()) return true;
    if (sg.indexOf(' ') >= 0) return true;
    return "ngeye".equals(sg) || "mono".equals(sg) || "nge".equals(sg);
  }

  /**
   * L3 : le préfixe singulier est omis sur certains substantifs de certaines classes,
   * dont di-ma et ki-bi. Le pluriel montre alors le préfixe de classe plus le thème.
   * {@code lu-zi} garde le singulier {@code lu} de lu-tu et le pluriel {@code zi} de n-zi.
   * {@code lu-ma} garde {@code lu} et le pluriel {@code ma} de di-ma ou bu-ma.
   * Une attaque {@code di} déjà présente n'est pas une omission.
   */
  private static boolean singularPrefixIsTheme(String singular, String plural) {
    String sg = normalize(singular);
    String pl = normalize(plural);
    if (sg.isEmpty()) return false;
    String pluralPrefix = prefixFor(pl, true, false);
    if (("ma".equals(pluralPrefix) || "bi".equals(pluralPrefix))
        && pl.equals(pluralPrefix + sg)
        && !sg.startsWith("di")
        && !sg.startsWith("ki")
        && !sg.startsWith("fi")) return true;
    int space = sg.indexOf(' ');
    String head = space < 0 ? sg : sg.substring(0, space);
    return "kumi".equals(head);
  }

  private static String prefixFor(String form, boolean plural, boolean legacyNasal) {
    String value = normalize(form);
    if (value.isEmpty()) return "";
    if (value.matches("^[nm]['’][a-z].*")) return "mu'";
    if (!plural && value.matches(legacyNasal ? "^[nm][bpfmvltyzdgks].*" : "^[nm]([bfpvlmy]|[dtgksz]).*")) return "n";
    String[] prefixes = plural
        ? new String[] {"zi", "ba", "mi", "ma", "bi", "tu", "n"}
        : legacyNasal
            ? new String[] {"mu", "di", "ki", "bu", "lu", "ku", "fi", "n"}
            : new String[] {"mu", "di", "ki", "bu", "lu", "ku", "fi"};
    for (String prefix : prefixes) {
      if (value.startsWith(prefix) && value.length() > prefix.length()) return prefix;
    }
    return "";
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
  }

  private static String normalizeClass(String value) {
    return normalize(value).replace('–', '-').replace('—', '-').replace('−', '-');
  }

  public record Analysis(String status, String nounClass, List<String> candidates) {}

  public record FounderDecision(String id, String nounClass, String basis) {}

  private enum ClassPair {
    N_ZI("n-zi", "n", "zi"),
    MU_BA("mu-ba", "mu", "ba"),
    MU_MI("mu-mi", "mu", "mi"),
    DI_MA("di-ma", "di", "ma"),
    KI_BI("ki-bi", "ki", "bi"),
    BU_MA("bu-ma", "bu", "ma"),
    LU_TU("lu-tu", "lu", "tu"),
    LU_ZI("lu-zi", "lu", "zi"),
    LU_MA("lu-ma", "lu", "ma"),
    KU_MA("ku-ma", "ku", "ma"),
    FI_BI("fi-bi", "fi", "bi");

    final String id;
    final String singular;
    final String plural;

    ClassPair(String id, String singular, String plural) {
      this.id = id;
      this.singular = singular;
      this.plural = plural;
    }
  }
}
