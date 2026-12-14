package com.gamemaker.gmrules.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameIO;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod.DiceTerm;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.RollTape;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Rules revision checks when a character or session is loaded against a Game. */
class RulesRevisionLoadTest {

    @TempDir
    Path tempDir;

    private static Game diceGame() {
        Game game = new Game("Revision Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Dexterity"));
        game.getAttributeGenerationMethod().setGenerationType("dice");
        game.getAttributeGenerationMethod().setDiceTerms(List.of(new DiceTerm(1, 20)));
        return game;
    }

    private static RollTape diceTape(int... values) {
        List<RollTape.Entry> entries = new ArrayList<>();
        for (int value : values) {
            entries.add(new RollTape.Entry(20, value));
        }
        return RollTape.replay(entries);
    }

    private static GMRCharacter characterFor(Game game) {
        GMRCharacter.ConstructionResult result = GMRCharacter.construct(
            game, new GMRCharacter.ConstructionInput().setCharacterName("Revision Hero"));
        assertTrue(result.isSuccessful());
        return result.getCharacter();
    }

    @Test
    void matchingCharacterIsAccepted() {
        Game game = diceGame();
        GMRCharacter character = characterFor(game);

        assertEquals("", GameIO.characterRefusalReason(character, game));
    }

    @Test
    void characterFromAnotherGameVersionIsRefused() {
        Game game = diceGame();
        GMRCharacter character = characterFor(game);
        game.setVersion("2.0");

        String reason = GameIO.characterRefusalReason(character, game);

        assertFalse(reason.isEmpty());
        assertTrue(reason.contains("belongs to"));
        assertTrue(reason.contains("1.0"));
        assertTrue(reason.contains("2.0"));
        assertTrue(reason.contains("Revision Game"));
    }

    @Test
    void characterFromAnotherGameIsRefused() {
        Game game = diceGame();
        GMRCharacter character = characterFor(game);
        Game otherGame = new Game("Other Game", "1.0", "Test");

        String reason = GameIO.characterRefusalReason(character, otherGame);

        assertFalse(reason.isEmpty());
        assertTrue(reason.contains("belongs to"));
        assertTrue(reason.contains("Other Game"));
    }

    @Test
    void characterWithoutSourceRevisionIsRefused() {
        Game game = diceGame();

        String reason = GameIO.characterRefusalReason(new GMRCharacter(), game);

        assertFalse(reason.isEmpty());
        assertTrue(reason.contains("no source rules revision"));
    }

    @Test
    void savedSessionLoadsThroughGameIoOnMatchingGame() throws IOException {
        Game game = diceGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        session.answer(DecisionAnswer.of(
            session.pendingDecision().orElseThrow().id(), 0, "score-0"));
        Path file = tempDir.resolve("session.gmrs");
        Files.writeString(file, session.document().toText(), StandardCharsets.UTF_8);

        assertEquals("", GameIO.sessionRefusalReason(session.document(), game));
        AttributeGenerationSession loaded = GameIO.readSession(
            file, game, diceTape(10, 12));

        assertEquals(session.assignedValues(), loaded.assignedValues());
        assertEquals(session.revision(), loaded.revision());
        assertEquals(session.ledger().contributions(), loaded.ledger().contributions());
    }

    @Test
    void savedSessionFileFromAnotherGameVersionIsRefused() throws IOException {
        Game game = diceGame();
        AttributeGenerationSession session = AttributeGenerationSession.start(
            game, diceTape(10, 12));
        Path file = tempDir.resolve("session.gmrs");
        Files.writeString(file, session.document().toText(), StandardCharsets.UTF_8);
        game.setVersion("2.0");

        com.gamemaker.gmrules.contract.SessionDocument savedDocument =
            com.gamemaker.gmrules.contract.SessionDocument.fromText(
                Files.readString(file, StandardCharsets.UTF_8));
        String reason = GameIO.sessionRefusalReason(savedDocument, game);
        assertFalse(reason.isEmpty());
        assertTrue(reason.contains("belongs to"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> GameIO.readSession(file, game, diceTape(10, 12)));

        assertTrue(error.getMessage().contains("belongs to"));
        assertTrue(error.getMessage().contains("1.0"));
        assertTrue(error.getMessage().contains("2.0"));
    }
}
