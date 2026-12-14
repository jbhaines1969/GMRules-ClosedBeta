/*
 FILE CONTRACT (Non-Null):
 - The ledger is immutable. Every change returns a new ledger.
 - Ids are unique. A dependency must exist before the contribution that needs it.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Everything core has recorded about one character or combatant, in order.
 *
 * <p>The ledger owns the rules that keep state consistent: unique ids,
 * dependencies that exist, revisions that do not go backwards, and retraction
 * that removes dependents. A consumer adds answers; it never edits values.</p>
 */
public final class ContributionLedger {

    public static final ContributionLedger EMPTY = new ContributionLedger(List.of());

    private final List<Contribution> contributions;
    private final Map<String, Contribution> byId;
    private final long revision;

    private ContributionLedger(List<Contribution> values) {
        List<Contribution> safe = new ArrayList<>();
        Map<String, Contribution> index = new LinkedHashMap<>();
        long highest = 0;
        for (Contribution contribution : Objects.requireNonNullElse(
            values,
            List.<Contribution>of()
        )) {
            if (contribution == null) {
                continue;
            }
            if (index.putIfAbsent(contribution.id(), contribution) != null) {
                throw new IllegalArgumentException(
                    "Duplicate contribution id: " + contribution.id()
                );
            }
            safe.add(contribution);
            highest = Math.max(highest, contribution.revision());
        }
        this.contributions = List.copyOf(safe);
        this.byId = Map.copyOf(index);
        this.revision = highest;
    }

    public static ContributionLedger of(List<Contribution> values) {
        return new ContributionLedger(values);
    }

    /** Contributions in the order they were applied. Immutable. */
    public List<Contribution> contributions() {
        return contributions;
    }

    public Optional<Contribution> find(String id) {
        return Optional.ofNullable(byId.get(Objects.toString(id, "").trim()));
    }

    public boolean contains(String id) {
        return byId.containsKey(Objects.toString(id, "").trim());
    }

    /** Highest revision the ledger holds. */
    public long revision() {
        return revision;
    }

    /**
     * Adds one contribution.
     *
     * <p>Applying the same contribution twice is a no-op, so a retried answer is
     * safe. Reusing an id with different content is refused.</p>
     */
    public ContributionChange apply(Contribution contribution) {
        Contribution safe = Objects.requireNonNull(contribution, "A contribution is required.");
        Contribution existing = byId.get(safe.id());
        if (existing != null) {
            return existing.equals(safe)
                ? ContributionChange.unchanged(this)
                : ContributionChange.refused(this, ContributionFault.DUPLICATE_ID);
        }
        if (safe.revision() < revision) {
            return ContributionChange.refused(this, ContributionFault.OUT_OF_ORDER_REVISION);
        }
        for (String dependency : safe.dependsOn()) {
            if (!byId.containsKey(dependency)) {
                return ContributionChange.refused(this, ContributionFault.UNKNOWN_DEPENDENCY);
            }
        }
        List<Contribution> copy = new ArrayList<>(contributions);
        copy.add(safe);
        return ContributionChange.applied(
            new ContributionLedger(copy),
            List.of(safe.id())
        );
    }

    /**
     * Removes one contribution and everything that depends on it, in one step.
     *
     * @return the new ledger and every removed id, sorted
     */
    public ContributionChange retract(String id) {
        String key = Objects.toString(id, "").trim();
        if (!byId.containsKey(key)) {
            return ContributionChange.refused(this, ContributionFault.UNKNOWN_CONTRIBUTION);
        }
        Set<String> removed = new TreeSet<>(dependentsOf(key));
        removed.add(key);
        List<Contribution> copy = new ArrayList<>();
        for (Contribution contribution : contributions) {
            if (!removed.contains(contribution.id())) {
                copy.add(contribution);
            }
        }
        return ContributionChange.applied(new ContributionLedger(copy), List.copyOf(removed));
    }

    /** Ids that depend on {@code id}, directly or through other contributions. */
    public Set<String> dependentsOf(String id) {
        String key = Objects.toString(id, "").trim();
        Set<String> found = new TreeSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.add(key);
        Set<String> seen = new HashSet<>();
        seen.add(key);
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            for (Contribution contribution : contributions) {
                if (!contribution.dependsOn().contains(current)) {
                    continue;
                }
                if (seen.add(contribution.id())) {
                    found.add(contribution.id());
                    pending.addLast(contribution.id());
                }
            }
        }
        return Set.copyOf(found);
    }
}
