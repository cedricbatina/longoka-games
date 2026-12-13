package com.longoka.games.institutional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.Objects;

/** Pure reusable operations; no I/O, permissions or accounting policy. */
public final class InstitutionalPrimitives {
    private InstitutionalPrimitives() {}

    public record Money(Currency currency, BigDecimal amount) {
        public Money {
            Objects.requireNonNull(currency);
            Objects.requireNonNull(amount);
            int scale = currency.getDefaultFractionDigits();
            if (scale < 0) throw new IllegalArgumentException("Unsupported currency");
            amount = amount.setScale(scale, RoundingMode.UNNECESSARY);
        }
        public static Money of(String currency, String amount) {
            return new Money(Currency.getInstance(currency), new BigDecimal(amount));
        }
        private void compatible(Money other) {
            if (!currency.equals(other.currency)) throw new IllegalArgumentException("Currency mismatch");
        }
        public Money add(Money other) {
            compatible(other);
            return new Money(currency, amount.add(other.amount));
        }
        public Money subtract(Money other) {
            compatible(other);
            return new Money(currency, amount.subtract(other.amount));
        }
        public Money multiply(BigDecimal factor, RoundingMode rounding) {
            return new Money(currency, amount.multiply(factor).setScale(amount.scale(), rounding));
        }
        public int compare(Money other) {
            compatible(other);
            return amount.compareTo(other.amount);
        }
        public BigDecimal ratio(Money other, int scale, RoundingMode rounding) {
            compatible(other);
            return amount.divide(other.amount, scale, rounding);
        }
    }

    /** Signed calendar days: positive means future, negative overdue. */
    public static long daysUntil(LocalDate asOf, LocalDate deadline) {
        return ChronoUnit.DAYS.between(asOf, deadline);
    }
    public static long overdueDays(LocalDate asOf, LocalDate deadline) {
        return Math.max(0, -daysUntil(asOf, deadline));
    }
    /** Anchor-based monthly recurrence avoids cumulative February drift. */
    public static LocalDate monthlyOccurrence(LocalDate anchor, long index) {
        if (index < 0) throw new IllegalArgumentException("Negative recurrence index");
        return anchor.plusMonths(index);
    }
    public enum DeadlineBand { OVERDUE, TODAY, DUE_1, DUE_7, DUE_14, LATER }
    public static DeadlineBand deadlineBand(LocalDate asOf, LocalDate deadline) {
        long days = daysUntil(asOf, deadline);
        if (days < 0) return DeadlineBand.OVERDUE;
        if (days == 0) return DeadlineBand.TODAY;
        if (days == 1) return DeadlineBand.DUE_1;
        if (days <= 7) return DeadlineBand.DUE_7;
        if (days <= 14) return DeadlineBand.DUE_14;
        return DeadlineBand.LATER;
    }
}
