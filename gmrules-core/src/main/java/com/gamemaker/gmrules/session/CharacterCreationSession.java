/*
 FILE CONTRACT (Non-Null):
 - No null fields. An absent pending decision is Optional.
 - A refused answer changes no field.
 - Core owns every option and every rule; the consumer supplies choices only.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.session;

import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameDiagnostic;
import com.gamemaker.gmrules.GameMechanics.ClassSelection;
import com.gamemaker.gmrules.GameMechanics.SkillPointBudget;
import com.gamemaker.gmrules.contract.ContractEvent;
import com.gamemaker.gmrules.contract.ContractEventLog;
import com.gamemaker.gmrules.contract.ContractVersion;
import com.gamemaker.gmrules.contract.Contribution;
import com.gamemaker.gmrules.contract.ContributionLedger;
import com.gamemaker.gmrules.contract.CreationReceipt;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOption;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRejection;
import com.gamemaker.gmrules.contract.DecisionRequest;
import com.gamemaker.gmrules.contract.FinalisationReport;
import com.gamemaker.gmrules.contract.LifecycleState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Core-owned Class and Skill creation, driven by decisions.
 *
 * <p>The session asks one Class decision, using the core eligibility gate, then
 * one rank decision per batch of Skills, using the core Skill-point budget. A
 * batch holds {@value #SKILL_BATCH_SIZE} Skills at most. Core validates
 * every answer, records a {@link Contribution} for it, raises the revision, and
 * decides when the result may be finalised. A finalised session issues a
 * {@link CreationReceipt}.</p>
 */
public final class CharacterCreationSession {

    /** Decision kind for choosing one Character Class. */
    public static final String KIND_SELECT_CLASS = "select-class";

    /** Decision kind for setting the ranks of one batch of Skills. */
    public static final String KIND_ASSIGN_SKILL_RANKS = "assign-skill-ranks";

    /** The most Skills one decision offers. */
    public static final int SKILL_BATCH_SIZE = 20;

    private final Game game;
    private GMRCharacter character;
    private final List<ClassSelection.Result> eligibleClasses = new ArrayList<>();
    private final Set<String> decidedSkillIds = new LinkedHashSet<>();

    private int revision = 0;
    private ContributionLedger ledger = ContributionLedger.EMPTY;
    private ContractEventLog events = ContractEventLog.EMPTY;
    private Optional<DecisionRequest> pending = Optional.empty();
    private LifecycleState state = LifecycleState.OPEN;
    private FinalisationReport report = new FinalisationReport(
        LifecycleState.OPEN, 0, List.of(), "");

    private CharacterCreationSession(Game game, GMRCharacter character) {
        this.game = game;
        this.character = character;
    }

    /**
     * Starts a session for a character.
     *
     * @throws IllegalStateException when the Game defines no legal Class
     */
    public static CharacterCreationSession start(Game game, GMRCharacter character) {
        Game safeGame = Objects.requireNonNull(game, "A Game is required.");
        GMRCharacter safeCharacter = Objects.requireNonNull(
            character, "A character is required.");
        if (safeGame.getElementRegistry(ElementRegistryKey.CHARACTER_CLASSES).getAllReadOnly().isEmpty()) {
            throw new IllegalStateException("The Game defines no Character Classes.");
        }
        CharacterCreationSession session = new CharacterCreationSession(safeGame, safeCharacter);
        for (ClassSelection.Result option : safeGame.getClassSelectionOptions(
            safeCharacter.attributeScoresAsIds())) {
            if (option.isEligible()) {
                session.eligibleClasses.add(option);
            }
        }
        if (session.eligibleClasses.isEmpty()) {
            throw new IllegalStateException(
                "No Character Class is legal for this character.");
        }
        session.events = session.events.append(
            0, ContractEvent.Kind.LIFECYCLE, "SESSION_STARTED", "",
            "Class and Skill creation started.");
        session.pending = session.pendingRequest();
        session.events = session.appendRequest(session.events, session.pending, 0);
        return session;
    }

    /** The class ids core offers for the Class decision, in Game order. */
    public List<String> eligibleClassIds() {
        ArrayList<String> ids = new ArrayList<>();
        for (ClassSelection.Result option : eligibleClasses) {
            ids.add(option.getClassId());
        }
        return List.copyOf(ids);
    }

    public Optional<DecisionRequest> pendingDecision() {
        return pending;
    }

    public long revision() {
        return revision;
    }

    public ContributionLedger ledger() {
        return ledger;
    }

    public ContractEventLog events() {
        return events;
    }

    public LifecycleState state() {
        return state;
    }

    public GMRCharacter character() {
        return character;
    }

    /**
     * Accepts one answer and returns the authoritative outcome.
     *
     * <p>A refusal leaves the session unchanged. An accepted answer records one
     * contribution, raises the revision, and asks the next decision.</p>
     */
    public DecisionOutcome answer(DecisionAnswer answer) {
        if (state != LifecycleState.OPEN) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_REQUEST,
                "The session is " + state + " and accepts no more answers.",
                revision
            ));
        }
        if (pending.isEmpty()) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_REQUEST,
                "No decision is open in this session.",
                revision
            ));
        }
        DecisionRequest request = pending.get();
        Optional<DecisionRejection> rejection = answer.validateAgainst(request, revision);
        if (rejection.isPresent()) {
            return DecisionOutcome.refused(revision, rejection.get());
        }
        if (KIND_SELECT_CLASS.equals(request.kind())) {
            return chooseClass(request, answer.selections().get(0));
        }
        return assignSkillRanks(request, answer.selections());
    }

    /** Finalises the current state. A blocked report leaves the session open. */
    public FinalisationReport finalise() {
        if (state != LifecycleState.OPEN) {
            return report;
        }
        List<GameDiagnostic> blockers = new ArrayList<>();
        if (!classDecisionMade()) {
            blockers.add(new GameDiagnostic(
                "CLASS_UNCHOSEN",
                GameDiagnostic.Severity.ERROR,
                "No Character Class has been chosen."
            ));
        } else {
            SkillPointBudget.Outcome plan = game.validateSkillPoints(character);
            if (!plan.accepted()) {
                blockers.add(new GameDiagnostic(
                    "SKILL_POINTS_INVALID",
                    GameDiagnostic.Severity.ERROR,
                    plan.message()
                ));
            }
        }
        if (!blockers.isEmpty()) {
            report = FinalisationReport.blocked(revision, blockers, blockers.get(0).getMessage());
            events = events.append(revision, ContractEvent.Kind.LIFECYCLE,
                "SESSION_BLOCKED", "", report.reason());
            return report;
        }
        state = LifecycleState.FINALISED;
        report = FinalisationReport.finalised(revision);
        events = events.append(revision, ContractEvent.Kind.LIFECYCLE,
            "SESSION_FINALISED", "", "Class and Skill creation finalised.");
        return report;
    }

    /**
     * Issues the creation receipt for a finalised session.
     *
     * @throws IllegalStateException when the session is not finalised
     */
    public CreationReceipt receipt() {
        if (state != LifecycleState.FINALISED) {
            throw new IllegalStateException(
                "Only a finalised session can issue a receipt; this session is "
                    + state + "."
            );
        }
        CharacterClass chosen = character.getCharacterClass();
        return new CreationReceipt(
            CreationReceipt.FORMAT_VERSION,
            ContractVersion.CURRENT,
            game.rulesRevision(),
            chosen.getId(),
            chosen.getName(),
            character.getClassLevel(),
            chosen.<String>getArray("classSkills"),
            chosen.<String>getArray("automaticSkills"),
            selectedSkillRanks(),
            character.getWeaponProficiencyIds(),
            character.getArmorProficiencyIds(),
            character.getToolProficiencyIds(),
            character.getSavingThrowProficiencyIds(),
            character.getClassResourceAmounts(),
            revision,
            ledger
        );
    }

    private DecisionOutcome chooseClass(DecisionRequest request, String classId) {
        try {
            game.setCharacterClass(character, classId);
        } catch (RuntimeException error) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNAVAILABLE_OPTION,
                "Core refused the Class: " + error.getMessage(),
                revision
            ));
        }
        ledger = ledger.apply(Contribution.selected(
            "c-class", classId, request.id(), classId, 1, List.of(), revision)).ledger();
        events = events.append(revision, ContractEvent.Kind.DECISION,
            "CLASS_SELECTED", classId, character.getCharacterClass().getName() + " selected.");
        revision++;
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(revision, pending.map(List::of).orElse(List.of()));
    }

    private DecisionOutcome assignSkillRanks(
        DecisionRequest request,
        List<String> selections
    ) {
        LinkedHashMap<Skill, Integer> plan = new LinkedHashMap<>(character.getSkills());
        LinkedHashMap<String, Integer> planned = new LinkedHashMap<>();
        LinkedHashMap<String, String> chosenOptions = new LinkedHashMap<>();
        for (String optionId : selections) {
            int split = optionId.lastIndexOf('|');
            int rank;
            try {
                rank = Integer.parseInt(optionId.substring(split + 1).trim());
            } catch (RuntimeException error) {
                return refuse("Option " + optionId + " is not a Skill rank.");
            }
            String skillId = split > 0 ? optionId.substring(0, split).trim() : "";
            Skill skill = findSkill(skillId);
            if (skill == null) {
                return refuse("The Game has no Skill " + skillId + ".");
            }
            if (planned.putIfAbsent(skillId, rank) != null) {
                return refuse("The answer sets " + skill.getName() + " twice.");
            }
            plan.put(skill, rank);
            chosenOptions.put(skillId, optionId);
        }
        LinkedHashMap<String, Integer> planIds = new LinkedHashMap<>();
        for (Map.Entry<Skill, Integer> entry : plan.entrySet()) {
            int paid = entry.getValue() - character.grantedRank(entry.getKey());
            if (paid > 0) {
                planIds.put(entry.getKey().getId(), paid);
            }
        }
        SkillPointBudget.Outcome check = game.skillPointBudget(character).validate(planIds);
        if (!check.accepted()) {
            return refuse(check.message());
        }
        ArrayList<Map.Entry<Skill, Integer>> changes = new ArrayList<>(plan.entrySet());
        changes.sort((left, right) -> Integer.compare(
            left.getValue() - character.skillRank(left.getKey()),
            right.getValue() - character.skillRank(right.getKey())));
        GMRCharacter before = new GMRCharacter(character);
        for (Map.Entry<Skill, Integer> entry : changes) {
            if (entry.getValue() == character.skillRank(entry.getKey())) {
                continue;
            }
            SkillPointBudget.Outcome spend = game.spendSkillPoint(
                character, entry.getKey().getId(), entry.getValue());
            if (!spend.accepted()) {
                character = before;
                return refuse(spend.message());
            }
        }
        for (Map.Entry<String, Integer> entry : planned.entrySet()) {
            if (entry.getValue() <= 0) {
                continue;
            }
            ledger = ledger.apply(Contribution.selected(
                "c-skill-" + entry.getKey(), entry.getKey(), request.id(),
                chosenOptions.get(entry.getKey()), entry.getValue(), List.of(),
                revision)).ledger();
        }
        ArrayList<String> batchSkillIds = batchSkillIds(request);
        decidedSkillIds.addAll(batchSkillIds);
        events = events.append(revision, ContractEvent.Kind.DECISION,
            "SKILL_RANKS_SET", "", planned.size() + " Skill(s) set.");
        revision++;
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(revision, pending.map(List::of).orElse(List.of()));
    }

    private DecisionOutcome refuse(String message) {
        return DecisionOutcome.refused(revision, DecisionRejection.of(
            DecisionRejection.Reason.UNAVAILABLE_OPTION,
            message,
            revision
        ));
    }

    private Skill findSkill(String skillId) {
        if (skillId.isEmpty()) {
            return null;
        }
        for (Skill skill : game.getElementRegistry(ElementRegistryKey.SKILLS).getAllReadOnly()) {
            if (skill.getId().equals(skillId)) {
                return skill;
            }
        }
        return null;
    }

    private static ArrayList<String> batchSkillIds(DecisionRequest request) {
        ArrayList<String> ids = new ArrayList<>();
        for (DecisionOption option : request.options()) {
            int split = option.id().lastIndexOf('|');
            String skillId = split > 0 ? option.id().substring(0, split) : "";
            if (!skillId.isEmpty() && !ids.contains(skillId)) {
                ids.add(skillId);
            }
        }
        return ids;
    }

    private boolean classDecisionMade() {
        return ledger.find("c-class").isPresent();
    }

    private Optional<DecisionRequest> pendingRequest() {
        if (!classDecisionMade()) {
            ArrayList<DecisionOption> options = new ArrayList<>();
            for (ClassSelection.Result option : eligibleClasses) {
                options.add(new DecisionOption(
                    option.getClassId(),
                    option.getName(),
                    option.getDescription(),
                    true,
                    ""
                ));
            }
            return Optional.of(new DecisionRequest(
                "class-1",
                KIND_SELECT_CLASS,
                "Choose the Character Class.",
                "",
                1,
                1,
                options,
                revision
            ));
        }
        SkillPointBudget budget = game.skillPointBudget(character);
        if (budget.remaining() <= 0) {
            return Optional.empty();
        }
        boolean ranked = budget.hasSkillRanks();
        ArrayList<DecisionOption> options = new ArrayList<>();
        ArrayList<String> batchSkillIds = new ArrayList<>();
        for (Skill skill : game.getElementRegistry(ElementRegistryKey.SKILLS).getAllReadOnly()) {
            String skillId = skill.getId();
            if (decidedSkillIds.contains(skillId)) {
                continue;
            }
            int current = character.skillRank(skill);
            int cap = budget.skillCapFor(skill);
            int max = cap > 0
                ? Math.min(cap, current + budget.remaining())
                : current + budget.remaining();
            if (max <= current) {
                continue;
            }
            for (int rank = character.grantedRank(skill); rank <= max; rank++) {
                int cost = Math.max(0, rank - current);
                options.add(new DecisionOption(
                    skillId + "|" + rank,
                    skillOptionLabel(skill, rank, ranked),
                    cost == 0 ? "No change." : "Costs " + cost + " point(s).",
                    true,
                    ""
                ));
            }
            batchSkillIds.add(skillId);
            if (batchSkillIds.size() >= SKILL_BATCH_SIZE) {
                break;
            }
        }
        if (batchSkillIds.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DecisionRequest(
            "skills-" + batchSkillIds.get(0),
            KIND_ASSIGN_SKILL_RANKS,
            "Set the Skill ranks. You may leave any Skill unchanged.",
            "",
            0,
            batchSkillIds.size(),
            options,
            revision
        ));
    }

    private static String skillOptionLabel(Skill skill, int rank, boolean ranked) {
        if (ranked) {
            return skill.getName() + ": rank " + rank;
        }
        return skill.getName() + ": " + (rank == 0 ? "not known" : "known");
    }

    private ContractEventLog appendRequest(
        ContractEventLog log,
        Optional<DecisionRequest> request,
        long atRevision
    ) {
        if (request.isEmpty()) {
            return log;
        }
        return log.append(atRevision, ContractEvent.Kind.DECISION,
            "DECISION_REQUESTED", request.get().ownerElementId(), request.get().prompt());
    }

    private Map<String, Integer> selectedSkillRanks() {
        LinkedHashMap<String, Integer> ranks = new LinkedHashMap<>();
        for (Map.Entry<Skill, Integer> entry : character.getSkills().entrySet()) {
            ranks.put(entry.getKey().getId(), entry.getValue());
        }
        return ranks;
    }
}
