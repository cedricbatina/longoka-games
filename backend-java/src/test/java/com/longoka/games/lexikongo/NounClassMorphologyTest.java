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
    assertEquals("compatible", NounClassMorphology.relation("di-ma", "kumi", "makumi"));
    assertEquals("compatible", NounClassMorphology.relation("di-ma", "bundu", "mabundu"));
    assertEquals("compatible", NounClassMorphology.relation("di-ma", "kumi na mosi", ""));
    assertEquals("agreement", NounClassMorphology.relation("ku-ma", "kuulu", "maalu"));
  }

  @Test
  void contradictionStaysOutOfTheCanon() {
    NounClassMorphology.Analysis analysis = NounClassMorphology.analyzePair("diambu", "maambu");
    assertEquals("likely", analysis.status());
    assertEquals("di-ma", analysis.nounClass());
    NounClassMorphology.Analysis kumi = NounClassMorphology.analyzePair("kumi", "makumi");
    assertEquals("ambiguous", kumi.status());
    assertEquals(null, kumi.nounClass());
    assertFalse(NounClassMorphology.relation("bu-ma", "diambu", "maambu").equals("agreement"));
    assertTrue(NounClassMorphology.relation("mu-ba", "muntu", "bantu").equals("agreement"));
  }
}
