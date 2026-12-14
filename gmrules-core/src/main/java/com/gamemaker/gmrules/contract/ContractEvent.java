/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Sequence numbers start at 1 and increase by 1 per log.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.Objects;

/**
 * One authoritative fact core recorded while it ran.
 *
 * <p>Events are the record a consumer reports, replays, or animates. They carry
 * a code, never a rule formula the consumer must apply.</p>
 */
public record ContractEvent(
    long sequence,
    long revision,
    Kind kind,
    String code,
    String subjectId,
    String message
) {

    public enum Kind {
        /** Session started, changed, finalised, or failed. */
        LIFECYCLE,
        /** A decision was requested, answered, or refused. */
        DECISION,
        /** An authoritative value changed. */
        VALUE,
        /** A diagnostic was raised. */
        DIAGNOSTIC
    }

    public ContractEvent {
        kind = Objects.requireNonNullElse(kind, Kind.LIFECYCLE);
        code = Objects.toString(code, "").trim();
        subjectId = Objects.toString(subjectId, "").trim();
        message = Objects.toString(message, "");
        if (sequence < 1) {
            throw new IllegalArgumentException("Event sequence starts at 1.");
        }
        if (revision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
        if (code.isEmpty()) {
            throw new IllegalArgumentException("An event needs a code.");
        }
    }
}
