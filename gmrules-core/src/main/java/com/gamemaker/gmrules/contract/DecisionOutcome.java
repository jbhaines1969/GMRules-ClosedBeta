/*
 FILE CONTRACT (Non-Null):
 - Lists are immutable. A rejection is present only when the answer was refused.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Core's authoritative reply to one submitted answer.
 *
 * <p>An accepted answer reports the new revision and the decisions that remain
 * open. A refused answer carries the typed reason and leaves state unchanged.</p>
 */
public record DecisionOutcome(
    boolean accepted,
    long revision,
    List<DecisionRequest> outstanding,
    Optional<DecisionRejection> rejection
) {

    public DecisionOutcome {
        List<DecisionRequest> safeOutstanding = new ArrayList<>();
        for (DecisionRequest request : Objects.requireNonNullElse(
            outstanding,
            List.<DecisionRequest>of()
        )) {
            if (request != null) {
                safeOutstanding.add(request);
            }
        }
        outstanding = List.copyOf(safeOutstanding);
        rejection = Objects.requireNonNullElseGet(rejection, Optional::empty);
        if (revision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
        if (!accepted && rejection.isEmpty()) {
            throw new IllegalArgumentException("A refused answer needs a rejection.");
        }
        if (accepted && rejection.isPresent()) {
            throw new IllegalArgumentException("An accepted answer cannot carry a rejection.");
        }
    }

    public static DecisionOutcome accepted(long revision, List<DecisionRequest> outstanding) {
        return new DecisionOutcome(true, revision, outstanding, Optional.empty());
    }

    public static DecisionOutcome refused(long revision, DecisionRejection rejection) {
        return new DecisionOutcome(false, revision, List.of(), Optional.of(rejection));
    }

    public boolean complete() {
        return accepted && outstanding.isEmpty();
    }
}
