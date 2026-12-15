package com.gamemaker.gmrules.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A granted Skill raised by points must keep its free rank through a .gmrf round-trip. */
class CharacterFileRoundTripTest {

    @TempDir
    Path folder;

    @Test
    void raisedGrantKeepsItsRankAndPointCost() throws IOException {
        Game game = game();
        GMRCharacter hero = hero(game);
        Skill stealth = skill(game, "Stealth");
        assertTrue(game.spendSkillPoint(hero, stealth.getId(), 2).accepted());

        CharacterFile loaded = roundTrip(new CharacterFile(hero));

        assertLoaded(game, loaded.getCharacter());
    }

    @Test
    void draftSaveKeepsItsRankAndPointCost() throws IOException {
        Game game = game();
        CharacterDraft draft = new CharacterDraft();
        draft.setCharacterName("Round Trip Hero");
        draft.setClassId(classId(game));
        draft.setAttributeScores(Map.of(attributeId(game), 14));
        Map<String, Integer> classRanks = new LinkedHashMap<>();
        classRanks.put(skillId(game, "Stealth"), 2);
        draft.setClassSkillRanks(classRanks);

        Path path = new CharacterFileIO().write(game, draft, folder.resolve("hero.gmrf"));

        assertLoaded(game, new CharacterFileIO().readCharacterFile(path).getCharacter());
    }

    private CharacterFile roundTrip(CharacterFile file) throws IOException {
        CharacterFileIO io = new CharacterFileIO();
        Path path = io.write(file, folder.resolve("hero.gmrf"));
        return io.readCharacterFile(path);
    }

    private static void assertLoaded(Game game, GMRCharacter loaded) {
        Skill stealth = skill(game, "Stealth");
        assertEquals(2, loaded.skillRank(stealth));
        assertEquals(GMRCharacter.SKILL_SOURCE_CLASS, loaded.skillSource(stealth));
        assertEquals(1, loaded.grantedRank(stealth));
        assertEquals(1, loaded.paidSkillRanks().get(stealth));
        assertEquals(1, game.skillPointBudget(loaded).spent());
    }

    private static GMRCharacter hero(Game game) {
        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Round Trip Hero")
                .setCharacterClassId(classId(game))
                .setAttributeScores(Map.of(attributeId(game), 14))
        );
        assertTrue(result.isSuccessful(), () -> String.valueOf(result.getDiagnostics()));
        return result.getCharacter();
    }

    private static Game game() {
        Game game = new Game("Round Trip Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Stealth"));
        CharacterClass rogue = new CharacterClass("Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.setStartingSkillPoints(3);
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(rogue);
        return game;
    }

    private static String classId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).getAll().get(0).getId();
    }

    private static String attributeId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).getAll().get(0).getId();
    }

    private static String skillId(Game game, String name) {
        return skill(game, name).getId();
    }

    private static Skill skill(Game game, String name) {
        return game.getElementRegistry(ElementRegistryKey.SKILLS).getAll().stream()
            .filter(skill -> skill.getName().equals(name))
            .findFirst()
            .orElseThrow();
    }
}
