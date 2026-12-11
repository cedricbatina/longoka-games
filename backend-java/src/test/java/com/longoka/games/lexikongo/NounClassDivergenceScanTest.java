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
}
