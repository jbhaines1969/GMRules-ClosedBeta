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
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.ContractCapability;
import com.gamemaker.gmrules.contract.ContributionKind;
import com.gamemaker.gmrules.contract.CreationReceipt;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRejection;
import com.gamemaker.gmrules.contract.LifecycleState;
import com.gamemaker.gmrules.session.CharacterCreationSession;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for the core Class and Skill creation session. */
class CharacterCreationSessionTest {

    private static Game game() {
        Game game = new Game("Session Game", "1.0", "Test");
        game.getElementRegistry(ElementRegistryKey.ATTRIBUTES).add(new Attribute("Strength"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Stealth"));
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(new Skill("Athletics"));
        CharacterClass scout = new CharacterClass("Scout");
        scout.setStartingSkillPoints(4);
        scout.setSkillPointsPerLevel(2);
        scout.setHasClassResources(true);
        scout.setResourcesPerLevel(Map.of("Focus", Map.of(1, 2)));
        scout.<String>getArray("classSkills").add(skillId(game, "Stealth"));
        scout.<String>getArray("automaticSkills").add(skillId(game, "Athletics"));
        game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).add(scout);
        return game;
    }


    private static String attributeId(Game game) {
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

    private static String classId(Game game) {
        return game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).getAll().get(0).getId();
    }

    private static GMRCharacter character(Game game) {
        GMRCharacter.ConstructionResult result = game.createCharacter(new GMRCharacter.ConstructionInput()
                .setCharacterName("Session Hero")
                .setAttributeScores(Map.of(attributeId(game), 12))
        );
        assertTrue(result.isSuccessful(), () -> String.valueOf(result.getDiagnostics()));
        return result.getCharacter();
    }

    private static DecisionAnswer answer(
        CharacterCreationSession session,
        long revision,
        String... optionIds
    ) {
        return DecisionAnswer.of(session.pendingDecision().get().id(), revision, optionIds);
    }

    @Test
    void startAsksTheClassDecisionWithCoreOptions() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));

        assertTrue(session.pendingDecision().isPresent());
        assertEquals(CharacterCreationSession.KIND_SELECT_CLASS,
            session.pendingDecision().get().kind());
        assertEquals(List.of(classId(game)), session.eligibleClassIds());
        assertTrue(session.pendingDecision().get().options().get(0).available());
    }

    @Test
    void classAnswerRecordsAContributionAndRaisesTheRevision() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));

        DecisionOutcome outcome = session.answer(
            answer(session, 0, classId(game)));

        assertTrue(outcome.accepted(), () -> String.valueOf(outcome.rejection()));
        assertEquals(1, session.revision());
        assertEquals(classId(game), session.character().getCharacterClass().getId());
        assertTrue(session.ledger().contributions().stream()
            .anyMatch(contribution -> contribution.id().equals("c-class")
                && contribution.kind() == ContributionKind.SELECTED
                && contribution.sourceDecisionId().equals("class-1")));
        assertEquals(CharacterCreationSession.KIND_ASSIGN_SKILL_RANKS,
            session.pendingDecision().get().kind());
    }

    @Test
    void skillAnswerRecordsARankAndASecondContribution() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));

        DecisionOutcome outcome = session.answer(answer(
            session, session.revision(), skillId(game, "Stealth") + "|2"));

        assertTrue(outcome.accepted(), () -> String.valueOf(outcome.rejection()));
        assertEquals(2, session.character().skillRank(skill(game, "Stealth")));
        assertEquals(1, session.character().paidSkillRanks().values().stream()
            .mapToInt(Integer::intValue).sum());
        assertTrue(session.ledger().contributions().stream()
            .anyMatch(contribution ->
                contribution.id().equals("c-skill-" + skillId(game, "Stealth"))
                    && contribution.amount() == 2));
        assertEquals(1, game.skillPointBudget(session.character()).spent());
    }

    @Test
    void staleAnswerIsRefused() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));

        DecisionOutcome outcome = session.answer(answer(session, 0, "rank-1"));

        assertFalse(outcome.accepted());
        assertEquals(DecisionRejection.Reason.STALE_REVISION, outcome.rejection().get().reason());
        assertEquals(1, session.revision());
    }

    @Test
    void optionOutsideTheCoreListIsRefused() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));

        DecisionOutcome outcome = session.answer(answer(session, session.revision(), "rank-9"));

        assertFalse(outcome.accepted());
        assertEquals(DecisionRejection.Reason.UNKNOWN_OPTION, outcome.rejection().get().reason());
        assertEquals(0, game.skillPointBudget(session.character()).spent());
    }

    @Test
    void finaliseBlocksUntilTheClassIsChosen() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));

        var report = session.finalise();

        assertFalse(report.finalised());
        assertEquals("CLASS_UNCHOSEN", report.blockers().get(0).getCode());
        assertEquals(LifecycleState.OPEN, session.state());
    }

    @Test
    void finaliseNeedsNoSkillSpendButAsksWhilePointsRemain() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));
        session.answer(answer(session, session.revision()));

        assertTrue(session.pendingDecision().isEmpty());
        assertTrue(session.finalise().finalised());
        assertEquals(LifecycleState.FINALISED, session.state());
    }

    @Test
    void receiptRecordsTheClassAndTheSkillRanks() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));
        session.answer(answer(
            session,
            session.revision(),
            skillId(game, "Stealth") + "|3",
            skillId(game, "Athletics") + "|1"
        ));
        assertTrue(session.finalise().finalised());

        CreationReceipt receipt = session.receipt();

        assertEquals(classId(game), receipt.classId());
        assertEquals("Scout", receipt.className());
        assertEquals(1, receipt.classLevel());
        assertEquals(List.of(skillId(game, "Stealth")), receipt.classSkillIds());
        assertEquals(List.of(skillId(game, "Athletics")), receipt.automaticSkillIds());
        assertEquals(3, receipt.selectedSkillRanks().get(skillId(game, "Stealth")));
        assertEquals(1, receipt.selectedSkillRanks().get(skillId(game, "Athletics")));
        assertEquals(2, receipt.classResourceAmounts().get("Focus"));
        assertEquals(2, receipt.revision());
        assertEquals(session.ledger().contributions().size(),
            receipt.ledger().contributions().size());
    }

    @Test
    void unrankedSkillOffersKnownOrNotKnown() {
        Game game = game();
        game.setUsesSkillRanks(false);
        Skill lore = new Skill("Lore");
        game.getElementRegistry(ElementRegistryKey.SKILLS).add(lore);
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));

        var request = session.pendingDecision().orElseThrow();

        assertEquals(CharacterCreationSession.KIND_ASSIGN_SKILL_RANKS, request.kind());
        assertEquals(List.of("Lore: not known", "Lore: known"), request.options().stream()
            .filter(option -> option.id().startsWith(lore.getId() + "|"))
            .map(option -> option.label())
            .toList());
    }

    @Test
    void manySkillsArriveInBatches() {
        Game game = game();
        for (int index = 0; index < 45; index++) {
            game.getElementRegistry(ElementRegistryKey.SKILLS)
                .add(new Skill("Skill " + index));
        }
        CharacterClass scout = game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES)
            .getById(classId(game));
        scout.setStartingSkillPoints(45);
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));
        session.answer(answer(session, 0, classId(game)));

        int decisions = 0;
        while (session.pendingDecision().isPresent()) {
            var request = session.pendingDecision().get();
            assertTrue(request.maxSelections() <= CharacterCreationSession.SKILL_BATCH_SIZE);
            session.answer(answer(session, session.revision()));
            decisions++;
        }

        assertEquals(3, decisions);
        assertTrue(session.finalise().finalised());
    }

    @Test
    void receiptRequiresAFinalisedSession() {
        Game game = game();
        CharacterCreationSession session = CharacterCreationSession.start(game, character(game));

        assertThrows(IllegalStateException.class, session::receipt);
    }

    @Test
    void noLegalClassRefusesTheStart() {
        Game game = game();
        CharacterClass scout = game.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES)
            .getById(classId(game));
        scout.getRequiredAttributeScores().put(attributeId(game), 18);

        assertThrows(IllegalStateException.class,
            () -> CharacterCreationSession.start(game, character(game)));
    }

    @Test
    void contractReportsTheSessionCapability() {
        Game game = game();
        ContractCapability capability = game.contract().capabilities().stream()
            .filter(entry -> entry.id().equals(CapabilityIds.CLASS_SKILL_SESSION))
            .findFirst()
            .orElseThrow();

        assertEquals(ContractCapability.Status.SUPPORTED, capability.status());
    }
}
