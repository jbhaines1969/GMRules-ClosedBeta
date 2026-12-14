package com.gamemaker.gmrules.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod.DiceTerm;
import com.gamemaker.gmrules.contract.ContractVersion;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.GenerationReceipt;
import com.gamemaker.gmrules.contract.LifecycleState;
import com.gamemaker.gmrules.contract.RollTape;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for the generation receipt issued by a finalised Attribute session. */
class GenerationReceiptTest {

    private static Game diceGame(int setCount) {
        Game game = new Game("Receipt Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        game.getAttributeGenerationMethod().setNumberOfSets(setCount);
        return game;
    }

    private static Game pointBuyGame() {
        Game game = new Game("Receipt Point Buy", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("point-buy");
        game.getAttributeGenerationMethod().setBasePoints(4);
        game.getAttributeGenerationMethod().setBaseAttributeValue(8);
        game.getAttributeGenerationMethod().setMinAttributeValue(8);
        game.getAttributeGenerationMethod().setMaxAttributeValue(12);
        Map<Integer, Integer> costs = new LinkedHashMap<>();
        costs.put(9, 1);
        costs.put(10, 2);
        costs.put(11, 3);
        costs.put(12, 4);
        game.getAttributeGenerationMethod().setPointCosts(costs);
        return game;
    }

    private static RollTape tape(int... values) {
        List<RollTape.Entry> entries = new ArrayList<>();
        for (int value : values) {
            entries.add(new RollTape.Entry(20, value));
        }
        return RollTape.replay(entries);
    }

    private static AttributeGenerationSession finalisedDiceSession() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            diceGame(2), tape(10, 12, 14, 16));
        assertTrue(session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), session.revision(), "set-1")).accepted());
        assertTrue(session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), session.revision(), "score-0")).accepted());
        assertTrue(session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), session.revision(), "score-1")).accepted());
        assertTrue(session.finalise().finalised());
        return session;
    }

    @Test
    void openSessionCannotIssueAReceipt() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            diceGame(1), tape(10, 12));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            session::receipt);

        assertTrue(error.getMessage().contains("OPEN"));
    }

    @Test
    void blockedFinalisationCannotIssueAReceipt() {
        AttributeGenerationSession session = AttributeGenerationSession.start(
            diceGame(1), tape(10, 12));
        assertFalse(session.finalise().finalised());
        assertEquals(LifecycleState.INVALID, session.state());

        IllegalStateException error = assertThrows(IllegalStateException.class,
            session::receipt);

        assertTrue(error.getMessage().contains("INVALID"));
    }

    @Test
    void diceReceiptRecordsRolledSetsChosenSetValuesAndLedger() {
        AttributeGenerationSession session = finalisedDiceSession();

        GenerationReceipt receipt = session.receipt();

        assertEquals(GenerationReceipt.FORMAT_VERSION, receipt.formatVersion());
        assertEquals(ContractVersion.CURRENT, receipt.contractVersion());
        assertEquals(session.generationType(), receipt.generationType());
        assertEquals(List.of(List.of(10, 12), List.of(14, 16)), receipt.rolledSets());
        assertEquals(1, receipt.chosenSetIndex());
        assertEquals(session.assignedValues(), receipt.finalValues());
        assertEquals(2, receipt.finalValues().size());
        assertFalse(receipt.rules().gameId().isEmpty());
        assertEquals("1.0", receipt.rules().gameVersion());
        assertEquals(0, receipt.pointsSpent());
        assertEquals(0, receipt.pointsRemaining());
        assertEquals(session.revision(), receipt.revision());
        assertEquals(session.ledger().contributions(), receipt.ledger().contributions());
        assertEquals(3, receipt.ledger().contributions().size());
    }

    @Test
    void pointBuyReceiptRecordsSpendAndValues() {
        Game game = pointBuyGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, RollTape.replay(List.of()));
        assertTrue(session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), session.revision(), "value-9")).accepted());
        assertTrue(session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), session.revision(), "value-9")).accepted());
        assertTrue(session.finalise().finalised());

        GenerationReceipt receipt = session.receipt();

        assertEquals(AttributeGenerationSession.TYPE_POINT_BUY, receipt.generationType());
        assertTrue(receipt.rolledSets().isEmpty());
        assertEquals(-1, receipt.chosenSetIndex());
        assertEquals(2, receipt.pointsSpent());
        assertEquals(2, receipt.pointsRemaining());
        assertEquals(session.assignedValues(), receipt.finalValues());
        assertEquals(2, receipt.finalValues().size());
    }

    @Test
    void receiptTextRoundTrips() {
        GenerationReceipt receipt = finalisedDiceSession().receipt();

        GenerationReceipt parsed = GenerationReceipt.fromText(receipt.toText());

        assertEquals(receipt.formatVersion(), parsed.formatVersion());
        assertEquals(receipt.contractVersion(), parsed.contractVersion());
        assertEquals(receipt.rules().gameId(), parsed.rules().gameId());
        assertEquals(receipt.rules().gameVersion(), parsed.rules().gameVersion());
        assertEquals(receipt.generationType(), parsed.generationType());
        assertEquals(receipt.rolledSets(), parsed.rolledSets());
        assertEquals(receipt.chosenSetIndex(), parsed.chosenSetIndex());
        assertEquals(receipt.finalValues(), parsed.finalValues());
        assertEquals(receipt.pointsSpent(), parsed.pointsSpent());
        assertEquals(receipt.pointsRemaining(), parsed.pointsRemaining());
        assertEquals(receipt.revision(), parsed.revision());
        assertEquals(receipt.ledger().contributions(), parsed.ledger().contributions());
    }
}
