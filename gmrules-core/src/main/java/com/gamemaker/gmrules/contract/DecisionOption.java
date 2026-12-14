/*
 FILE CONTRACT (Non-Null):
 - All text fields are non-null. An unavailable option carries a reason.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.Objects;

/**
 * One legal choice core offers for a decision.
 *
 * <p>Options are typed data. A consumer shows them and returns ids. It never
 * decides which option is legal.</p>
 */
public record DecisionOption(
    String id,
    String label,
    String detail,
    boolean available,
    String unavailableReason
) {

    public DecisionOption {
        id = Objects.toString(id, "").trim();
        label = Objects.toString(label, "");
        detail = Objects.toString(detail, "");
        unavailableReason = Objects.toString(unavailableReason, "").trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("A decision option needs an id.");
        }
        if (!available && unavailableReason.isEmpty()) {
            throw new IllegalArgumentException(
                "An unavailable option needs a reason: " + id
            );
        }
    }

    public static DecisionOption of(String id, String label) {
        return new DecisionOption(id, label, "", true, "");
    }

    public static DecisionOption unavailable(String id, String label, String reason) {
        return new DecisionOption(id, label, "", false, reason);
    }
}
