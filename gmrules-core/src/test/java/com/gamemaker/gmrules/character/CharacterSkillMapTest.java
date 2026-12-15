package com.gamemaker.gmrules.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Race;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for the one authoritative Skill map on a character. */
class CharacterSkillMapTest {

    private static Game game() {
        Game game = new Game("Skill Map Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Stealth"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Athletics"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Perception"));
        return game;
    }

    private static String attributeId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).getAll().get(0).getId();
    }

    private static String skillId(Game game, String name) {
        return game.getElementRegistry(ElementRegistryKey.SKILLS).getAll().stream()
            .filter(skill -> skill.getName().equals(name))
            .map(Skill::getId)
            .findFirst()
            .orElseThrow();
    }

    private static Skill skill(Game game, String name) {
        return game.getElementRegistry(ElementRegistryKey.SKILLS).getById(skillId(game, name));
    }

    private static CharacterClass characterClass(Game game, String name) {
        CharacterClass characterClass = new CharacterClass(name);
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(characterClass);
        return characterClass;
    }

    @Test
    void oneSkillKeepsTheHighestRankAndItsSource() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.setStartingSkillPoints(2);
        Map<String, Integer> classRanks = new LinkedHashMap<>();
        classRanks.put(skillId(game, "Stealth"), 1);
        Map<String, Integer> selectedRanks = new LinkedHashMap<>();
        selectedRanks.put(skillId(game, "Stealth"), 2);

        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Map Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
                .setClassSkillRanks(classRanks)
                .setSelectedSkillRanks(selectedRanks)
        );

        assertTrue(result.isSuccessful());
        GMRCharacter hero = result.getCharacter();
        assertEquals(1, hero.getSkills().size());
        assertEquals(2, hero.skillRank(skill(game, "Stealth")));
        assertEquals(GMRCharacter.SKILL_SOURCE_CLASS,
            hero.skillSource(skill(game, "Stealth")));
        assertTrue(hero.getSelectedSkills().isEmpty());
        assertEquals(2, hero.getClassSkills().get(skill(game, "Stealth")));
        assertEquals(1, hero.paidSkillRanks().get(skill(game, "Stealth")));
    }

    @Test
    void rankZeroIsNotPossession() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.setStartingSkillPoints(1);
        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Map Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();

        assertFalse(game.spendSkillPoint(hero, skillId(game, "Stealth"), 0).accepted());
        assertEquals(1, hero.skillRank(skill(game, "Stealth")));

        assertTrue(game.spendSkillPoint(hero, skillId(game, "Athletics"), 1).accepted());
        assertTrue(game.spendSkillPoint(hero, skillId(game, "Athletics"), 0).accepted());

        assertFalse(hero.getSkills().containsKey(skill(game, "Athletics")));
        assertEquals("", hero.skillSource(skill(game, "Athletics")));
    }

    @Test
    void classChangeStartsTheSkillPlanFresh() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.setStartingSkillPoints(2);
        CharacterClass fighter = characterClass(game, "Fighter");
        fighter.<String>getArray("classSkills").add(skillId(game, "Perception"));
        fighter.setStartingSkillPoints(2);
        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Map Hero")
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();
        game.setCharacterClass(hero, rogue.getId());
        assertTrue(game.spendSkillPoint(hero, skillId(game, "Athletics"), 1).accepted());

        game.setCharacterClass(hero, fighter.getId());

        assertFalse(hero.getSkills().containsKey(skill(game, "Stealth")));
        assertFalse(hero.getSkills().containsKey(skill(game, "Athletics")));
        assertEquals(1, hero.skillRank(skill(game, "Perception")));
        assertEquals(GMRCharacter.SKILL_SOURCE_CLASS,
            hero.skillSource(skill(game, "Perception")));
        assertEquals(0, game.skillPointBudget(hero).spent());
        assertEquals(2, game.skillPointBudget(hero).remaining());
    }

    @Test
    void raceGrantsStartAtRankOneWithoutConsumerInput() {
        Game game = game();
        Race race = new Race("Elf");
        race.<String>getArray("racialSkills").add(skillId(game, "Perception"));
        game.getElementRegistry(ElementRegistryKey.RACES).add(race);

        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Race Hero")
                .setRaceId(race.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();

        assertEquals(1, hero.skillRank(skill(game, "Perception")));
        assertEquals(GMRCharacter.SKILL_SOURCE_RACIAL,
            hero.skillSource(skill(game, "Perception")));
        assertEquals(0, game.skillPointBudget(hero).spent());
    }

    @Test
    void classGrantsStartAtRankOneBeforeSpends() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));

        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Class Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();

        assertEquals(1, hero.skillRank(skill(game, "Stealth")));
        assertEquals(GMRCharacter.SKILL_SOURCE_CLASS,
            hero.skillSource(skill(game, "Stealth")));
        assertEquals(0, game.skillPointBudget(hero).spent());
        assertEquals(1, hero.grantedRank(skill(game, "Stealth")));
    }

    @Test
    void unrankedGrantsAreKnownWithoutPoints() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        Race race = new Race("Elf");
        race.<String>getArray("racialSkills").add(skillId(game, "Perception"));
        game.getElementRegistry(ElementRegistryKey.RACES).add(race);

        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Unranked Hero")
                .setCharacterClassId(rogue.getId())
                .setRaceId(race.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();

        assertEquals(1, hero.skillRank(skill(game, "Stealth")));
        assertEquals(1, hero.skillRank(skill(game, "Perception")));
        assertEquals(1, hero.grantedRank(skill(game, "Stealth")));
        assertEquals(1, hero.grantedRank(skill(game, "Perception")));
        assertEquals(0, game.skillPointBudget(hero).spent());
        assertTrue(hero.getSkills().size() == 2);
    }

    @Test
    void setSkillsRefusesALowerRank() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.setStartingSkillPoints(2);
        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Map Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();
        game.setSkills(hero, GMRCharacter.SKILL_SOURCE_CLASS,
            Map.of(skill(game, "Stealth"), 2));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> game.setSkills(hero, GMRCharacter.SKILL_SOURCE_CLASS,
                Map.of(skill(game, "Stealth"), 1)));

        assertTrue(error.getMessage().contains("rank 2"));
        assertEquals(2, hero.skillRank(skill(game, "Stealth")));
    }

    @Test
    void setSkillsRefusesARankAboveTheCap() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        GMRCharacter hero = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Map Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(Map.of(attributeId(game), 12))
        ).getCharacter();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> game.setSkills(hero, GMRCharacter.SKILL_SOURCE_CLASS,
                Map.of(skill(game, "Stealth"), 2)));

        assertTrue(error.getMessage().contains("rank 1"));
        assertEquals(0, hero.skillRank(skill(game, "Stealth")));
    }
}
