package com.gamemaker.gmrules.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod.DiceTerm;
import com.gamemaker.gmrules.contract.ContractEvent;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOption;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRejection;
import com.gamemaker.gmrules.contract.DecisionRequest;
import com.gamemaker.gmrules.contract.FinalisationReport;
import com.gamemaker.gmrules.contract.LifecycleState;
import com.gamemaker.gmrules.contract.RollTape;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for the execution-first Attribute generation session. */
class AttributeGenerationSessionTest {

    private static Game gameWithTwoAttributes() {
        return gameWithTwoAttributes(1);
    }

    private static Game gameWithTwoAttributes(int setCount) {
        Game game = new Game("Session Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        game.getAttributeGenerationMethod().setNumberOfSets(setCount);
        return game;
    }

    private static RollTape tape(int... values) {
        List<RollTape.Entry> entries = new java.util.ArrayList<>();
        for (int value : values) {
            entries.add(new RollTape.Entry(20, value));
        }
        return RollTape.replay(entries);
    }

    @Test
    void sessionRollsOneScorePerAttributeFromTheTape() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));

        assertEquals(List.of(10, 12), session.generatedScores());
        assertTrue(session.pendingDecision().isPresent());
        assertEquals(2, session.pendingDecision().get().options().size());
        assertEquals(0, session.revision());
    }

    @Test
    void answeringAssignsScoresAndRaisesRevision() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));

        DecisionOutcome first = session.answer(DecisionAnswer.of("assign-" + firstAttributeId(session), 0, "score-0"));
        assertTrue(first.accepted());
        assertEquals(1, session.revision());
        assertEquals(1, session.assignedValues().size());

        DecisionOutcome second = session.answer(
            DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 1, "score-1"));
        assertTrue(second.accepted());
        assertEquals(2, session.revision());
        assertTrue(session.pendingDecision().isEmpty());
        assertEquals(2, session.assignedValues().size());
        assertTrue(session.assignedValues().containsValue(10));
        assertTrue(session.assignedValues().containsValue(12));
    }

    @Test
    void finaliseSucceedsWhenEveryAttributeHasAScore() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));
        session.answer(DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 0, "score-0"));
        session.answer(DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 1, "score-1"));

        FinalisationReport report = session.finalise();

        assertTrue(report.finalised());
        assertEquals(LifecycleState.FINALISED, session.state());
        assertEquals(LifecycleState.FINALISED, session.finalise().state());
        assertTrue(session.events().events().stream()
            .anyMatch(event -> event.code().equals("SESSION_FINALISED")));
    }

    @Test
    void finaliseBeforeEveryScoreIsAssignedIsBlocked() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));

        FinalisationReport report = session.finalise();

        assertFalse(report.finalised());
        assertEquals(LifecycleState.INVALID, report.state());
        assertEquals(2, report.blockers().size());
        assertEquals("ATTRIBUTE_UNASSIGNED", report.blockers().get(0).getCode());
    }

    @Test
    void staleAnswerIsRefusedAndChangesNothing() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));
        String requestId = session.pendingDecision().orElseThrow().id();
        session.answer(DecisionAnswer.of(requestId, 0, "score-0"));

        DecisionOutcome refused = session.answer(
            DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 0, "score-1"));

        assertFalse(refused.accepted());
        assertEquals(DecisionRejection.Reason.STALE_REVISION,
            refused.rejection().orElseThrow().reason());
        assertEquals(1, session.assignedValues().size());
        assertEquals(1, session.revision());
    }

    @Test
    void finalisedSessionRefusesMoreAnswers() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));
        session.answer(DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 0, "score-0"));
        session.answer(DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 1, "score-1"));
        session.finalise();

        DecisionOutcome refused = session.answer(DecisionAnswer.of("assign-anything", 2, "score-0"));

        assertFalse(refused.accepted());
        assertEquals(DecisionRejection.Reason.UNKNOWN_REQUEST,
            refused.rejection().orElseThrow().reason());
    }

    @Test
    void identicalTapesProduceIdenticalRuns() {
        AttributeGenerationSession first = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));
        AttributeGenerationSession second = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));

        assertEquals(first.generatedScores(), second.generatedScores());
        assertEquals(first.pendingDecision().orElseThrow().optionIds(),
            second.pendingDecision().orElseThrow().optionIds());
    }

    @Test
    void unsupportedGenerationTypeIsRefused() {
        Game game = gameWithTwoAttributes();
        game.getAttributeGenerationMethod().setGenerationType("standard-array");

        assertThrows(IllegalStateException.class, () ->
            AttributeGenerationSession.start(game, tape(10, 12)));
    }

    private static Game pointBuyGame(int basePoints, int minimumSpend) {
        Game game = new Game("Point Buy Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("point-buy");
        game.getAttributeGenerationMethod().setBasePoints(basePoints);
        game.getAttributeGenerationMethod().setBaseAttributeValue(8);
        game.getAttributeGenerationMethod().setMinAttributeValue(8);
        game.getAttributeGenerationMethod().setMaxAttributeValue(12);
        game.getAttributeGenerationMethod().setMinimumPointsToSpend(minimumSpend);
        java.util.Map<Integer, Integer> costs = new java.util.LinkedHashMap<>();
        costs.put(9, 1);
        costs.put(10, 2);
        costs.put(11, 3);
        costs.put(12, 4);
        game.getAttributeGenerationMethod().setPointCosts(costs);
        return game;
    }

    @Test
    void pointBuyUsesTheDeclaredTypeAndAsksForValues() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            pointBuyGame(4, 0), tape());

        assertEquals(AttributeGenerationSession.TYPE_POINT_BUY, session.generationType());
        assertEquals(AttributeGenerationSession.KIND_ASSIGN_VALUE,
            session.pendingDecision().orElseThrow().kind());
        assertEquals(4, session.pointsRemaining());
        assertTrue(session.generatedSets().isEmpty());
        assertTrue(session.pendingDecision().orElseThrow().optionIds().contains("value-8"));
        assertTrue(session.pendingDecision().orElseThrow().optionIds().contains("value-12"));
    }

    @Test
    void pointBuySpendsTheBudgetAndUsesIndexedValues() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            pointBuyGame(4, 0), tape());

        String firstId = session.pendingDecision().orElseThrow().id();
        assertTrue(session.answer(DecisionAnswer.of(firstId, 0, "value-10")).accepted());
        assertEquals(2, session.pointsRemaining());
        assertEquals(2, session.pointsSpent());

        String secondId = session.pendingDecision().orElseThrow().id();
        assertTrue(session.answer(DecisionAnswer.of(secondId, 1, "value-10")).accepted());
        assertEquals(0, session.pointsRemaining());
        assertEquals(4, session.pointsSpent());
        assertTrue(session.finalise().finalised());
        assertEquals(2, session.assignedValues().size());
        assertTrue(session.assignedValues().containsValue(10));
    }

    @Test
    void unaffordableValueIsUnavailableWithReason() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            pointBuyGame(2, 0), tape());
        String firstId = session.pendingDecision().orElseThrow().id();
        session.answer(DecisionAnswer.of(firstId, 0, "value-10"));

        DecisionRequest next = session.pendingDecision().orElseThrow();
        DecisionOption expensive = next.options().stream()
            .filter(option -> option.id().equals("value-12"))
            .findFirst()
            .orElseThrow();
        assertFalse(expensive.available());
        assertTrue(expensive.unavailableReason().contains("4 points"));

        DecisionOutcome refused = session.answer(
            DecisionAnswer.of(next.id(), 1, "value-12"));
        assertFalse(refused.accepted());
        assertEquals(DecisionRejection.Reason.UNAVAILABLE_OPTION,
            refused.rejection().orElseThrow().reason());
        assertEquals(0, session.pointsRemaining());
    }

    @Test
    void finaliseIsBlockedWhenTheMinimumSpendIsNotMet() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            pointBuyGame(4, 3), tape());
        String firstId = session.pendingDecision().orElseThrow().id();
        session.answer(DecisionAnswer.of(firstId, 0, "value-9"));
        String secondId = session.pendingDecision().orElseThrow().id();
        session.answer(DecisionAnswer.of(secondId, 1, "value-9"));

        FinalisationReport report = session.finalise();

        assertFalse(report.finalised());
        assertTrue(report.blockers().stream()
            .anyMatch(blocker -> blocker.getCode().equals("POINTS_UNSPENT")));
    }

    @Test
    void pointBuyNeedsNoDiceAndRepeatsIdentically() {
        RollTape tape = tape();
        AttributeGenerationSession first = AttributeGenerationSession.start(
            pointBuyGame(4, 0), tape);
        AttributeGenerationSession second = AttributeGenerationSession.start(
            pointBuyGame(4, 0), tape);

        assertEquals(first.pendingDecision().orElseThrow().optionIds(),
            second.pendingDecision().orElseThrow().optionIds());
        assertEquals(0, tape.recordedCount());
    }

    @Test
    void eventsRecordTheConversation() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(), tape(10, 12));
        session.answer(DecisionAnswer.of(session.pendingDecision().orElseThrow().id(), 0, "score-0"));

        List<String> codes = session.events().events().stream()
            .map(ContractEvent::code)
            .toList();

        assertTrue(codes.contains("SESSION_STARTED"));
        assertTrue(codes.contains("SCORES_GENERATED"));
        assertTrue(codes.contains("DECISION_ACCEPTED"));
        assertTrue(codes.contains("DECISION_REQUESTED"));
    }

    @Test
    void multiSetRollsEverySetAndAsksWhichToKeep() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(2), tape(10, 12, 8, 14));

        assertEquals(
            List.of(List.of(10, 12), List.of(8, 14)),
            session.generatedSets()
        );
        assertEquals(AttributeGenerationSession.KIND_CHOOSE_SET,
            session.pendingDecision().orElseThrow().kind());
        assertEquals(2, session.pendingDecision().orElseThrow().options().size());
        assertTrue(session.generatedScores().isEmpty());
        assertTrue(session.chosenSetIndex().isEmpty());
    }

    @Test
    void choosingASetUsesItsScoresForPlacement() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(2), tape(10, 12, 8, 14));

        DecisionOutcome chosen = session.answer(
            DecisionAnswer.of("choose-score-set", 0, "set-1"));

        assertTrue(chosen.accepted());
        assertEquals(1, session.revision());
        assertEquals(1, session.chosenSetIndex().orElseThrow());
        assertEquals(List.of(8, 14), session.generatedScores());
        assertEquals(AttributeGenerationSession.KIND_ASSIGN_SCORE,
            session.pendingDecision().orElseThrow().kind());
        assertEquals(List.of("score-0", "score-1"),
            session.pendingDecision().orElseThrow().optionIds());

        session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), 1, "score-0"));
        assertTrue(session.assignedValues().containsValue(8));
    }

    @Test
    void multiSetFinalisationIsBlockedUntilASetIsChosen() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(2), tape(10, 12, 8, 14));

        FinalisationReport report = session.finalise();

        assertFalse(report.finalised());
        assertTrue(report.blockers().stream()
            .anyMatch(blocker -> blocker.getCode().equals("SCORE_SET_UNCHOSEN")));
    }

    @Test
    void multiSetScoresAreNotUsedBeforeTheSetIsChosen() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            gameWithTwoAttributes(2), tape(10, 12, 8, 14));

        DecisionOutcome refused = session.answer(
            DecisionAnswer.of("choose-score-set", 0, "score-0"));

        assertFalse(refused.accepted());
        assertEquals(DecisionRejection.Reason.UNKNOWN_OPTION,
            refused.rejection().orElseThrow().reason());
        assertTrue(session.chosenSetIndex().isEmpty());
    }

    @Test
    void multiSetReplayProducesTheSameSetsAndOptions() {
        AttributeGenerationSession first = AttributeGenerationSession.start(
            gameWithTwoAttributes(3), tape(1, 2, 3, 4, 5, 6));
        AttributeGenerationSession second = AttributeGenerationSession.start(
            gameWithTwoAttributes(3), tape(1, 2, 3, 4, 5, 6));

        assertEquals(first.generatedSets(), second.generatedSets());
        assertEquals(3, second.generatedSets().size());
        assertEquals(first.pendingDecision().orElseThrow().optionIds(),
            second.pendingDecision().orElseThrow().optionIds());
    }

    private static String firstAttributeId(AttributeGenerationSession session) {
        return session.pendingDecision().orElseThrow().ownerElementId();
    }
}
