/*
 FILE CONTRACT (Non-Null):
 - No null fields. An absent pending decision or chosen set is Optional.
 - Dice rolls come only from the supplied RollTape, so a run is replayable.
 - A refused answer changes no field.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.session;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameDiagnostic;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod;
import com.gamemaker.gmrules.GameMechanics.AttributeGenerationMethod.DiceTerm;
import com.gamemaker.gmrules.contract.ContractEvent;
import com.gamemaker.gmrules.contract.ContractEventLog;
import com.gamemaker.gmrules.contract.Contribution;
import com.gamemaker.gmrules.contract.ContributionLedger;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOption;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRejection;
import com.gamemaker.gmrules.contract.DecisionRequest;
import com.gamemaker.gmrules.contract.FinalisationReport;
import com.gamemaker.gmrules.contract.GenerationReceipt;
import com.gamemaker.gmrules.contract.LifecycleState;
import com.gamemaker.gmrules.contract.RollTape;
import com.gamemaker.gmrules.contract.SessionDocument;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Core-owned Attribute generation, driven by decisions.
 *
 * <p>The session executes the generation type the Game declares. With
 * {@code dice} it rolls the declared number of score sets through the supplied
 * {@link RollTape}, asks which set to keep when there is more than one, then asks
 * one placement decision per Attribute. With {@code point-buy} it asks one value
 * per Attribute and spends the Game's point budget. In both modes core validates
 * every answer, records a {@link Contribution}, and decides when the result may
 * be finalised. The consumer supplies choices only.</p>
 */
public final class AttributeGenerationSession {

    /** Generation type: roll a score set, or several sets, from dice. */
    public static final String TYPE_DICE = "dice";

    /** Generation type: spend a point budget on value increases. */
    public static final String TYPE_POINT_BUY = "point-buy";

    /** Decision kind for choosing one rolled score set. */
    public static final String KIND_CHOOSE_SET = "choose-set";

    /** Decision kind for placing one rolled score on one Attribute. */
    public static final String KIND_ASSIGN_SCORE = "assign-score";

    /** Decision kind for choosing a point-buy value for one Attribute. */
    public static final String KIND_ASSIGN_VALUE = "assign-value";

    private enum Mode {
        DICE,
        POINT_BUY
    }

    private final Game game;
    private final Mode mode;
    private final List<Attribute> attributes;
    private final List<List<Integer>> sets;
    private final int baseValue;
    private final int minValue;
    private final int maxValue;
    private final int minimumPointsToSpend;
    private final Map<String, Integer> assigned = new LinkedHashMap<>();
    private final Set<Integer> usedScores = new LinkedHashSet<>();

    private OptionalInt chosenSet = OptionalInt.empty();
    private int pointsSpent = 0;
    private int pointsRemaining = 0;
    private ContributionLedger ledger = ContributionLedger.EMPTY;
    private ContractEventLog events = ContractEventLog.EMPTY;
    private long revision = 0;
    private Optional<DecisionRequest> pending = Optional.empty();
    private LifecycleState state = LifecycleState.OPEN;
    private FinalisationReport report = new FinalisationReport(
        LifecycleState.OPEN, 0, List.of(), "");

    private AttributeGenerationSession(
        Game game,
        Mode mode,
        List<Attribute> attributes,
        List<List<Integer>> sets,
        int baseValue,
        int minValue,
        int maxValue,
        int minimumPointsToSpend,
        int pointsRemaining
    ) {
        this.game = game;
        this.mode = mode;
        this.attributes = attributes;
        this.sets = sets;
        this.baseValue = baseValue;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.minimumPointsToSpend = minimumPointsToSpend;
        this.pointsRemaining = pointsRemaining;
        if (sets.size() == 1) {
            this.chosenSet = OptionalInt.of(0);
        }
    }

    /** Starts a session for the generation type the Game declares. */
    public static AttributeGenerationSession start(Game game, RollTape tape) {
        Game safeGame = Objects.requireNonNull(game, "A Game is required.");
        RollTape safeTape = Objects.requireNonNull(tape, "A roll tape is required.");

        AttributeGenerationMethod method = safeGame.getAttributeGenerationMethod();
        String declared = Objects.toString(method.getGenerationType(), "").trim();
        String type = declared.toLowerCase(Locale.ROOT).replace('_', '-');
        Mode mode;
        if (TYPE_DICE.equals(type)) {
            mode = Mode.DICE;
        } else if (TYPE_POINT_BUY.equals(type) || "pointbuy".equals(type)) {
            mode = Mode.POINT_BUY;
        } else {
            throw new IllegalStateException(
                "This session executes dice and point-buy generation; the Game declares '"
                    + declared + "'."
            );
        }

        List<Attribute> attributes = List.copyOf(safeGame.getAttributesInAssignmentOrder());
        if (attributes.isEmpty()) {
            throw new IllegalStateException("The Game has no Attributes to generate.");
        }

        List<List<Integer>> sets;
        int baseValue;
        int minValue;
        int maxValue;
        int minimumSpend;
        int remainingPoints;
        if (mode == Mode.DICE) {
            int setCount = Math.max(1, method.getNumberOfSets());
            sets = rollSets(method, attributes.size(), setCount, safeTape);
            baseValue = 0;
            minValue = 0;
            maxValue = 0;
            minimumSpend = 0;
            remainingPoints = 0;
        } else {
            sets = List.of();
            baseValue = method.getBaseAttributeValue();
            minValue = method.getMinAttributeValue();
            maxValue = method.getMaxAttributeValue();
            minimumSpend = Math.max(0, method.getMinimumPointsToSpend());
            remainingPoints = Math.max(0, method.getBasePoints());
        }

        AttributeGenerationSession session = new AttributeGenerationSession(
            safeGame, mode, attributes, sets, baseValue, minValue, maxValue,
            minimumSpend, remainingPoints);
        session.events = session.events
            .append(0, ContractEvent.Kind.LIFECYCLE, "SESSION_STARTED", "",
                "Attribute generation started (" + type + ").");
        if (mode == Mode.DICE) {
            session.events = session.events.append(
                0, ContractEvent.Kind.VALUE, "SCORES_GENERATED", "", "Sets: " + sets);
        } else {
            session.events = session.events.append(
                0, ContractEvent.Kind.VALUE, "POINT_BUDGET_SET", "",
                "Budget: " + remainingPoints + " points; base value " + baseValue + ".");
        }
        session.pending = session.pendingRequest();
        session.events = session.appendRequest(session.events, session.pending, 0);
        return session;
    }

    /**
     * Saves the session as a durable document.
     *
     * @throws IllegalStateException when the session is already finalised
     */
    public SessionDocument document() {
        if (state != LifecycleState.OPEN) {
            throw new IllegalStateException(
                "Only an open session can be saved; this session is " + state + "."
            );
        }
        return SessionDocument.of(
            com.gamemaker.gmrules.contract.ContractVersion.CURRENT,
            game.rulesRevision(),
            generationType(),
            sets,
            chosenSet.isPresent() ? chosenSet.getAsInt() : -1,
            usedScores,
            assigned,
            pointsSpent,
            pointsRemaining,
            revision,
            ledger,
            events
        );
    }

    /**
     * Issues the generation receipt for a finalised session.
     *
     * <p>The receipt records the Game, the generation type, the rolled sets, the
     * kept set, the final Attribute values, the point counters, the revision,
     * and the contribution ledger.</p>
     *
     * @throws IllegalStateException when the session is not finalised
     */
    public GenerationReceipt receipt() {
        if (state != LifecycleState.FINALISED) {
            throw new IllegalStateException(
                "Only a finalised session can issue a receipt; this session is "
                    + state + "."
            );
        }
        return new GenerationReceipt(
            GenerationReceipt.FORMAT_VERSION,
            com.gamemaker.gmrules.contract.ContractVersion.CURRENT,
            game.rulesRevision(),
            generationType(),
            sets,
            chosenSet.isPresent() ? chosenSet.getAsInt() : -1,
            assigned,
            pointsSpent,
            pointsRemaining,
            revision,
            ledger
        );
    }

    /**
     * Rebuilds a session from a saved document.
     *
     * <p>The document must belong to this Game version and must be readable by
     * this contract version. Otherwise core refuses rather than guessing.</p>
     */
    public static AttributeGenerationSession resume(
        Game game,
        RollTape tape,
        SessionDocument document
    ) {
        Game safeGame = Objects.requireNonNull(game, "A Game is required.");
        Objects.requireNonNull(tape, "A roll tape is required.");
        SessionDocument doc = Objects.requireNonNull(document, "A session document is required.");

        String refusal = doc.refusalReason(safeGame);
        if (!refusal.isEmpty()) {
            throw new IllegalStateException(refusal);
        }

        AttributeGenerationMethod method = safeGame.getAttributeGenerationMethod();
        String declared = normalise(method.getGenerationType());
        String saved = normalise(doc.generationType());
        if (!declared.equals(saved)) {
            throw new IllegalStateException(
                "The session is " + saved + " and the Game declares " + declared + "."
            );
        }
        Mode mode = TYPE_POINT_BUY.equals(declared) ? Mode.POINT_BUY : Mode.DICE;

        List<Attribute> attributes = List.copyOf(safeGame.getAttributesInAssignmentOrder());
        if (attributes.isEmpty()) {
            throw new IllegalStateException("The Game has no Attributes to generate.");
        }
        java.util.Set<String> known = new java.util.HashSet<>();
        for (Attribute attribute : attributes) {
            known.add(attribute.getId());
        }
        for (String id : doc.assigned().keySet()) {
            if (!known.contains(id)) {
                throw new IllegalStateException(
                    "The session assigns Attribute " + id
                        + ", which this Game does not have."
                );
            }
        }

        int baseValue = 0;
        int minValue = 0;
        int maxValue = 0;
        int minimumSpend = 0;
        if (mode == Mode.POINT_BUY) {
            baseValue = method.getBaseAttributeValue();
            minValue = method.getMinAttributeValue();
            maxValue = method.getMaxAttributeValue();
            minimumSpend = Math.max(0, method.getMinimumPointsToSpend());
        }

        AttributeGenerationSession session = new AttributeGenerationSession(
            safeGame, mode, attributes, doc.sets(), baseValue, minValue, maxValue,
            minimumSpend, doc.pointsRemaining());
        session.assigned.putAll(doc.assigned());
        session.usedScores.addAll(doc.usedScores());
        session.chosenSet = doc.chosenSetIndex() >= 0
            ? OptionalInt.of(doc.chosenSetIndex())
            : OptionalInt.empty();
        session.pointsSpent = doc.pointsSpent();
        session.revision = doc.revision();
        session.ledger = doc.ledger();
        session.events = doc.events();
        session.pending = session.pendingRequest();
        return session;
    }

    public long revision() {
        return revision;
    }

    public LifecycleState state() {
        return state;
    }

    /** Generation type in use: {@link #TYPE_DICE} or {@link #TYPE_POINT_BUY}. */
    public String generationType() {
        return mode == Mode.DICE ? TYPE_DICE : TYPE_POINT_BUY;
    }

    /** Every rolled score set, in order. Empty for point-buy. */
    public List<List<Integer>> generatedSets() {
        return sets;
    }

    /** The kept score set, or an empty list before the consumer chooses one. */
    public List<Integer> generatedScores() {
        return currentScores();
    }

    /** The kept set index, when the sets have been reduced to one. */
    public OptionalInt chosenSetIndex() {
        return chosenSet;
    }

    public int pointsSpent() {
        return pointsSpent;
    }

    public int pointsRemaining() {
        return pointsRemaining;
    }

    public Optional<DecisionRequest> pendingDecision() {
        return pending;
    }

    public ContributionLedger ledger() {
        return ledger;
    }

    public ContractEventLog events() {
        return events;
    }

    /** Attribute values placed so far, keyed by Attribute id. Immutable. */
    public Map<String, Integer> assignedValues() {
        return Map.copyOf(assigned);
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

        if (KIND_CHOOSE_SET.equals(request.kind())) {
            return chooseSet(request, optionId);
        }
        if (KIND_ASSIGN_VALUE.equals(request.kind())) {
            return assignPointValue(request, optionId);
        }
        return placeScore(request, optionId);
    }

    /** Finalises the current state. The call is safe to repeat. */
    public FinalisationReport finalise() {
        if (state != LifecycleState.OPEN) {
            return report;
        }
        List<GameDiagnostic> blockers = new ArrayList<>();
        if (mode == Mode.DICE && chosenSet.isEmpty()) {
            blockers.add(new GameDiagnostic(
                "SCORE_SET_UNCHOSEN",
                GameDiagnostic.Severity.ERROR,
                "No score set has been chosen."
            ));
        }
        for (Attribute attribute : attributes) {
            if (!assigned.containsKey(attribute.getId())) {
                blockers.add(new GameDiagnostic(
                    "ATTRIBUTE_UNASSIGNED",
                    GameDiagnostic.Severity.ERROR,
                    "Attribute " + attribute.getName() + " has no value."
                ));
            }
        }
        if (mode == Mode.POINT_BUY && pointsSpent < minimumPointsToSpend) {
            blockers.add(new GameDiagnostic(
                "POINTS_UNSPENT",
                GameDiagnostic.Severity.ERROR,
                "The Game requires at least " + minimumPointsToSpend
                    + " points spent; " + pointsSpent + " were spent."
            ));
        }
        report = blockers.isEmpty()
            ? FinalisationReport.finalised(revision)
            : FinalisationReport.blocked(
                revision,
                blockers,
                "Every Attribute must receive a legal value before finalisation."
            );
        state = report.state();
        events = events.append(
            revision,
            ContractEvent.Kind.LIFECYCLE,
            report.finalised() ? "SESSION_FINALISED" : "SESSION_BLOCKED",
            "",
            report.finalised() ? "Attribute generation finalised." : report.reason()
        );
        return report;
    }

    private DecisionOutcome chooseSet(DecisionRequest request, String optionId) {
        int setIndex;
        try {
            setIndex = Integer.parseInt(optionId.substring("set-".length()));
        } catch (NumberFormatException error) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Option " + optionId + " is not a score set.",
                revision
            ));
        }
        if (setIndex < 0 || setIndex >= sets.size()) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Score set " + optionId + " is not available.",
                revision
            ));
        }
        chosenSet = OptionalInt.of(setIndex);
        ledger = ledger.apply(Contribution.selected(
            "c-score-set",
            "attribute-generation",
            request.id(),
            optionId,
            setIndex,
            List.of(),
            revision
        )).ledger();
        revision++;
        events = events.append(
            revision,
            ContractEvent.Kind.DECISION,
            "SET_CHOSEN",
            request.id(),
            "Set " + (setIndex + 1) + " = " + sets.get(setIndex)
        );
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(
            revision,
            pending.map(List::of).orElse(List.of())
        );
    }

    private DecisionOutcome assignPointValue(DecisionRequest request, String optionId) {
        int value;
        try {
            value = Integer.parseInt(optionId.substring("value-".length()));
        } catch (NumberFormatException error) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Option " + optionId + " is not a value.",
                revision
            ));
        }
        int cost = pointCost(value);
        if (cost < 0 || cost > pointsRemaining) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNAVAILABLE_OPTION,
                "Value " + value + " costs " + Math.max(0, cost)
                    + " points and " + pointsRemaining + " remain.",
                revision
            ));
        }
        Attribute attribute = nextUnassigned();
        if (attribute == null) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_REQUEST,
                "Every Attribute already has a value.",
                revision
            ));
        }
        ledger = ledger.apply(Contribution.selected(
            "c-" + attribute.getId(),
            attribute.getId(),
            request.id(),
            optionId,
            value,
            List.of(),
            revision
        )).ledger();
        assigned.put(attribute.getId(), value);
        pointsSpent += cost;
        pointsRemaining -= cost;
        revision++;
        events = events.append(
            revision,
            ContractEvent.Kind.DECISION,
            "DECISION_ACCEPTED",
            request.id(),
            attribute.getName() + " = " + value + " (" + cost + " points)"
        );
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(
            revision,
            pending.map(List::of).orElse(List.of())
        );
    }

    private DecisionOutcome placeScore(DecisionRequest request, String optionId) {
        int scoreIndex;
        try {
            scoreIndex = Integer.parseInt(optionId.substring("score-".length()));
        } catch (NumberFormatException error) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Option " + optionId + " is not a score.",
                revision
            ));
        }
        List<Integer> scores = currentScores();
        if (scoreIndex < 0 || scoreIndex >= scores.size() || usedScores.contains(scoreIndex)) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_OPTION,
                "Score " + optionId + " is no longer available.",
                revision
            ));
        }
        Attribute attribute = nextUnassigned();
        if (attribute == null) {
            return DecisionOutcome.refused(revision, DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_REQUEST,
                "Every Attribute already has a score.",
                revision
            ));
        }
        int value = scores.get(scoreIndex);
        ledger = ledger.apply(Contribution.selected(
            "c-" + attribute.getId(),
            attribute.getId(),
            request.id(),
            optionId,
            value,
            List.of(),
            revision
        )).ledger();
        assigned.put(attribute.getId(), value);
        usedScores.add(scoreIndex);
        revision++;
        events = events.append(
            revision,
            ContractEvent.Kind.DECISION,
            "DECISION_ACCEPTED",
            request.id(),
            attribute.getName() + " = " + value
        );
        pending = pendingRequest();
        events = appendRequest(events, pending, revision);
        return DecisionOutcome.accepted(
            revision,
            pending.map(List::of).orElse(List.of())
        );
    }

    private ContractEventLog appendRequest(
        ContractEventLog log,
        Optional<DecisionRequest> request,
        long atRevision
    ) {
        if (request.isEmpty()) {
            return log;
        }
        return log.append(
            atRevision,
            ContractEvent.Kind.DECISION,
            "DECISION_REQUESTED",
            request.get().id(),
            request.get().prompt()
        );
    }

    private Optional<DecisionRequest> pendingRequest() {
        if (mode == Mode.POINT_BUY) {
            return pendingPointRequest();
        }
        if (chosenSet.isEmpty()) {
            List<DecisionOption> options = new ArrayList<>();
            for (int index = 0; index < sets.size(); index++) {
                options.add(DecisionOption.of(
                    "set-" + index,
                    "Set " + (index + 1) + ": " + join(sets.get(index))
                ));
            }
            return Optional.of(new DecisionRequest(
                "choose-score-set",
                KIND_CHOOSE_SET,
                "Choose one rolled score set.",
                "attribute-generation",
                1,
                1,
                options,
                revision
            ));
        }
        Attribute attribute = nextUnassigned();
        if (attribute == null) {
            return Optional.empty();
        }
        List<Integer> scores = currentScores();
        List<DecisionOption> options = new ArrayList<>();
        for (int index = 0; index < scores.size(); index++) {
            if (usedScores.contains(index)) {
                continue;
            }
            int score = scores.get(index);
            if (!withinBounds(attribute, score)) {
                continue;
            }
            options.add(DecisionOption.of("score-" + index, String.valueOf(score)));
        }
        if (options.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DecisionRequest(
            "assign-" + attribute.getId(),
            KIND_ASSIGN_SCORE,
            "Choose a score for " + attribute.getName() + ".",
            attribute.getId(),
            1,
            1,
            options,
            revision
        ));
    }

    private Optional<DecisionRequest> pendingPointRequest() {
        Attribute attribute = nextUnassigned();
        if (attribute == null) {
            return Optional.empty();
        }
        int low = Math.max(baseValue, minValue);
        int high = Math.max(low, maxValue > 0 ? maxValue : low);
        List<DecisionOption> options = new ArrayList<>();
        for (int value = low; value <= high; value++) {
            int cost = pointCost(value);
            if (cost < 0) {
                continue;
            }
            String label = String.valueOf(value);
            if (cost > pointsRemaining) {
                options.add(DecisionOption.unavailable(
                    "value-" + value,
                    label,
                    "Costs " + cost + " points; " + pointsRemaining + " remain."
                ));
            } else {
                options.add(new DecisionOption(
                    "value-" + value,
                    label,
                    cost == 0 ? "No cost" : cost + " points",
                    true,
                    ""
                ));
            }
        }
        if (options.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DecisionRequest(
            "choose-" + attribute.getId(),
            KIND_ASSIGN_VALUE,
            "Choose a value for " + attribute.getName() + ".",
            attribute.getId(),
            1,
            1,
            options,
            revision
        ));
    }

    private int pointCost(int value) {
        if (value == baseValue) {
            return 0;
        }
        if (value < baseValue) {
            return -1;
        }
        return game.getAttributeGenerationMethod().getPointCost(value);
    }

    private List<Integer> currentScores() {
        return chosenSet.isPresent() ? sets.get(chosenSet.getAsInt()) : List.of();
    }

    private Attribute nextUnassigned() {
        for (Attribute attribute : attributes) {
            if (!assigned.containsKey(attribute.getId())) {
                return attribute;
            }
        }
        return null;
    }

    private static String normalise(String type) {
        String value = Objects.toString(type, "").trim().toLowerCase(Locale.ROOT)
            .replace('_', '-');
        return "pointbuy".equals(value) ? TYPE_POINT_BUY : value;
    }

    private static String join(List<Integer> values) {
        StringBuilder text = new StringBuilder();
        for (int value : values) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(value);
        }
        return text.toString();
    }

    private static boolean withinBounds(Attribute attribute, int score) {
        int min = attribute.getMinValue();
        int max = attribute.getMaxValue();
        if (min > 0 && score < min) {
            return false;
        }
        return max <= 0 || score <= max;
    }

    private static List<List<Integer>> rollSets(
        AttributeGenerationMethod method,
        int attributeCount,
        int setCount,
        RollTape tape
    ) {
        List<DiceTerm> terms = method.getDiceTerms();
        if (terms.isEmpty()) {
            throw new IllegalStateException("The Game declares no Attribute dice terms.");
        }
        List<List<Integer>> rolled = new ArrayList<>();
        for (int setIndex = 0; setIndex < setCount; setIndex++) {
            List<Integer> values = new ArrayList<>();
            for (int attributeIndex = 0; attributeIndex < attributeCount; attributeIndex++) {
                int total = 0;
                for (DiceTerm term : terms) {
                    total += rollTerm(term, tape);
                }
                values.add(total);
            }
            rolled.add(List.copyOf(values));
        }
        return List.copyOf(rolled);
    }

    private static int rollTerm(DiceTerm term, RollTape tape) {
        int sides = term.getSides();
        if (sides < 1) {
            throw new IllegalStateException("An Attribute die term has no sides.");
        }
        int count = Math.max(1, term.getCount());
        List<Integer> dice = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            dice.add(rollOne(sides, term, tape));
        }
        dice.sort(Integer::compareTo);
        for (int index = 0; index < Math.min(term.getDropLowest(), dice.size()); index++) {
            dice.remove(0);
        }
        for (int index = 0; index < Math.min(term.getDropHighest(), dice.size()); index++) {
            dice.remove(dice.size() - 1);
        }
        if (dice.isEmpty()) {
            throw new IllegalStateException("An Attribute die term drops every die.");
        }
        int sum = 0;
        for (int value : dice) {
            sum += value;
        }
        return sum + term.getFlatModifier();
    }

    private static int rollOne(int sides, DiceTerm term, RollTape tape) {
        int value = tape.roll(sides);
        int guard = 0;
        while (term.getIgnoredFaces().contains(value) && guard < 10) {
            value = tape.roll(sides);
            guard++;
        }
        return value;
    }
}
