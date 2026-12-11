package com.longoka.games.lexikongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NounClassMorphologyTest {

  @Test
  void prefixAloneDoesNotSettleMu() {
    assertEquals(java.util.List.of("mu-ba", "mu-mi"), NounClassMorphology.candidatesForForm("muntu"));
    assertEquals(java.util.List.of("ki-bi"), NounClassMorphology.candidatesForForm("kima"));
  }

  @Test
  void approvedLexiconWinsOverMorphology() {
    assertEquals("agreement", NounClassMorphology.relation("mu-ba", "muntu", "bantu"));
    assertEquals("agreement", NounClassMorphology.relation("mu-mi", "musamu", "misamu"));
    assertEquals("agreement", NounClassMorphology.relation("ki-bi", "kinsamu", "binsamu"));
    assertEquals("prepared", NounClassMorphology.relation("bu-ma", "diambu", "maambu"));
    assertEquals("agreement", NounClassMorphology.relation("ki-bi", "kima", "bima"));
    assertEquals("contradiction", NounClassMorphology.relation("mu-ba", "kima", "bima"));
    assertEquals("settled", NounClassMorphology.relation("di-ma", "kumi", "makumi"));
    assertEquals("settled", NounClassMorphology.relation("di-ma", "bundu", "mabundu"));
    assertEquals("settled", NounClassMorphology.relation("di-ma", "kumi na mosi", ""));
    assertEquals("agreement", NounClassMorphology.relation("ku-ma", "kuulu", "maalu"));
  }

  @Test
  void themeRuleDoesNotForceDiMa() {
    NounClassMorphology.Analysis kuma = NounClassMorphology.analyzePair("kuma", "makuma");
    assertEquals("ambiguous", kuma.status());
    assertEquals(null, kuma.nounClass());
    assertEquals(null, NounClassMorphology.founderDecision("kuma", "makuma"));
    assertEquals("di-ma", NounClassMorphology.analyzePair("dikakani", "madikakani").nounClass());
    assertEquals("agreement", NounClassMorphology.relationBeforeThemeRule("bu-ma", "bundu", "mabundu"));
    assertEquals("compatible", NounClassMorphology.relationAtThemeRule("bu-ma", "bundu", "mabundu"));
  }

  @Test
  void onePrefixOrSubclassDoesNotBecomeAContradiction() {
    assertEquals("unmapped", NounClassMorphology.relation("n-zi", "bungu", ""));
    assertEquals("unmapped", NounClassMorphology.relation("di-ma", "nana", ""));
    assertEquals("agreement", NounClassMorphology.relation("n-zi", "ngonda", "ngonda"));
    assertEquals("unmapped", NounClassMorphology.relation("mu-ba", "ngeye", ""));
    assertEquals("source-data", NounClassMorphology.review("mu-ba", "ngeye", ""));
    assertEquals("lu-zi", NounClassMorphology.analyzePair("ludikilua", "zindikilua").nounClass());
    assertEquals("contradiction", NounClassMorphology.relation("n-zi", "ludikilua", "zindikilua"));
    assertEquals("lexical-candidate", NounClassMorphology.review("n-zi", "ludikilua", "zindikilua"));
    assertEquals("lu-ma", NounClassMorphology.analyzePair("lukonko", "makonko").nounClass());
    assertEquals("contradiction", NounClassMorphology.relation("di-ma", "lukonko", "makonko"));
    NounClassMorphology.Analysis sana = NounClassMorphology.analyzePair("sana", "bisana");
    assertEquals("ambiguous", sana.status());
    assertTrue(sana.candidates().contains("ki-bi"));
    assertEquals(null, NounClassMorphology.founderDecision("sana", "bisana"));
    assertEquals("prepared", NounClassMorphology.relation("lu-tu", "lubamba", "zimbamba"));
    assertEquals("lexical-candidate", NounClassMorphology.review("fi-bi", "kifu", "bifu"));
    assertFalse(NounClassMorphology.usableInGrammarGame("bu-ma", "diambu", "maambu"));
    assertTrue(NounClassMorphology.usableInGrammarGame("di-ma", "kumi", "makumi"));
  }

  @Test
  void sanuOmissionRetainsKiBiWithoutGeneralizing() {
    assertEquals("settled", NounClassMorphology.relation("ki-bi", "kisanu", "bisanu"));
    assertEquals("settled", NounClassMorphology.relation("ki-bi", "sanu", "bisanu"));
    assertEquals("prepared", NounClassMorphology.relation("fi-bi", "sanu", "bisanu"));
    assertTrue(NounClassMorphology.usableInGrammarGame("ki-bi", "sanu", "bisanu"));
    assertFalse(NounClassMorphology.usableInGrammarGame("fi-bi", "sanu", "bisanu"));
    assertEquals(null, NounClassMorphology.founderDecision("sana", "bisana"));
    assertEquals(null, NounClassMorphology.founderDecision("sanu", ""));
    assertEquals(null, NounClassMorphology.founderDecision("sanu", "masanu"));
  }

  @Test
  void contradictionStaysOutOfTheCanon() {
    NounClassMorphology.Analysis analysis = NounClassMorphology.analyzePair("diambu", "maambu");
    assertEquals("likely", analysis.status());
    assertEquals("di-ma", analysis.nounClass());
    NounClassMorphology.Analysis kumi = NounClassMorphology.analyzePair("kumi", "makumi");
    assertEquals("ambiguous", kumi.status());
    assertEquals(null, kumi.nounClass());
    assertEquals("di-ma", NounClassMorphology.founderDecision("kumi", "makumi").nounClass());
    assertFalse(NounClassMorphology.relation("bu-ma", "diambu", "maambu").equals("agreement"));
    assertTrue(NounClassMorphology.relation("mu-ba", "muntu", "bantu").equals("agreement"));
  }
}
