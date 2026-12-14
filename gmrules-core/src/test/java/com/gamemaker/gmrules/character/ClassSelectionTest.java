package com.gamemaker.gmrules.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.ClassSelection;
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.ContractCapability;
import com.gamemaker.gmrules.contract.GameContract;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for core-owned Character Class eligibility. */
class ClassSelectionTest {

    private static Attribute strength(Game game) {
        Attribute attribute = new Attribute("Strength");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(attribute);
        return attribute;
    }

    private static Game gameWithClasses(Attribute... attributes) {
        Game game = new Game("Class Game", "1.0", "Test");
        for (Attribute attribute : attributes) {
            game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(attribute);
        }
        return game;
    }

    private static CharacterClass fighter(Game game, int requiredStrength) {
        CharacterClass characterClass = new CharacterClass("Fighter");
        if (requiredStrength > 0) {
            characterClass.addRequiredAttributeScore(
                game.getElementRegistry(ElementRegistryKey.ATTRIBUTES)
                    .getAll().get(0).getId(),
                requiredStrength
            );
        }
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(characterClass);
        return characterClass;
    }

    private static Map<String, Integer> scores(String attributeId, int value) {
        Map<String, Integer> values = new LinkedHashMap<>();
        values.put(attributeId, value);
        return values;
    }

    @Test
    void classWithoutRequirementsIsEligible() {
        Game game = gameWithClasses();
        CharacterClass rogue = fighter(game, 0);

        ClassSelection.Result result = ClassSelection.evaluate(rogue, Map.of());

        assertTrue(result.isEligible());
        assertEquals("", result.getReason());
        assertEquals(rogue.getId(), result.getClassId());
        assertEquals("Fighter", result.getName());
    }

    @Test
    void missingAttributeScoreIsRefusedWithReason() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        CharacterClass fighter = fighter(game, 13);

        ClassSelection.Result result = ClassSelection.evaluate(
            fighter,
            scores(strength.getId(), 10)
        );

        assertFalse(result.isEligible());
        assertEquals(ClassSelection.REASON_ATTRIBUTE_MINIMUM, result.getReason());
        assertEquals(strength.getId(), result.getAttributeId());
        assertEquals(13, result.getRequiredScore());
        assertEquals(10, result.getActualScore());
    }

    @Test
    void meetingAttributeScoreIsEligible() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        CharacterClass fighter = fighter(game, 13);

        assertTrue(ClassSelection.evaluate(fighter, scores(strength.getId(), 13)).isEligible());
        assertTrue(ClassSelection.evaluate(fighter, scores(strength.getId(), 16)).isEligible());
    }

    @Test
    void unknownClassIdIsRefused() {
        Game game = gameWithClasses();
        fighter(game, 0);

        ClassSelection.Result result = ClassSelection.select(
            game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).getAllReadOnly(),
            Map.of(),
            "missing-class"
        );

        assertFalse(result.isEligible());
        assertEquals(ClassSelection.REASON_NOT_FOUND, result.getReason());
    }

    @Test
    void onlyEligibleClassesAreOffered() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        fighter(game, 13);
        CharacterClass wizard = new CharacterClass("Wizard");
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(wizard);

        List<ClassSelection.Result> options = game.getClassSelectionOptions(
            scores(strength.getId(), 10)
        );

        assertEquals(1, options.size());
        assertEquals(wizard.getId(), options.get(0).getClassId());
    }

    @Test
    void gameSelectsAClassByIdWithTheSameGate() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        CharacterClass fighter = fighter(game, 13);

        assertTrue(game.selectClass(fighter.getId(), scores(strength.getId(), 14)).isEligible());
        assertFalse(game.selectClass(fighter.getId(), scores(strength.getId(), 9)).isEligible());
    }

    @Test
    void contractReportsClassSelectionCapability() {
        Game withClasses = gameWithClasses();
        fighter(withClasses, 0);
        GameContract supported = withClasses.contract();
        ContractCapability classCapability = supported.capabilities().stream()
            .filter(capability -> capability.id().equals(CapabilityIds.CLASS_SELECTION))
            .findFirst()
            .orElseThrow();
        assertEquals(ContractCapability.Status.SUPPORTED, classCapability.status());

        Game withoutClasses = gameWithClasses();
        ContractCapability missing = withoutClasses.contract().capabilities().stream()
            .filter(capability -> capability.id().equals(CapabilityIds.CLASS_SELECTION))
            .findFirst()
            .orElseThrow();
        assertEquals(ContractCapability.Status.UNSUPPORTED, missing.status());
        assertFalse(missing.reason().isEmpty());
    }

    @Test
    void constructionRefusesAnIneligibleClass() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        CharacterClass fighter = fighter(game, 13);
        GMRCharacter.ConstructionInput input = new GMRCharacter.ConstructionInput()
            .setCharacterName("Refused Hero")
            .setCharacterClassId(fighter.getId())
            .setAttributeScores(scores(strength.getId(), 10));

        GMRCharacter.ConstructionResult result = GMRCharacter.construct(game, input);

        assertFalse(result.isSuccessful());
        assertTrue(result.getDiagnostics().stream().anyMatch(diagnostic ->
            diagnostic.getCode() == GMRCharacter.DiagnosticCode.INVALID_SELECTION
                && diagnostic.getPath().equals("characterClass")
                && diagnostic.getMessage().contains("at least 13")));
    }

    @Test
    void constructionAcceptsAnEligibleClass() {
        Game game = gameWithClasses();
        Attribute strength = strength(game);
        CharacterClass fighter = fighter(game, 13);
        GMRCharacter.ConstructionInput input = new GMRCharacter.ConstructionInput()
            .setCharacterName("Legal Hero")
            .setCharacterClassId(fighter.getId())
            .setAttributeScores(scores(strength.getId(), 15));

        GMRCharacter.ConstructionResult result = GMRCharacter.construct(game, input);

        assertTrue(result.isSuccessful());
        assertEquals(fighter.getId(), result.getCharacter().getCharacterClass().getId());
    }
}
