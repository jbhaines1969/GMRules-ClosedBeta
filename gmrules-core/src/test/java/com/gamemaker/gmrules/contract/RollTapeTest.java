package com.gamemaker.gmrules.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for deterministic, recorded randomness. */
class RollTapeTest {

    @Test
    void replayReturnsRecordedValuesInOrder() {
        RollTape tape = RollTape.replay(List.of(
            new RollTape.Entry(20, 17),
            new RollTape.Entry(6, 3),
            new RollTape.Entry(20, 4)
        ));

        assertEquals(17, tape.roll(20));
        assertEquals(3, tape.roll(6));
        assertEquals(4, tape.roll(20));
        assertTrue(tape.replayConsumed());
    }

    @Test
    void replayWithDifferentDieIsRefused() {
        RollTape tape = RollTape.replay(List.of(new RollTape.Entry(20, 17)));

        assertThrows(IllegalStateException.class, () -> tape.roll(8));
    }

    @Test
    void exhaustedReplayDoesNotInventAValue() {
        RollTape tape = RollTape.replay(List.of(new RollTape.Entry(6, 2)));

        assertEquals(2, tape.roll(6));
        assertThrows(IllegalStateException.class, () -> tape.roll(6));
        assertEquals(0, tape.remainingCount());
    }

    @Test
    void recordingTapeKeepsEveryRollAndReplaysExactly() {
        RollTape recorder = RollTape.recording(sides -> sides);
        assertEquals(20, recorder.roll(20));
        assertEquals(6, recorder.roll(6));
        assertEquals(2, recorder.recordedCount());

        RollTape replay = RollTape.replay(recorder.entries());
        assertEquals(20, replay.roll(20));
        assertEquals(6, replay.roll(6));
        assertEquals(recorder.entries(), replay.entries());
    }

    @Test
    void entryRejectsImpossibleValues() {
        assertThrows(IllegalArgumentException.class, () -> new RollTape.Entry(6, 7));
        assertThrows(IllegalArgumentException.class, () -> new RollTape.Entry(6, 0));
        assertThrows(IllegalArgumentException.class, () -> new RollTape.Entry(0, 0));
    }

    @Test
    void entriesAreImmutable() {
        RollTape tape = RollTape.replay(List.of(new RollTape.Entry(6, 1)));
        assertThrows(UnsupportedOperationException.class, () ->
            tape.entries().add(new RollTape.Entry(6, 2)));
        assertFalse(tape.replayConsumed());
    }
}
