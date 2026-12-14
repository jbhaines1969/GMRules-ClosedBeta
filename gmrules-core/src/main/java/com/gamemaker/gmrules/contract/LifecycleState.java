// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

/** The states a decision session can be in. */
public enum LifecycleState {
    /** Core accepts answers and can ask more decisions. */
    OPEN,
    /** Core validated the result and will accept no more answers. */
    FINALISED,
    /** Core found a blocking fault and will accept no more answers. */
    INVALID
}
