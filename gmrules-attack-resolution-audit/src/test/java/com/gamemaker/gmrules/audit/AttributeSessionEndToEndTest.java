package com.gamemaker.gmrules.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod.DiceTerm;
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRequest;
import com.gamemaker.gmrules.contract.FinalisationReport;
import com.gamemaker.gmrules.contract.GameContract;
import com.gamemaker.gmrules.contract.RollTape;
import com.gamemaker.gmrules.contract.SessionDocument;
import com.gamemaker.gmrules.session.AttributeGenerationSession;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * End-to-end consumer test for Attribute generation.
 *
 * <p>The consumer checks the contract, starts a session, answers what core asks,
 * finalises, and replays the recorded rolls. It computes no score and chooses no
 * rule.</p>
 */
class AttributeSessionEndToEndTest {

    @Test
    void consumerSavesAndResumesMidSession() {
        Game game = new Game("Resume Audit Game", "1.0", "Audit");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        assertTrue(game.contract().supports(CapabilityIds.SESSION_PERSISTENCE));

        RollTape tape = RollTape.replay(List.of(
            new RollTape.Entry(20, 10),
            new RollTape.Entry(20, 12)
        ));
        AttributeGenerationSession session = AttributeGenerationSession.start(game, tape);
        DecisionRequest first = session.pendingDecision().orElseThrow();
        assertTrue(session.answer(new DecisionAnswer(
            first.id(), List.of("score-0"), java.util.Map.of(), 0)).accepted());

        String saved = session.document().toText();

        AttributeGenerationSession resumed = AttributeGenerationSession.resume(
            game,
            RollTape.replay(List.of()),
            SessionDocument.fromText(saved)
        );

        assertEquals(session.assignedValues(), resumed.assignedValues());
        assertEquals(session.revision(), resumed.revision());
        while (resumed.pendingDecision().isPresent()) {
            DecisionRequest request = resumed.pendingDecision().orElseThrow();
            assertTrue(resumed.answer(new DecisionAnswer(
                request.id(),
                List.of(request.options().get(0).id()),
                java.util.Map.of(),
                resumed.revision()
            )).accepted());
        }
        assertTrue(resumed.finalise().finalised());
    }

    @Test
    void consumerSpendsAPointBudgetThroughDecisionsOnly() {
        Game game = new Game("Point Buy Audit Game", "1.0", "Audit");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("point-buy");
        game.getAttributeGenerationMethod().setBasePoints(4);
        game.getAttributeGenerationMethod().setBaseAttributeValue(8);
        game.getAttributeGenerationMethod().setMinAttributeValue(8);
        game.getAttributeGenerationMethod().setMaxAttributeValue(12);
        java.util.Map<Integer, Integer> costs = new java.util.LinkedHashMap<>();
        costs.put(9, 1);
        costs.put(10, 2);
        costs.put(11, 3);
        costs.put(12, 4);
        game.getAttributeGenerationMethod().setPointCosts(costs);

        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, RollTape.replay(List.of()));
        assertEquals(AttributeGenerationSession.TYPE_POINT_BUY, session.generationType());

        while (session.pendingDecision().isPresent()) {
            DecisionRequest request = session.pendingDecision().orElseThrow();
            DecisionOutcome outcome = session.answer(new DecisionAnswer(
                request.id(),
                List.of("value-10"),
                java.util.Map.of(),
                session.revision()
            ));
            assertTrue(outcome.accepted(), "answer was refused: " + outcome.rejection());
        }

        FinalisationReport report = session.finalise();

        assertTrue(report.finalised());
        assertEquals(4, session.pointsSpent());
        assertEquals(0, session.pointsRemaining());
        assertEquals(2, session.assignedValues().size());
        assertTrue(session.generatedSets().isEmpty());
        assertTrue(session.ledger().contributions().stream()
            .allMatch(contribution -> contribution.sourceDecisionId().startsWith("choose-")));
    }

    @Test
    void consumerKeepsOneOfSeveralRolledSets() {
        Game game = new Game("Multi Set Game", "1.0", "Audit");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        game.getAttributeGenerationMethod().setNumberOfSets(2);

        RollTape tape = RollTape.replay(List.of(
            new RollTape.Entry(20, 10),
            new RollTape.Entry(20, 12),
            new RollTape.Entry(20, 8),
            new RollTape.Entry(20, 14)
        ));
        AttributeGenerationSession session = AttributeGenerationSession.start(game, tape);

        assertEquals(2, session.generatedSets().size());
        DecisionRequest first = session.pendingDecision().orElseThrow();
        assertEquals(AttributeGenerationSession.KIND_CHOOSE_SET, first.kind());

        assertTrue(session.answer(new DecisionAnswer(
            first.id(),
            List.of("set-1"),
            java.util.Map.of(),
            session.revision()
        )).accepted());

        assertEquals(List.of(8, 14), session.generatedScores());
        while (session.pendingDecision().isPresent()) {
            DecisionRequest request = session.pendingDecision().orElseThrow();
            assertTrue(session.answer(new DecisionAnswer(
                request.id(),
                List.of(request.options().get(0).id()),
                java.util.Map.of(),
                session.revision()
            )).accepted());
        }
        assertTrue(session.finalise().finalised());
        assertTrue(session.assignedValues().containsValue(8));
    }

    @Test
    void consumerGeneratesAttributesThroughDecisionsOnly() {
        Game game = new Game("Session Audit Game", "1.0", "Audit");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));

        GameContract contract = game.contract();
        assertTrue(contract.supports(CapabilityIds.ATTRIBUTE_GENERATION));
        assertTrue(contract.supports(CapabilityIds.RANDOM_REPLAY));

        RollTape recorder = RollTape.recording(sides -> sides);
        AttributeGenerationSession session = AttributeGenerationSession.start(game, recorder);

        List<RollTape.Entry> recorded = recorder.entries();
        assertEquals(2, recorded.size());

        // Core asks one decision per Attribute. The consumer answers with a score id.
        while (session.pendingDecision().isPresent()) {
            DecisionRequest request = session.pendingDecision().orElseThrow();
            DecisionOutcome outcome = session.answer(new DecisionAnswer(
                request.id(),
                List.of(request.options().get(0).id()),
                java.util.Map.of(),
                session.revision()
            ));
            assertTrue(outcome.accepted(), "answer was refused: " + outcome.rejection());
        }

        FinalisationReport report = session.finalise();

        assertTrue(report.finalised());
        assertEquals(2, session.assignedValues().size());
        assertTrue(session.ledger().contributions().stream()
            .allMatch(contribution -> contribution.sourceDecisionId().startsWith("assign-")));
        assertTrue(session.events().events().stream()
            .anyMatch(event -> event.code().equals("SESSION_FINALISED")));

        // The same tape replays the same scores.
        AttributeGenerationSession replayed = AttributeGenerationSession.start(
            game, RollTape.replay(recorded));
        assertEquals(session.generatedScores(), replayed.generatedScores());
    }
}
