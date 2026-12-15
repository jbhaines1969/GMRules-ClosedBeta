package com.gamemaker.gmrules.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.ClassGrants;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for core-applied Class grants and recalculation on a Class change. */
class ClassGrantsTest {

    private static Game game() {
        Game game = new Game("Grants Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Stealth"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Athletics"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Perception"));
        return game;
    }


    private static String skillId(Game game, String name) {
        return game.getElementRegistry(ElementRegistryKey.SKILLS).getAll().stream()
            .filter(skill -> skill.getName().equals(name))
            .map(Skill::getId)
            .findFirst()
            .orElseThrow();
    }

    private static String strengthId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).getAll().get(0).getId();
    }

    private static CharacterClass characterClass(Game game, String name) {
        CharacterClass characterClass = new CharacterClass(name);
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(characterClass);
        return characterClass;
    }

    private static Map<String, Integer> scores(String attributeId, int value) {
        Map<String, Integer> values = new LinkedHashMap<>();
        values.put(attributeId, value);
        return values;
    }

    private static GMRCharacter character(Game game) {
        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Grant Hero")
                .setAttributeScores(scores(strengthId(game), 14))
        );
        assertTrue(result.isSuccessful());
        return result.getCharacter();
    }

    private static boolean grantsSkill(GMRCharacter character, String skillId) {
        return character.getSkills().keySet().stream()
            .anyMatch(skill -> skill.getId().equals(skillId));
    }

    @Test
    void applyClassAddsClassAndAutomaticSkills() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.<String>getArray("classSkills").add(skillId(game, "Athletics"));
        rogue.<String>getArray("automaticSkills").add(skillId(game, "Perception"));
        GMRCharacter hero = character(game);

        game.setCharacterClass(hero, rogue.getId());

        assertEquals(3, hero.getClassSkills().size());
        assertTrue(grantsSkill(hero, skillId(game, "Stealth")));
        assertTrue(grantsSkill(hero, skillId(game, "Athletics")));
        assertTrue(grantsSkill(hero, skillId(game, "Perception")));
        assertTrue(hero.getClassSkills().values().stream().allMatch(rank -> rank == 1));
        assertEquals(rogue.getId(), hero.getCharacterClass().getId());
        assertEquals(1, hero.getClassLevel());
    }

    @Test
    void applyClassGrantsAnUnrankedSkillAsKnown() {
        Game game = game();
        game.setUsesSkillRanks(false);
        Skill lore = new Skill("Lore");
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(lore);
        CharacterClass sage = characterClass(game, "Sage");
        sage.<String>getArray("automaticSkills").add(lore.getId());
        GMRCharacter hero = character(game);

        game.setCharacterClass(hero, sage.getId());

        Map.Entry<Skill, Integer> granted = hero.getClassSkills().entrySet().stream()
            .filter(entry -> entry.getKey().getId().equals(lore.getId()))
            .findFirst()
            .orElseThrow();
        assertEquals(1, granted.getValue());
    }

    @Test
    void gameWithoutRanksGrantsEverySkillAsKnown() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game);

        game.setCharacterClass(hero, rogue.getId());

        assertTrue(hero.getClassSkills().values().stream().allMatch(rank -> rank == 1));
    }

    @Test
    void applyClassAddsProficienciesAndResources() {
        Game game = game();
        CharacterClass fighter = characterClass(game, "Fighter");
        fighter.<String>getArray("weaponProficiencies").add("weapon-sword");
        fighter.<String>getArray("armorProficiencies").add("armor-chain");
        fighter.<String>getArray("toolProficiencies").add("tool-smith");
        fighter.<String>getArray("savingThrowProficiencies").add("save-fortitude");
        Map<Integer, Integer> resolve = new LinkedHashMap<>();
        resolve.put(1, 2);
        resolve.put(3, 4);
        Map<String, Map<Integer, Integer>> resources = new LinkedHashMap<>();
        resources.put("resolve", resolve);
        fighter.setResourcesPerLevel(resources);
        GMRCharacter hero = character(game);

        game.setCharacterClass(hero, fighter.getId());

        assertEquals(List.of("weapon-sword"), hero.getWeaponProficiencyIds());
        assertEquals(List.of("armor-chain"), hero.getArmorProficiencyIds());
        assertEquals(List.of("tool-smith"), hero.getToolProficiencyIds());
        assertEquals(List.of("save-fortitude"), hero.getSavingThrowProficiencyIds());
        assertEquals(Map.of("resolve", 2), hero.getClassResourceAmounts());
    }

    @Test
    void changingClassReplacesTheOldGrants() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.<String>getArray("weaponProficiencies").add("weapon-dagger");
        Map<String, Map<Integer, Integer>> rogueResources = new LinkedHashMap<>();
        rogueResources.put("sneak", Map.of(1, 3));
        rogue.setResourcesPerLevel(rogueResources);

        CharacterClass fighter = characterClass(game, "Fighter");
        fighter.<String>getArray("classSkills").add(skillId(game, "Athletics"));
        fighter.<String>getArray("weaponProficiencies").add("weapon-sword");
        Map<String, Map<Integer, Integer>> fighterResources = new LinkedHashMap<>();
        fighterResources.put("resolve", Map.of(1, 2));
        fighter.setResourcesPerLevel(fighterResources);

        GMRCharacter hero = character(game);
        game.setCharacterClass(hero, rogue.getId());
        assertTrue(grantsSkill(hero, skillId(game, "Stealth")));

        game.setCharacterClass(hero, fighter.getId());

        assertFalse(grantsSkill(hero, skillId(game, "Stealth")));
        assertTrue(grantsSkill(hero, skillId(game, "Athletics")));
        assertEquals(List.of("weapon-sword"), hero.getWeaponProficiencyIds());
        assertEquals(Map.of("resolve", 2), hero.getClassResourceAmounts());
        assertEquals(fighter.getId(), hero.getCharacterClass().getId());
    }

    @Test
    void refusedClassLeavesTheOldGrantsInPlace() {
        Game game = game();
        game.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        CharacterClass locked = characterClass(game, "Locked");
        locked.addRequiredAttributeScore(strengthId(game), 18);

        GMRCharacter hero = character(game);
        game.setCharacterClass(hero, rogue.getId());

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> game.setCharacterClass(hero, locked.getId()));

        assertTrue(error.getMessage().contains("attributeMinimum"));
        assertEquals(rogue.getId(), hero.getCharacterClass().getId());
        assertTrue(grantsSkill(hero, skillId(game, "Stealth")));
    }

    @Test
    void unknownClassIsRefused() {
        Game game = game();
        GMRCharacter hero = character(game);

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> game.setCharacterClass(hero, "missing-class"));

        assertTrue(error.getMessage().contains("classNotFound"));
    }

    @Test
    void constructionAppliesClassGrantsAndKeepsDraftRanks() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue");
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        rogue.<String>getArray("automaticSkills").add(skillId(game, "Perception"));
        rogue.<String>getArray("weaponProficiencies").add("weapon-dagger");
        Map<String, Integer> ranks = new LinkedHashMap<>();
        ranks.put(skillId(game, "Stealth"), 2);

        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Draft Hero")
                .setCharacterClassId(rogue.getId())
                .setAttributeScores(scores(strengthId(game), 14))
                .setClassSkillRanks(ranks)
        );

        assertTrue(result.isSuccessful());
        GMRCharacter hero = result.getCharacter();
        assertEquals(2, hero.getClassSkills().entrySet().stream()
            .filter(entry -> entry.getKey().getId().equals(skillId(game, "Stealth")))
            .map(Map.Entry::getValue)
            .findFirst()
            .orElseThrow());
        assertTrue(grantsSkill(hero, skillId(game, "Perception")));
        assertEquals(List.of("weapon-dagger"), hero.getWeaponProficiencyIds());
    }

    @Test
    void grantSelectionUsesTheLevelThatApplies() {
        CharacterClass characterClass = new CharacterClass("Level Class");
        Map<Integer, Integer> points = new LinkedHashMap<>();
        points.put(1, 1);
        points.put(4, 5);
        Map<String, Map<Integer, Integer>> resources = new LinkedHashMap<>();
        resources.put("focus", points);
        characterClass.setResourcesPerLevel(resources);

        assertEquals(Map.of("focus", 1), ClassGrants.of(characterClass, 1).resourceAmounts());
        assertEquals(Map.of("focus", 5), ClassGrants.of(characterClass, 4).resourceAmounts());
        assertEquals(Map.of("focus", 5), ClassGrants.of(characterClass, 9).resourceAmounts());
    }
}
