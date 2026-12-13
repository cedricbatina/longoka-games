package com.longoka.games.institutional;

import java.time.LocalDate;
import java.util.*;
import com.longoka.games.orchestration.ExecutionPlan;
import static com.longoka.games.institutional.InstitutionalPrimitives.*;

/** Read-only ordering proposals. Existing dependency planner is reused. */
public final class ObligationPlanning {
    private ObligationPlanning() {}
    public record Obligation(String id, LocalDate deadline, int priority, Set<String> dependencies) {
        public Obligation {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Missing obligation id");
            Objects.requireNonNull(deadline);
            if (priority < 0 || priority > 3) throw new IllegalArgumentException("Invalid priority");
            dependencies = Set.copyOf(dependencies);
        }
    }
    public record Candidate(String id, long daysRemaining, DeadlineBand band, int priority) {}
    public static List<Candidate> ready(List<Obligation> obligations, Set<String> completed, LocalDate asOf) {
        Objects.requireNonNull(asOf);
        Objects.requireNonNull(completed);
        if (obligations.isEmpty()) {
            if (!completed.isEmpty()) throw new IllegalArgumentException("Unknown completed obligation");
            return List.of();
        }
        var steps = obligations.stream().map(o -> new ExecutionPlan.Step(o.id(),o.dependencies(),"institutional-obligation","")).toList();
        var plan = new ExecutionPlan(steps);
        plan.orderedStepIds(); // Reject cycles even in branches not currently ready.
        for (String id : completed) {
            var step = plan.steps().get(id);
            if (step == null || !completed.containsAll(step.dependsOn()))
                throw new IllegalArgumentException("Inconsistent completion evidence");
        }
        var ready = plan.readyAfter(completed);
        return obligations.stream().filter(o -> ready.contains(o.id()))
            .map(o -> new Candidate(o.id(),daysUntil(asOf,o.deadline()),deadlineBand(asOf,o.deadline()),o.priority()))
            .sorted(Comparator.comparingInt(Candidate::priority).thenComparingLong(Candidate::daysRemaining).thenComparing(Candidate::id))
            .toList();
    }
}
