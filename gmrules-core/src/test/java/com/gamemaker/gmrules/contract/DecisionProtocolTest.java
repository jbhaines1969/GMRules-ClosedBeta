package com.gamemaker.gmrules.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.GameDiagnostic;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Tests for the decision, revision, diagnostic, and event contract types. */
class DecisionProtocolTest {

    private static DecisionRequest sampleRequest() {
        return new DecisionRequest(
            "decision-1",
            "choose-one",
            "Choose a skill.",
            "race-1",
            1,
            1,
            List.of(
                DecisionOption.of("skill-a", "Skill A"),
                DecisionOption.unavailable("skill-b", "Skill B", "Already granted.")
            ),
            4
        );
    }

    @Test
    void requestRejectsDuplicateOptions() {
        assertThrows(IllegalArgumentException.class, () -> new DecisionRequest(
            "d", "choose-one", "", "", 1, 1,
            List.of(DecisionOption.of("a", "A"), DecisionOption.of("a", "A again")),
            0
        ));
    }

    @Test
    void requestRejectsImpossibleBounds() {
        assertThrows(IllegalArgumentException.class, () -> new DecisionRequest(
            "d", "choose-one", "", "", 2, 1,
            List.of(DecisionOption.of("a", "A")),
            0
        ));
        assertThrows(IllegalArgumentException.class, () -> new DecisionRequest(
            "d", "choose-one", "", "", 0, 3,
            List.of(DecisionOption.of("a", "A")),
            0
        ));
    }

    @Test
    void legalAnswerPassesValidation() {
        Optional<DecisionRejection> rejection = DecisionAnswer
            .of("decision-1", 4, "skill-a")
            .validateAgainst(sampleRequest(), 4);

        assertTrue(rejection.isEmpty());
    }

    @Test
    void answerForAnotherRequestIsRefused() {
        DecisionRejection rejection = DecisionAnswer
            .of("decision-9", 4, "skill-a")
            .validateAgainst(sampleRequest(), 4)
            .orElseThrow();

        assertEquals(DecisionRejection.Reason.UNKNOWN_REQUEST, rejection.reason());
        assertEquals(4, rejection.currentRevision());
    }

    @Test
    void staleAnswerIsRefused() {
        DecisionRejection rejection = DecisionAnswer
            .of("decision-1", 3, "skill-a")
            .validateAgainst(sampleRequest(), 4)
            .orElseThrow();

        assertEquals(DecisionRejection.Reason.STALE_REVISION, rejection.reason());
        assertTrue(rejection.message().contains("3"));
    }

    @Test
    void duplicateSelectionIsRefused() {
        DecisionAnswer answer = DecisionAnswer
            .of("decision-1", 4, "skill-a", "skill-a");

        assertEquals(
            DecisionRejection.Reason.DUPLICATE_SELECTION,
            answer.validateAgainst(sampleRequest(), 4).orElseThrow().reason()
        );
    }

    @Test
    void unknownOptionIsRefused() {
        assertEquals(
            DecisionRejection.Reason.UNKNOWN_OPTION,
            DecisionAnswer.of("decision-1", 4, "skill-z")
                .validateAgainst(sampleRequest(), 4)
                .orElseThrow()
                .reason()
        );
    }

    @Test
    void unavailableOptionIsRefusedWithReason() {
        DecisionRejection rejection = DecisionAnswer
            .of("decision-1", 4, "skill-b")
            .validateAgainst(sampleRequest(), 4)
            .orElseThrow();

        assertEquals(DecisionRejection.Reason.UNAVAILABLE_OPTION, rejection.reason());
        assertTrue(rejection.message().contains("Already granted."));
    }

    @Test
    void selectionCountIsEnforced() {
        assertEquals(
            DecisionRejection.Reason.SELECTION_COUNT,
            DecisionAnswer.of("decision-1", 4)
                .validateAgainst(sampleRequest(), 4)
                .orElseThrow()
                .reason()
        );
        DecisionRequest twoOpenOneAllowed = new DecisionRequest(
            "decision-1",
            "choose-one",
            "",
            "",
            1,
            1,
            List.of(DecisionOption.of("skill-a", "A"), DecisionOption.of("skill-c", "C")),
            4
        );
        assertEquals(
            DecisionRejection.Reason.SELECTION_COUNT,
            DecisionAnswer.of("decision-1", 4, "skill-a", "skill-c")
                .validateAgainst(twoOpenOneAllowed, 4)
                .orElseThrow()
                .reason()
        );
    }

    @Test
    void outcomesCarryRevisionAndOutstandingRequests() {
        DecisionOutcome accepted = DecisionOutcome.accepted(5, List.of(sampleRequest()));
        assertTrue(accepted.accepted());
        assertEquals(5, accepted.revision());
        assertFalse(accepted.complete());

        DecisionOutcome complete = DecisionOutcome.accepted(6, List.of());
        assertTrue(complete.complete());

        DecisionOutcome refused = DecisionOutcome.refused(4, DecisionRejection.of(
            DecisionRejection.Reason.STALE_REVISION,
            "Old revision.",
            4
        ));
        assertFalse(refused.accepted());
        assertTrue(refused.rejection().isPresent());
    }

    @Test
    void acceptedOutcomeCannotCarryRejection() {
        assertThrows(IllegalArgumentException.class, () -> new DecisionOutcome(
            true, 1, List.of(),
            Optional.of(DecisionRejection.of(DecisionRejection.Reason.UNKNOWN_REQUEST, "x", 1))
        ));
    }

    @Test
    void eventLogAssignsIncreasingSequencesAndStaysImmutable() {
        ContractEventLog log = ContractEventLog.EMPTY
            .append(1, ContractEvent.Kind.LIFECYCLE, "SESSION_STARTED", "", "Started.")
            .append(2, ContractEvent.Kind.DECISION, "DECISION_REQUESTED", "decision-1", "");

        assertEquals(2, log.size());
        assertEquals(List.of(1L, 2L), log.events().stream().map(ContractEvent::sequence).toList());
        assertEquals(3, log.nextSequence());
        assertThrows(IllegalArgumentException.class, () -> log.append(
            new ContractEvent(9, 2, ContractEvent.Kind.VALUE, "X", "", "")
        ));
        assertEquals(2, log.size());
    }

    @Test
    void eventSequenceStartsAtOne() {
        assertThrows(IllegalArgumentException.class, () -> new ContractEvent(
            0, 0, ContractEvent.Kind.VALUE, "X", "", ""
        ));
    }

    @Test
    void finalisationReportSeparatesValidAndBlockedResults() {
        assertTrue(FinalisationReport.finalised(7).finalised());
        assertEquals(
            LifecycleState.FINALISED,
            FinalisationReport.finalised(7).state()
        );

        FinalisationReport blocked = FinalisationReport.blocked(
            7,
            List.of(new GameDiagnostic(
                "CHARACTER_INCOMPLETE",
                GameDiagnostic.Severity.ERROR,
                "Two Skills are unassigned."
            )),
            ""
        );
        assertEquals(LifecycleState.INVALID, blocked.state());
        assertEquals(1, blocked.blockers().size());
        assertThrows(IllegalArgumentException.class, () ->
            FinalisationReport.blocked(7, List.of(), ""));
    }

    @Test
    void optionAndAnswerCollectionsAreImmutable() {
        DecisionAnswer answer = new DecisionAnswer(
            "decision-1",
            List.of("skill-a"),
            Map.of("rank", 1),
            4
        );
        assertThrows(UnsupportedOperationException.class, () -> answer.selections().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> answer.numbers().put("y", 2));
    }

    @Test
    void minorVersionAdditionStillServesOlderConsumer() {
        assertTrue(new ContractVersion(1, 1).serves(new ContractVersion(1, 0)));
        assertFalse(new ContractVersion(1, 1).serves(new ContractVersion(1, 2)));
    }
}
