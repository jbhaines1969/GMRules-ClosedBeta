/*
 FILE CONTRACT (Non-Null):
 - The reason, message, and revision are always present.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.Objects;

/**
 * Typed reason core refused an answer.
 *
 * <p>A refusal is data. A consumer reports it and asks for the current state.
 * It must not retry with a guessed or corrected answer of its own.</p>
 */
public record DecisionRejection(Reason reason, String message, long currentRevision) {

    public enum Reason {
        /** The answer names a request that is not open. */
        UNKNOWN_REQUEST,
        /** The answer was built on an older revision. */
        STALE_REVISION,
        /** The same option was selected twice. */
        DUPLICATE_SELECTION,
        /** A selected option is not part of this request. */
        UNKNOWN_OPTION,
        /** A selected option is offered but not legal now. */
        UNAVAILABLE_OPTION,
        /** Too few or too many selections. */
        SELECTION_COUNT
    }

    public DecisionRejection {
        reason = Objects.requireNonNullElse(reason, Reason.UNKNOWN_REQUEST);
        message = Objects.toString(message, "").trim();
        if (message.isEmpty()) {
            throw new IllegalArgumentException("A rejection needs a message.");
        }
        if (currentRevision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
    }

    public static DecisionRejection of(Reason reason, String message, long currentRevision) {
        return new DecisionRejection(reason, message, currentRevision);
    }
}
