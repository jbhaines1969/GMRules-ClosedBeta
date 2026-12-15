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
 * one rank decision per Skill, using the core Skill-point budget. Core validates
 * every answer, records a {@link Contribution} for it, raises the revision, and
 * decides when the result may be finalised. A finalised session issues a
 * {@link CreationReceipt}.</p>
 */
public final class CharacterCreationSession {

    /** Decision kind for choosing one Character Class. */
    public static final String KIND_SELECT_CLASS = "select-class";

    /** Decision kind for setting one Skill rank. */
    public static final String KIND_ASSIGN_SKILL_RANK = "assign-skill-rank";

    private final Game game;
    private final GMRCharacter character;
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
        String optionId = answer.selections().get(0);
        if (KIND_SELECT_CLASS.equals(request.kind())) {
            return chooseClass(request, optionId);
        }
        return assignSkillRank(request, optionId);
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
            SkillPointBudget.Outcome plan = character.validateSkillPoints(game);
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
            character.applyClass(game, classId);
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

    private DecisionOutcome assignSkillRank(DecisionRequest request, String optionId) {
        String skillId = request.ownerElementId();
        int rank;
        try {
            rank = Integer.parseInt(optionId.substring("rank-".length()));
        } catch (RuntimeException error) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Option " + optionId + " is not a Skill rank.",
                revision
            ));
        }
        SkillPointBudget.Outcome spend = character.spendSkillPoint(game, skillId, rank);
        if (!spend.accepted()) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNAVAILABLE_OPTION,
                spend.message(),
                revision
            ));
        }
        if (rank > 0) {
            ledger = ledger.apply(Contribution.selected(
                "c-skill-" + skillId, skillId, request.id(), optionId, rank, List.of(),
                revision)).ledger();
        }
        decidedSkillIds.add(skillId);
        events = events.append(revision, ContractEvent.Kind.DECISION,
            "SKILL_RANK_SET", skillId, "Rank " + rank + ".");
        revision++;
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(revision, pending.map(List::of).orElse(List.of()));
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
        SkillPointBudget budget = character.skillPointBudget(game);
        if (budget.remaining() <= 0) {
            return Optional.empty();
        }
        for (Skill skill : game.getElementRegistry(ElementRegistryKey.SKILLS).getAllReadOnly()) {
            String skillId = skill.getId();
            if (decidedSkillIds.contains(skillId)) {
                continue;
            }
            int current = Math.max(0, Objects.requireNonNullElse(
                character.getSelectedSkills().get(skill), 0));
            int cap = budget.skillCapFor(skill);
            int max = cap > 0
                ? Math.min(cap, current + budget.remaining())
                : current + budget.remaining();
            if (max <= current) {
                continue;
            }
            boolean ranked = budget.hasSkillRanks();
            ArrayList<DecisionOption> options = new ArrayList<>();
            for (int rank = 0; rank <= max; rank++) {
                int cost = Math.max(0, rank - current);
                String label;
                if (ranked) {
                    label = "Rank " + rank;
                } else {
                    label = rank == 0 ? "Not known" : "Known";
                }
                options.add(new DecisionOption(
                    "rank-" + rank,
                    label,
                    cost == 0 ? "No change." : "Costs " + cost + " point(s).",
                    true,
                    ""
                ));
            }
            return Optional.of(new DecisionRequest(
                "skill-" + skillId,
                KIND_ASSIGN_SKILL_RANK,
                ranked
                    ? "Set the rank for " + skill.getName() + "."
                    : "Decide whether the character knows " + skill.getName() + ".",
                skillId,
                1,
                1,
                options,
                revision
            ));
        }
        return Optional.empty();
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
        for (Map.Entry<Skill, Integer> entry : character.getSelectedSkills().entrySet()) {
            ranks.put(entry.getKey().getId(), entry.getValue());
        }
        return ranks;
    }
}
