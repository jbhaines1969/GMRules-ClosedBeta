// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

/** Typed reason a ledger change was refused. */
public enum ContributionFault {
    /** The id already exists with different content. */
    DUPLICATE_ID,
    /** A dependency does not exist in the ledger. */
    UNKNOWN_DEPENDENCY,
    /** The contribution belongs to an older revision than the ledger holds. */
    OUT_OF_ORDER_REVISION,
    /** The named contribution is not in the ledger. */
    UNKNOWN_CONTRIBUTION
}
