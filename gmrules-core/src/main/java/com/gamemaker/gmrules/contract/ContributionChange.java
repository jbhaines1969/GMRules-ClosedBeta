/*
 FILE CONTRACT (Non-Null):
 - Lists are immutable. A fault is present only when the change was refused.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The authoritative result of one ledger change.
 *
 * <p>An accepted change reports the new ledger and the ids it touched. A refused
 * change reports a typed fault and returns the unchanged ledger.</p>
 */
public record ContributionChange(
    boolean accepted,
    boolean unchanged,
    ContributionLedger ledger,
    List<String> affectedIds,
    Optional<ContributionFault> fault
) {

    public ContributionChange {
        ledger = Objects.requireNonNull(ledger, "A change needs a ledger.");
        List<String> safeAffected = new ArrayList<>();
        for (String id : Objects.requireNonNullElse(affectedIds, List.<String>of())) {
            String value = Objects.toString(id, "").trim();
            if (!value.isEmpty()) {
                safeAffected.add(value);
            }
        }
        affectedIds = List.copyOf(safeAffected);
        fault = Objects.requireNonNullElseGet(fault, Optional::empty);
        if (unchanged && !accepted) {
            throw new IllegalArgumentException("An unchanged change is accepted.");
        }
        if (accepted && fault.isPresent()) {
            throw new IllegalArgumentException("An accepted change cannot carry a fault.");
        }
        if (!accepted && fault.isEmpty()) {
            throw new IllegalArgumentException("A refused change needs a fault.");
        }
    }

    static ContributionChange applied(
        ContributionLedger ledger,
        List<String> affectedIds
    ) {
        return new ContributionChange(true, false, ledger, affectedIds, Optional.empty());
    }

    static ContributionChange unchanged(ContributionLedger ledger) {
        return new ContributionChange(true, true, ledger, List.of(), Optional.empty());
    }

    static ContributionChange refused(ContributionLedger ledger, ContributionFault fault) {
        return new ContributionChange(false, false, ledger, List.of(), Optional.of(fault));
    }
}
