/*
 FILE CONTRACT (Non-Null):
 - Events are immutable and ordered with strictly increasing sequences.
 - Appending returns a new log and never mutates the old one.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable, ordered record of {@link ContractEvent} facts. */
public final class ContractEventLog {

    public static final ContractEventLog EMPTY = new ContractEventLog(List.of());

    private final List<ContractEvent> events;

    private ContractEventLog(List<ContractEvent> values) {
        List<ContractEvent> safe = new ArrayList<>();
        long lastSequence = 0;
        for (ContractEvent event : Objects.requireNonNullElse(values, List.<ContractEvent>of())) {
            if (event == null) {
                continue;
            }
            if (event.sequence() <= lastSequence) {
                throw new IllegalArgumentException(
                    "Event sequences must increase: " + event.sequence()
                );
            }
            lastSequence = event.sequence();
            safe.add(event);
        }
        this.events = List.copyOf(safe);
    }

    public static ContractEventLog of(List<ContractEvent> events) {
        return new ContractEventLog(events);
    }

    public List<ContractEvent> events() {
        return events;
    }

    public int size() {
        return events.size();
    }

    public long nextSequence() {
        return events.isEmpty() ? 1 : events.get(events.size() - 1).sequence() + 1;
    }

    /** Returns a new log with {@code event} added. The event sequence must be the next one. */
    public ContractEventLog append(ContractEvent event) {
        ContractEvent safe = Objects.requireNonNull(event, "An event is required.");
        if (safe.sequence() != nextSequence()) {
            throw new IllegalArgumentException(
                "Expected event sequence " + nextSequence() + " but got " + safe.sequence() + "."
            );
        }
        List<ContractEvent> copy = new ArrayList<>(events);
        copy.add(safe);
        return new ContractEventLog(copy);
    }

    /** Convenience append that assigns the next sequence. */
    public ContractEventLog append(
        long revision,
        ContractEvent.Kind kind,
        String code,
        String subjectId,
        String message
    ) {
        return append(new ContractEvent(nextSequence(), revision, kind, code, subjectId, message));
    }
}
