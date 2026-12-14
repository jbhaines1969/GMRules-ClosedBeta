/*
 FILE CONTRACT (Non-Null):
 - All text fields are non-null. The dependency list is immutable.
 - A contribution never depends on itself.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One value core owns, with its provenance.
 *
 * <p>A contribution names what it changes, what produced it, and what it depends
 * on. Retracting one contribution retracts everything that depends on it, so a
 * later rule cannot keep a stale value.</p>
 */
public record Contribution(
    String id,
    String targetId,
    ContributionKind kind,
    String sourceDecisionId,
    String sourceOptionId,
    int amount,
    List<String> dependsOn,
    long revision
) {

    public Contribution {
        id = Objects.toString(id, "").trim();
        targetId = Objects.toString(targetId, "").trim();
        kind = Objects.requireNonNullElse(kind, ContributionKind.DEFINITION);
        sourceDecisionId = Objects.toString(sourceDecisionId, "").trim();
        sourceOptionId = Objects.toString(sourceOptionId, "").trim();
        List<String> safeDependsOn = new ArrayList<>();
        for (String dependency : Objects.requireNonNullElse(dependsOn, List.<String>of())) {
            String value = Objects.toString(dependency, "").trim();
            if (value.isEmpty() || safeDependsOn.contains(value)) {
                continue;
            }
            if (value.equals(id)) {
                throw new IllegalArgumentException("A contribution cannot depend on itself: " + id);
            }
            safeDependsOn.add(value);
        }
        dependsOn = List.copyOf(safeDependsOn);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("A contribution needs an id.");
        }
        if (targetId.isEmpty()) {
            throw new IllegalArgumentException("A contribution needs a target: " + id);
        }
        if (revision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
    }

    /** A definition-sourced contribution with no dependencies. */
    public static Contribution definition(String id, String targetId, int amount, long revision) {
        return new Contribution(
            id, targetId, ContributionKind.DEFINITION, "", "", amount, List.of(), revision
        );
    }

    /** A value core derives from other contributions. */
    public static Contribution calculated(
        String id,
        String targetId,
        int amount,
        List<String> dependsOn,
        long revision
    ) {
        return new Contribution(
            id, targetId, ContributionKind.CALCULATED, "", "", amount, dependsOn, revision
        );
    }

    /** A contribution produced by a decision answer. */
    public static Contribution selected(
        String id,
        String targetId,
        String decisionId,
        String optionId,
        int amount,
        List<String> dependsOn,
        long revision
    ) {
        return new Contribution(
            id, targetId, ContributionKind.SELECTED, decisionId, optionId, amount, dependsOn, revision
        );
    }
}
