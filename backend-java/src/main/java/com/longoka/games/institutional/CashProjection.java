package com.longoka.games.institutional;

import java.time.LocalDate;
import java.util.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.*;

/** Explicit cash scenarios, not a ledger or a forecast of uncertain receipts. */
public final class CashProjection {
    private CashProjection() {}
    public record Flow(String id, LocalDate date, Money signedAmount) {
        public Flow {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Missing flow id");
            Objects.requireNonNull(date);
            Objects.requireNonNull(signedAmount);
        }
    }
    public record Day(LocalDate date, Money net, Money balance) {}
    public record Scenario(Money closing, Money minimum, LocalDate firstNegative, List<Day> days) {}
    public static Scenario project(Money opening, LocalDate start, LocalDate end, List<Flow> flows) {
        Objects.requireNonNull(opening);
        if (end.isBefore(start)) throw new IllegalArgumentException("Invalid horizon");
        var ids = new HashSet<String>();
        var byDay = new TreeMap<LocalDate,Money>();
        var zero = new Money(opening.currency(), java.math.BigDecimal.ZERO);
        for (Flow f : flows) {
            if (!ids.add(f.id())) throw new IllegalArgumentException("Duplicate flow");
            if (f.date().isBefore(start) || f.date().isAfter(end))
                throw new IllegalArgumentException("Flow outside horizon");
            byDay.merge(f.date(),zero.add(f.signedAmount()),Money::add);
        }
        Money balance = opening, minimum = opening;
        LocalDate negative = opening.amount().signum()<0 ? start : null;
        var days = new ArrayList<Day>();
        for (var entry : byDay.entrySet()) {
            balance = balance.add(entry.getValue());
            if (balance.compare(minimum)<0) minimum = balance;
            if (negative==null && balance.amount().signum()<0) negative=entry.getKey();
            days.add(new Day(entry.getKey(),entry.getValue(),balance));
        }
        return new Scenario(balance,minimum,negative,List.copyOf(days));
    }
}
