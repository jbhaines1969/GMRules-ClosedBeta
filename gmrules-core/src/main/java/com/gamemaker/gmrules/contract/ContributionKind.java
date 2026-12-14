// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

/**
 * Where a contribution came from.
 *
 * <p>Provenance is part of the value. A later rule may replace a selected value
 * but must not silently replace a calculated one.</p>
 */
public enum ContributionKind {
    /** The consumer chose it through a decision. */
    SELECTED,
    /** The Game definition supplies it. */
    DEFINITION,
    /** Core rolled or generated it. */
    GENERATED,
    /** Core derived it from other contributions. */
    CALCULATED
}
