/*
 FILE CONTRACT (Non-Null):
 - The entry list is immutable when read. Entries are never null.
 - Replay fails loudly on a missing or mismatched roll; it never invents a value.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import com.gamemaker.gmrules.GameMechanics.DiceRoller;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A die source that records every roll, or replays a recorded run exactly.
 *
 * <p>Injected randomness makes a generation or combat run repeatable. A replay
 * returns the same numbers in the same order. When the tape runs out, or a replay
 * asks for a different die, core refuses instead of rolling something new.</p>
 */
public final class RollTape implements DiceRoller {

    /** One recorded die result, with the die type it came from. */
    public record Entry(int sides, int value) {
        public Entry {
            if (sides < 1) {
                throw new IllegalArgumentException("A die needs at least one side.");
            }
            if (value < 1 || value > sides) {
                throw new IllegalArgumentException(
                    "Rolled value " + value + " is outside a d" + sides + "."
                );
            }
        }
    }

    private final List<Entry> entries;
    private final boolean recording;
    private final DiceRoller random;
    private int cursor;

    private RollTape(List<Entry> entries, boolean recording, DiceRoller random) {
        List<Entry> safe = new ArrayList<>();
        for (Entry entry : Objects.requireNonNullElse(entries, List.<Entry>of())) {
            if (entry != null) {
                safe.add(entry);
            }
        }
        this.entries = safe;
        this.recording = recording;
        this.random = Objects.requireNonNullElseGet(random, DiceRoller::random);
        this.cursor = 0;
    }

    /** A tape that returns the given rolls, in order. */
    public static RollTape replay(List<Entry> entries) {
        return new RollTape(entries, false, DiceRoller.random());
    }

    /** A tape that rolls from the core random source and keeps a record. */
    public static RollTape recording() {
        return new RollTape(List.of(), true, DiceRoller.random());
    }

    /** A tape that rolls from a caller-supplied source and keeps a record. */
    public static RollTape recording(DiceRoller diceRoller) {
        return new RollTape(List.of(), true, diceRoller);
    }

    @Override
    public int roll(int dieSides) {
        if (dieSides < 1) {
            throw new IllegalArgumentException("A die needs at least one side.");
        }
        if (cursor < entries.size()) {
            Entry entry = entries.get(cursor);
            if (entry.sides() != dieSides) {
                throw new IllegalStateException(
                    "Recorded roll " + entry.sides() + " is not a d" + dieSides + "."
                );
            }
            cursor++;
            return entry.value();
        }
        if (!recording) {
            throw new IllegalStateException(
                "The roll tape has no recorded value for a d" + dieSides + "."
            );
        }
        int value = random.roll(dieSides);
        entries.add(new Entry(dieSides, value));
        cursor++;
        return value;
    }

    /** Every roll this tape holds, in order. Immutable. */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    public int recordedCount() {
        return entries.size();
    }

    public int remainingCount() {
        return Math.max(0, entries.size() - cursor);
    }

    /** True when a replay has returned every recorded value. */
    public boolean replayConsumed() {
        return !recording && cursor >= entries.size();
    }
}
