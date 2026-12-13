package com.longoka.games.institutional;

import java.util.*;
import static com.longoka.games.institutional.InstitutionalPrimitives.Money;

/** Exact one-to-one reconciliation proposals, never accounting postings. */
public final class PaymentReconciliation {
    private PaymentReconciliation() {}
    public record Entry(String id, String reference, Money amount) {
        public Entry {
            if (id == null || id.isBlank() || reference == null || reference.isBlank())
                throw new IllegalArgumentException("Missing identity");
            Objects.requireNonNull(amount);
            if (amount.amount().signum() <= 0) throw new IllegalArgumentException("Nonpositive amount");
        }
    }
    public enum Status { EXACT, UNMATCHED, AMBIGUOUS }
    public record Result(String invoiceId, Status status, List<String> paymentIds) {}
    private record Key(String reference, Money amount) {}
    private static Map<Key,List<Entry>> index(List<Entry> entries) {
        var ids = new HashSet<String>();
        Map<Key,List<Entry>> result = new HashMap<>();
        for (Entry e : entries) {
            if (!ids.add(e.id())) throw new IllegalArgumentException("Duplicate entry id");
            result.computeIfAbsent(new Key(e.reference(),e.amount()), k -> new ArrayList<>()).add(e);
        }
        return result;
    }
    public static List<Result> reconcile(List<Entry> invoices, List<Entry> payments) {
        var invoiceIndex = index(invoices);
        var paymentIndex = index(payments);
        List<Result> results = new ArrayList<>();
        for (Entry invoice : invoices) {
            var key = new Key(invoice.reference(),invoice.amount());
            var candidates = paymentIndex.getOrDefault(key,List.of());
            var ids = candidates.stream().map(Entry::id).sorted().toList();
            var status = candidates.isEmpty() ? Status.UNMATCHED :
                candidates.size() == 1 && invoiceIndex.get(key).size() == 1 ? Status.EXACT : Status.AMBIGUOUS;
            results.add(new Result(invoice.id(),status,ids));
        }
        return List.copyOf(results);
    }
}
