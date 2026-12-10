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
    String singularPrefix = singularPrefixIsTheme(singular, plural) ? "" : prefixFor(singular, false);
    String pluralPrefix = prefixFor(plural, true);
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
   * Compare une classe déjà approuvée à l'hypothèse morphologique.
   * agreement et compatible ne promeuvent rien : la classe approuvée reste la source.
   */
  public static String relation(String approvedClass, String singular, String plural) {
    String approved = normalizeClass(approvedClass);
    Analysis analysis = analyzePair(singular, plural);
    if (approved.isEmpty()) return "unclassified";
    if ("unknown".equals(analysis.status())) return "unmapped";
    if ("likely".equals(analysis.status())) {
      return approved.equals(analysis.nounClass()) ? "agreement" : "contradiction";
    }
    return analysis.candidates().contains(approved) ? "compatible" : "contradiction";
  }

  /**
   * Le préfixe singulier est omis sur certains substantifs.
   * {@code bundu}/{@code mabundu} et {@code kumi}/{@code makumi} : le pluriel est
   * {@code ma} plus le thème, et {@code kumi} reste {@code dikumi}.
   * L'attaque visible n'est pas alors le préfixe de classe.
   */
  private static boolean singularPrefixIsTheme(String singular, String plural) {
    String sg = normalize(singular);
    String pl = normalize(plural);
    if (sg.isEmpty()) return false;
    String pluralPrefix = prefixFor(pl, true);
    if ("ma".equals(pluralPrefix) && pl.equals(pluralPrefix + sg)) return true;
    int space = sg.indexOf(' ');
    String head = space < 0 ? sg : sg.substring(0, space);
    return "kumi".equals(head);
  }

  private static String prefixFor(String form, boolean plural) {
    String value = normalize(form);
    if (value.isEmpty()) return "";
    if (value.matches("^[nm]['’][a-z].*")) return "mu'";
    if (!plural && value.matches("^[nm][bpfmvltyzdgks].*")) return "n";
    String[] prefixes = plural
        ? new String[] {"zi", "ba", "mi", "ma", "bi", "tu", "n"}
        : new String[] {"mu", "di", "ki", "bu", "lu", "ku", "fi", "n"};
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
