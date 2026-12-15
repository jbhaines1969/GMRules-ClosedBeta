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

    private static com.gamemaker.gmrules.CharacterElements.Skill skill(
        Game game, String name) {
        return game.getElementRegistry(
            com.gamemaker.gmrules.ElementRegistryKey.SKILLS).getById(skillId(game, name));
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
        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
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

        SkillPointBudget budget = game.skillPointBudget(hero);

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

        SkillPointBudget.Outcome outcome = game.spendSkillPoint(hero, skillId(game, "Stealth"), 2);

        assertTrue(outcome.accepted());
        assertEquals(3, outcome.remaining());
        assertEquals(1, game.skillPointBudget(hero).spent());
        assertEquals(2, hero.skillRank(skill(game, "Stealth")));
        assertTrue(game.validateSkillPoints(hero).accepted());
    }

    @Test
    void overspendIsRefusedAndChangesNothing() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = game.spendSkillPoint(hero, skillId(game, "Stealth"), 4);

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_BUDGET_EXCEEDED, outcome.reason());
        assertEquals(1, hero.skillRank(skill(game, "Stealth")));
        assertEquals(0, game.skillPointBudget(hero).spent());
    }

    @Test
    void otherSkillRankCapIsEnforced() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 6, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = game.spendSkillPoint(hero, skillId(game, "Athletics"), 3);

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_RANK_CAP, outcome.reason());
    }

    @Test
    void unknownSkillAndNegativeRankAreRefused() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        GMRCharacter hero = character(game, rogue.getId());

        assertEquals(SkillPointBudget.REASON_UNKNOWN_SKILL,
            game.spendSkillPoint(hero, "missing-skill", 1).reason());
        assertEquals(SkillPointBudget.REASON_ILLEGAL_RANK,
            game.spendSkillPoint(hero, skillId(game, "Stealth"), -1).reason());
    }

    @Test
    void backgroundStartingPointsAddToTheAllowance() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        Background background = new Background("Apprentice");
        background.setStartingSkillPoints(2);
        game.getElementRegistry(ElementRegistryKey.BACKGROUNDS).add(background);
        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Skill Hero")
                .setCharacterClassId(rogue.getId())
                .setBackgroundId(background.getId())
                .setAttributeScores(Map.of(strengthId(game), 12))
        );
        assertTrue(result.isSuccessful());

        assertEquals(4, game.skillPointBudget(result.getCharacter()).allowance());
    }

    @Test
    void gameCanDisableRankCaps() {
        Game game = game();
        game.getLevelingMethod().setUsesSkillRankCaps(false);
        CharacterClass rogue = characterClass(game, "Rogue", 10, 2);
        GMRCharacter hero = character(game, rogue.getId());

        SkillPointBudget.Outcome outcome = game.spendSkillPoint(hero, skillId(game, "Athletics"), 6);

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

        assertEquals(3, game.skillPointBudget(hero).allowance());
    }

    @Test
    void validateDetectsAPlanThatBreaksTheRules() {
        Game game = game();
        game.getLevelingMethod().setUsesSkillRankCaps(false);
        CharacterClass rogue = characterClass(game, "Rogue", 2, 1);
        GMRCharacter hero = character(game, rogue.getId());
        SkillPointBudget.Outcome outcome = game.skillPointBudget(hero)
            .validate(Map.of(skillId(game, "Stealth"), 3));

        assertFalse(outcome.accepted());
        assertEquals(SkillPointBudget.REASON_BUDGET_EXCEEDED, outcome.reason());
        assertTrue(game.validateSkillPoints(hero).accepted());
    }

    @Test
    void classChangeStartsFreshWithTheNewAllowance() {
        Game game = game();
        CharacterClass rogue = characterClass(game, "Rogue", 4, 2);
        rogue.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        CharacterClass mage = characterClass(game, "Mage", 1, 1);
        GMRCharacter hero = character(game, rogue.getId());
        assertTrue(game.spendSkillPoint(hero, skillId(game, "Stealth"), 4).accepted());

        game.setCharacterClass(hero, mage.getId());

        assertEquals(mage.getId(), hero.getCharacterClass().getId());
        assertEquals(0, hero.getSkills().size());
        assertEquals(0, game.skillPointBudget(hero).spent());
        assertEquals(1, game.skillPointBudget(hero).remaining());
        assertTrue(game.validateSkillPoints(hero).accepted());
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

        assertEquals(1, game.skillPointBudget(hero).skillCapFor(lore));
        assertTrue(game.spendSkillPoint(hero, lore.getId(), 1).accepted());
        assertEquals(SkillPointBudget.REASON_RANK_CAP,
            game.spendSkillPoint(hero, lore.getId(), 2).reason());
        assertTrue(game.validateSkillPoints(hero).accepted());
    }

    @Test
    void unrankedSkillsCostOnePointEach() {
        Game game = game();
        game.setUsesSkillRanks(false);
        Skill lore = new Skill("Lore");
        Skill craft = new Skill("Craft");
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(lore);
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(craft);
        CharacterClass rogue = characterClass(game, "Rogue", 1, 1);
        GMRCharacter hero = character(game, rogue.getId());

        assertTrue(game.spendSkillPoint(hero, lore.getId(), 1).accepted());

        SkillPointBudget.Outcome second = game.spendSkillPoint(hero, craft.getId(), 1);

        assertFalse(second.accepted());
        assertEquals(SkillPointBudget.REASON_BUDGET_EXCEEDED, second.reason());
        assertEquals(1, game.skillPointBudget(hero).spent());
        assertEquals(0, game.skillPointBudget(hero).remaining());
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
            game.spendSkillPoint(hero, stealth.getId(), 3).reason());
    }

    @Test
    void budgetValidationRefusesAnOverCapPlan() {
        Game noRanks = game();
        noRanks.setUsesSkillRanks(false);
        CharacterClass rogue = characterClass(noRanks, "Rogue", 4, 2);
        GMRCharacter unrankedHero = character(noRanks, rogue.getId());
        Skill stealth = noRanks.getElementRegistry(ElementRegistryKey.SKILLS)
            .getById(skillId(noRanks, "Stealth"));

        SkillPointBudget.Outcome fromBudget = noRanks.skillPointBudget(unrankedHero)
            .validate(Map.of(stealth.getId(), 2));

        assertEquals(SkillPointBudget.REASON_RANK_CAP, fromBudget.reason());
        assertTrue(noRanks.validateSkillPoints(unrankedHero).accepted());

        Game ranked = game();
        CharacterClass rankedClass = characterClass(ranked, "Rogue", 4, 2);
        Skill capped = ranked.getElementRegistry(ElementRegistryKey.SKILLS)
            .getById(skillId(ranked, "Stealth"));
        capped.setMaxRanks(1);
        GMRCharacter rankedHero = character(ranked, rankedClass.getId());

        SkillPointBudget.Outcome rankedBudget = ranked.skillPointBudget(rankedHero)
            .validate(Map.of(capped.getId(), 2));

        assertEquals(SkillPointBudget.REASON_RANK_CAP, rankedBudget.reason());
        assertTrue(ranked.validateSkillPoints(rankedHero).accepted());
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
