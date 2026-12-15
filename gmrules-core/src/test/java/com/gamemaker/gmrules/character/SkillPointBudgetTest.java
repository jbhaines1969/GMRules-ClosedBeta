package com.gamemaker.gmrules.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.Background;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameMechanics.SkillPointBudget;
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.ContractCapability;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for the core Skill-point budget the Game declares. */
class SkillPointBudgetTest {

    private static Game game() {
        Game game = new Game("Skill Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Stealth"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Athletics"));
        return game;
    }

    private static String strengthId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).getAll().get(0).getId();
    }

    private static String skillId(Game game, String name) {
        return game.getElementRegistry(ElementRegistryKey.SKILLS).getAll().stream()
            .filter(skill -> skill.getName().equals(name))
            .map(Skill::getId)
            .findFirst()
            .orElseThrow();
    }

    private static CharacterClass characterClass(
        Game game,
        String name,
        int startingPoints,
        int pointsPerLevel
    ) {
        CharacterClass characterClass = new CharacterClass(name);
        characterClass.setStartingSkillPoints(startingPoints);
        characterClass.setSkillPointsPerLevel(pointsPerLevel);
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(characterClass);
        return characterClass;
    }

    private static GMRCharacter character(Game game, String classId) {
        GMRCharacter.ConstructionResult result = GMRCharacter.construct(
            game,
            new GMRCharacter.ConstructionInput()
                .setCharacterName("Skill Hero")
                .setCharacterClassId(classId)
                .setAttributeScores(Map.of(strengthId(game), 12))
        );
        assertTrue(result.isSuccessful(), () -> String.valueOf(result.getDiagnostics()));
        return result.getCharacter();
    }

    @Test
    void classStartingPointsSetTheAllowance() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget budget = hero.skillPointBudget(game);

        assertEquals(4, budget.allowance());
        assertEquals(0, budget.spent());
        assertEquals(4, budget.remaining());
        assertTrue(budget.isClassSkill(skillId(game, "Stealth")));
        assertEquals(4, budget.skillCapFor(skillId(game, "Stealth")));
        assertEquals(2, budget.skillCapFor(skillId(game, "Athletics")));
    }

    @Test
    void legalSpendReducesTheRemainingPoints() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = hero.spendSkillPoint(
            game, skillId(game, "Stealth"), 2);

        assertTrue(outcome.accepted());
        assertEquals(2, outcome.remaining());
        assertEquals(2, hero.skillPointBudget(game).spent());
        assertTrue(hero.validateSkillPoints(game).accepted());
    }

    @Test
    void overspendIsRefusedAndChangesNothing() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = hero.spendSkillPoint(
            game, skillId(game, "Stealth"), 3);

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_BUDGET_EXCEEDED, outcome.reason());
        assertEquals(0, hero.getClassSkills().size() - 1);
        assertEquals(0, hero.skillPointBudget(game).spent());
    }

    @Test
    void otherSkillRankCapIsEnforced() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 6, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = hero.spendSkillPoint(
            game, skillId(game, "Athletics"), 3);

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_RANK_CAP, outcome.reason());
    }

    @Test
    void unknownSkillAndNegativeRankAreRefused() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        GMRCharacter hero = character(game, rogue.getId());

        assertEquals(SkillPointBudget.REASON_UNKNOWN_SKILL,
            hero.spendSkillPoint(game, "missing-skill", 1).reason());
        assertEquals(SkillPointBudget.REASON_ILLEGAL_RANK,
            hero.spendSkillPoint(game, skillId(game, "Stealth"), -1).reason());
    }

    @Test
    void backgroundStartingPointsAddToTheAllowance() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        Background background = new Background("Apprentice");
        background.setStartingSkillPoints(2);
        game.getElementRegistry(ElementRegistryKey.BACKGROUNDS).add(background);
        GMRCharacter.ConstructionResult result = GMRCharacter.construct(
            game,
            new GMRCharacter.ConstructionInput()
                .setCharacterName("Skill Hero")
                .setCharacterClassId(rogue.getId())
                .setBackgroundId(background.getId())
                .setAttributeScores(Map.of(strengthId(game), 12))
        );
        assertTrue(result.isSuccessful());

        assertEquals(4, result.getCharacter().skillPointBudget(game).allowance());
    }

    @Test
    void gameCanDisableRankCaps() {
        Game game = game();
        game.getLevelingMethod().setUsesSkillRankCaps(false);
        CharacterClass rogue = characterClass(game, "Rogue", 10, 2);
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = hero.spendSkillPoint(
            game, skillId(game, "Athletics"), 6);

        assertTrue(outcome.accepted());
    }

    @Test
    void fixedProgressionUsesTheLevelingTable() {
        Game game = game();
        game.getLevelingMethod().setSkillPointProgression("fixed");
        game.getLevelingMethod().setBaseSkillPointsPerLevel(3);
        game.getLevelingMethod().setSkillPointsSameAllLevels(true);
        CharacterClass rogue = characterClass(game, "Rogue", 9, 9);
        GMRCharacter hero = character(game, rogue.getId());

        assertEquals(3, hero.skillPointBudget(game).allowance());
    }

    @Test
    void validateDetectsAPlanThatBreaksTheRules() {
        Game game = game();
        game.getLevelingMethod().setUsesSkillRankCaps(false);
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        GMRCharacter hero = character(game, rogue.getId());
        Map<Skill, Integer> plan = new LinkedHashMap<>();
        plan.put(game.getElementRegistry(ElementRegistryKey.SKILLS).getById(skillId(game, "Stealth")), 3);
        hero.setSelectedSkills(plan);

        SkillPointBudget.Outcome outcome = hero.validateSkillPoints(game);

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_BUDGET_EXCEEDED, outcome.reason());
    }

    @Test
    void classChangeIsRefusedWhenItBreaksThePlan() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        CharacterClass mage = characterClass(game, "Mage", 1, 1);
        GMRCharacter hero = character(game, rogue.getId());
        assertTrue(hero.spendSkillPoint(game, skillId(game, "Stealth"), 4).accepted());

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> hero.applyClass(game, mage.getId()));

        assertTrue(error.getMessage().contains("Skill-point plan"));
        assertEquals(rogue.getId(), hero.getCharacterClass().getId());
    }

    @Test
    void unrankedSkillIsKnownOrNotKnown() {
        Game game = game();
        assertTrue(game.usesSkillRanks());
        game.setUsesSkillRanks(false);
        Skill lore = new Skill("Lore");
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(lore);
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        GMRCharacter hero = character(game, rogue.getId());

        assertEquals(1, hero.skillPointBudget(game).skillCapFor(lore));
        assertTrue(hero.spendSkillPoint(game, lore.getId(), 1).accepted());
        assertEquals(SkillPointBudget.REASON_RANK_CAP,
            hero.spendSkillPoint(game, lore.getId(), 2).reason());
        assertTrue(hero.validateSkillPoints(game).accepted());
    }

    @Test
    void declaredMaxRanksCapsARankedSkill() {
        Game game = game();
        Skill stealth = game.getElementRegistry(ElementRegistryKey.SKILLS)
            .getById(skillId(game, "Stealth"));
        stealth.setMaxRanks(2);
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        rogue.<String>getArray("classSkills").add(stealth.getId());
        GMRCharacter hero = character(game, rogue.getId());

        assertEquals(SkillPointBudget.REASON_RANK_CAP,
            hero.spendSkillPoint(game, stealth.getId(), 3).reason());
    }

    @Test
    void budgetValidationAndCharacterValidationAgree() {
        Game noRanks = game();
        noRanks.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(noRanks, "Rogue", 4, 2);
        GMRCharacter unrankedHero = character(noRanks, rogue.getId());
        Skill stealth = noRanks.getElementRegistry(ElementRegistryKey.SKILLS)
            .getById(skillId(noRanks, "Stealth"));
        Map<Skill, Integer> overCap = new LinkedHashMap<>();
        overCap.put(stealth, 2);
        unrankedHero.setSelectedSkills(overCap);

        SkillPointBudget.Outcome fromBudget = unrankedHero.skillPointBudget(noRanks)
            .validate(Map.of(stealth.getId(), 2));
        SkillPointBudget.Outcome fromCharacter = unrankedHero.validateSkillPoints(noRanks);

        assertEquals(fromBudget.reason(), fromCharacter.reason());
        assertEquals(fromBudget.skillId(), fromCharacter.skillId());
        assertEquals(SkillPointBudget.REASON_RANK_CAP, fromBudget.reason());

        Game ranked = game();
        CharacterClass rankedClass = characterClass(ranked, "Rogue", 4, 2);
        Skill capped = ranked.getElementRegistry(ElementRegistryKey.SKILLS)
            .getById(skillId(ranked, "Stealth"));
        capped.setMaxRanks(1);
        GMRCharacter rankedHero = character(ranked, rankedClass.getId());
        Map<Skill, Integer> alsoOverCap = new LinkedHashMap<>();
        alsoOverCap.put(capped, 2);
        rankedHero.setSelectedSkills(alsoOverCap);

        SkillPointBudget.Outcome rankedBudget = rankedHero.skillPointBudget(ranked)
            .validate(Map.of(capped.getId(), 2));
        SkillPointBudget.Outcome rankedCharacter = rankedHero.validateSkillPoints(ranked);

        assertEquals(rankedBudget.reason(), rankedCharacter.reason());
        assertEquals(SkillPointBudget.REASON_RANK_CAP, rankedBudget.reason());
    }

    @Test
    void contractReportsTheSkillPointCapability() {
        Game game = game();
        ContractCapability supported = game.contract().capabilities().stream()
            .filter(capability -> capability.id().equals(CapabilityIds.SKILL_POINTS))
            .findFirst()
            .orElseThrow();
        assertEquals(ContractCapability.Status.SUPPORTED, supported.status());

        game.getLevelingMethod().setGrantsSkillPoints(false);
        ContractCapability unsupported = game.contract().capabilities().stream()
            .filter(capability -> capability.id().equals(CapabilityIds.SKILL_POINTS))
            .findFirst()
            .orElseThrow();
        assertEquals(ContractCapability.Status.UNSUPPORTED, unsupported.status());
    }
}
