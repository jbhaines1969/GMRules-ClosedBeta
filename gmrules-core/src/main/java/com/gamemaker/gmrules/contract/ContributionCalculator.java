/*
 FILE CONTRACT (Non-Null):
 - The dependency list passed to the calculator is immutable and holds no nulls.
 - An empty result means core cannot rebuild the value now; it stays removed.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.List;
import java.util.OptionalInt;

/**
 * Core-owned rule that rebuilds one derived contribution.
 *
 * <p>A calculated value names its dependencies. When one changes, core asks this
 * rule for the new value instead of leaving the old number or deleting it. The
 * rule is supplied by the mechanics owner, so a retraction never guesses.</p>
 */
@FunctionalInterface
public interface ContributionCalculator {

    /**
     * Recomputes one calculated contribution from its dependencies.
     *
     * @return the new amount, or empty when the value cannot be rebuilt
     */
    OptionalInt recalculate(Contribution target, List<Contribution> dependencies);
}
