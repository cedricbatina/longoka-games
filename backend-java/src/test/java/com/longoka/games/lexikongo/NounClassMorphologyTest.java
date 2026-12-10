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
    assertEquals("contradiction", NounClassMorphology.relation("bu-ma", "diambu", "maambu"));
    assertEquals("agreement", NounClassMorphology.relation("ki-bi", "kima", "bima"));
    assertEquals("contradiction", NounClassMorphology.relation("mu-ba", "kima", "bima"));
  }

  @Test
  void contradictionStaysOutOfTheCanon() {
    NounClassMorphology.Analysis analysis = NounClassMorphology.analyzePair("diambu", "maambu");
    assertEquals("likely", analysis.status());
    assertEquals("di-ma", analysis.nounClass());
    assertFalse(NounClassMorphology.relation("bu-ma", "diambu", "maambu").equals("agreement"));
    assertTrue(NounClassMorphology.relation("mu-ba", "muntu", "bantu").equals("agreement"));
  }
}
