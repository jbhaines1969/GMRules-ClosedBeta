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
import com.gamemaker.gmrules.contract.RollTape;
import com.gamemaker.gmrules.contract.SessionDocument;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Save and resume tests for the Attribute generation session. */
class SessionPersistenceTest {

    private static Game diceGame() {
        Game game = new Game("Persistence Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        return game;
    }

    private static Game pointBuyGame() {
        Game game = new Game("Point Buy Persistence", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("point-buy");
        game.getAttributeGenerationMethod().setBasePoints(4);
        game.getAttributeGenerationMethod().setBaseAttributeValue(8);
        game.getAttributeGenerationMethod().setMinAttributeValue(8);
        game.getAttributeGenerationMethod().setMaxAttributeValue(12);
        Map<Integer, Integer> costs = new java.util.LinkedHashMap<>();
        costs.put(9, 1);
        costs.put(10, 2);
        costs.put(11, 3);
        costs.put(12, 4);
        game.getAttributeGenerationMethod().setPointCosts(costs);
        return game;
    }

    private static RollTape diceTape(int... values) {
        List<RollTape.Entry> entries = new ArrayList<>();
        for (int value : values) {
            entries.add(new RollTape.Entry(20, value));
        }
        return RollTape.replay(entries);
    }

    private static List<String> codes(AttributeGenerationSession session) {
        return session.events().events().stream()
            .map(ContractEvent::code)
            .toList();
    }

    @Test
    void documentTextRoundTrips() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            diceGame(), diceTape(10, 12));
        session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), 0, "score-0"));

        String text = session.document().toText();
        SessionDocument parsed = SessionDocument.fromText(text);

        assertEquals(session.revision(), parsed.revision());
        assertEquals(session.generatedSets(), parsed.sets());
        assertEquals(session.chosenSetIndex().getAsInt(), parsed.chosenSetIndex());
        assertEquals(session.assignedValues(), parsed.assigned());
        assertEquals(session.ledger().contributions().size(), parsed.ledger().contributions().size());
        assertEquals(session.events().size(), parsed.events().size());
        assertEquals(text, parsed.toText());
    }

    @Test
    void resumedSessionMatchesAnUninterruptedRun() {
        Game game = diceGame();
        AttributeGenerationSession saved = AttributeGenerationSession.start(game, diceTape(10, 12));
        saved.answer(DecisionAnswer.of(
            saved.pendingDecision().orElseThrow().id(), 0, "score-0"));
        String text = saved.document().toText();

        AttributeGenerationSession resumed = AttributeGenerationSession.resume(
            game, diceTape(), SessionDocument.fromText(text));
        AttributeGenerationSession straight = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        straight.answer(DecisionAnswer.of(
            straight.pendingDecision().orElseThrow().id(), 0, "score-0"));

        assertEquals(1, resumed.revision());
        assertEquals(1, resumed.assignedValues().size());
        assertEquals(
            straight.pendingDecision().orElseThrow().id(),
            resumed.pendingDecision().orElseThrow().id()
        );

        for (AttributeGenerationSession session : List.of(resumed, straight)) {
            if (session.pendingDecision().isPresent()) {
                session.answer(DecisionAnswer.of(
                    session.pendingDecision().orElseThrow().id(),
                    session.revision(),
                    "score-1"
                ));
            }
            assertTrue(session.finalise().finalised());
        }

        assertEquals(straight.assignedValues(), resumed.assignedValues());
        assertEquals(straight.revision(), resumed.revision());
        assertEquals(codes(straight), codes(resumed));
        assertEquals(
            straight.ledger().contributions().size(),
            resumed.ledger().contributions().size()
        );
    }

    @Test
    void eventSequenceContinuesAfterResume() {
        Game game = diceGame();
        AttributeGenerationSession saved = AttributeGenerationSession.start(game, diceTape(10, 12));
        saved.answer(DecisionAnswer.of(
            saved.pendingDecision().orElseThrow().id(), 0, "score-0"));
        long lastSequence = saved.events().events()
            .get(saved.events().size() - 1)
            .sequence();

        AttributeGenerationSession resumed = AttributeGenerationSession.resume(
            game, diceTape(), SessionDocument.fromText(saved.document().toText()));
        resumed.answer(DecisionAnswer.of(
            resumed.pendingDecision().orElseThrow().id(), 1, "score-1"));

        long newLast = resumed.events().events()
            .get(resumed.events().size() - 1)
            .sequence();
        assertTrue(newLast > lastSequence);
    }

    @Test
    void pointBuyStateSurvivesResume() {
        Game game = pointBuyGame();
        AttributeGenerationSession saved = AttributeGenerationSession.start(
            game, RollTape.replay(List.of()));
        saved.answer(DecisionAnswer.of(
            saved.pendingDecision().orElseThrow().id(), 0, "value-9"));

        AttributeGenerationSession resumed = AttributeGenerationSession.resume(
            game, RollTape.replay(List.of()),
            SessionDocument.fromText(saved.document().toText()));

        assertEquals(1, resumed.pointsSpent());
        assertEquals(3, resumed.pointsRemaining());
        assertTrue(resumed.answer(DecisionAnswer.of(
            resumed.pendingDecision().orElseThrow().id(), 1, "value-10")).accepted());
        assertEquals(3, resumed.pointsSpent());
        assertTrue(resumed.finalise().finalised());
    }

    @Test
    void anotherGameVersionIsRefused() {
        Game game = diceGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        String text = session.document().toText();

        Game otherVersion = new Game("Persistence Game", "2.0", "Test");
        otherVersion.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        otherVersion.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> AttributeGenerationSession.resume(
                otherVersion, diceTape(), SessionDocument.fromText(text)));
        assertTrue(error.getMessage().contains("belongs to"));
    }

    @Test
    void newerContractVersionIsRefused() {
        Game game = diceGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        String text = session.document().toText()
            .replace("contract|" + com.gamemaker.gmrules.contract.ContractVersion.CURRENT.describe(),
                "contract|9.0");

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> AttributeGenerationSession.resume(
                game, diceTape(), SessionDocument.fromText(text)));
        assertTrue(error.getMessage().contains("contract"));
    }

    @Test
    void finalisedSessionCannotBeSavedAgain() {
        Game game = diceGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), 0, "score-0"));
        session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), 1, "score-1"));
        session.finalise();

        assertThrows(IllegalStateException.class, session::document);
    }
}
