package com.longoka.games.orchestration;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ExecutionPlanTest {
  private static ExecutionPlan sample() {
    return new ExecutionPlan(List.of(
        new ExecutionPlan.Step("audio", Set.of(), "native-audio", "{\"source\":\"narration.wav\"}"),
        new ExecutionPlan.Step("image", Set.of(), "native-image", "{\"source\":\"frame.png\"}"),
        new ExecutionPlan.Step("compose", Set.of("audio", "image"), "composition", "{\"preset\":\"Organic\"}"),
        new ExecutionPlan.Step("craft", Set.of("compose"), "filmcraft", "{\"scene\":\"P02\"}"),
        new ExecutionPlan.Step("quality", Set.of("craft"), "quality", "{}")));
  }

  @Test void ordersDependenciesDeterministically() {
    assertEquals(List.of("audio", "image", "compose", "craft", "quality"),
        sample().orderedStepIds());
  }

  @Test void reportsReadyWorkWithoutExecutingTools() {
    var plan = sample();
    assertEquals(Set.of("audio", "image"), plan.readyAfter(Set.of()));
    assertEquals(Set.of("compose"), plan.readyAfter(Set.of("audio", "image")));
    assertEquals(Set.of("quality"), plan.readyAfter(Set.of("audio", "image", "compose", "craft")));
  }

  @Test void receiptIsDeterministicAndSensitiveToPayload() {
    var a = sample().receipt();
    var b = sample().receipt();
    assertEquals(a.planSha256(), b.planSha256());
    assertEquals(64, a.planSha256().length());

    var changed = new ExecutionPlan(List.of(
        new ExecutionPlan.Step("audio", Set.of(), "native-audio", "{\"source\":\"other.wav\"}")));
    assertNotEquals(a.planSha256(), changed.receipt().planSha256());
  }

  @Test void rejectsMissingDependencyDuplicateAndCycle() {
    assertThrows(IllegalArgumentException.class, () -> new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of("missing"), "x", ""))));
    assertThrows(IllegalArgumentException.class, () -> new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of(), "x", ""),
        new ExecutionPlan.Step("a", Set.of(), "y", ""))));
    var cyclic = new ExecutionPlan(List.of(
        new ExecutionPlan.Step("a", Set.of("b"), "x", ""),
        new ExecutionPlan.Step("b", Set.of("a"), "x", "")));
    assertThrows(IllegalStateException.class, cyclic::orderedStepIds);
  }
}
