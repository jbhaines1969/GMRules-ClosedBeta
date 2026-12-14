/*
 FILE CONTRACT (Non-Null):
 - Collections are immutable and hold no null values.
 - Validation returns a rejection; it never throws for a bad answer.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A consumer's answer to one {@link DecisionRequest}.
 *
 * <p>The answer carries the revision it was built on. Core rejects an answer
 * from an older revision instead of applying it to changed state.</p>
 */
public record DecisionAnswer(
    String requestId,
    List<String> selections,
    Map<String, Integer> numbers,
    long basedOnRevision
) {

    public DecisionAnswer {
        requestId = Objects.toString(requestId, "").trim();
        List<String> safeSelections = new ArrayList<>();
        for (String selection : Objects.requireNonNullElse(selections, List.<String>of())) {
            String value = Objects.toString(selection, "").trim();
            if (!value.isEmpty()) {
                safeSelections.add(value);
            }
        }
        selections = List.copyOf(safeSelections);
        Map<String, Integer> safeNumbers = new HashMap<>();
        Map<String, Integer> source = Objects.requireNonNullElse(numbers, Map.<String, Integer>of());
        for (Map.Entry<String, Integer> entry : source.entrySet()) {
            String key = Objects.toString(entry.getKey(), "").trim();
            if (!key.isEmpty() && entry.getValue() != null) {
                safeNumbers.put(key, entry.getValue());
            }
        }
        numbers = Map.copyOf(safeNumbers);
        if (requestId.isEmpty()) {
            throw new IllegalArgumentException("An answer needs a request id.");
        }
        if (basedOnRevision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
    }

    public static DecisionAnswer of(String requestId, long basedOnRevision, String... selections) {
        return new DecisionAnswer(requestId, List.of(selections), Map.of(), basedOnRevision);
    }

    /**
     * Checks this answer against the open request and the current revision.
     *
     * @return empty when the answer is legal, otherwise the typed reason
     */
    public Optional<DecisionRejection> validateAgainst(
        DecisionRequest request,
        long currentRevision
    ) {
        if (!request.id().equals(requestId)) {
            return Optional.of(DecisionRejection.of(
                DecisionRejection.Reason.UNKNOWN_REQUEST,
                "No open decision has id " + requestId + ".",
                currentRevision
            ));
        }
        if (basedOnRevision != currentRevision) {
            return Optional.of(DecisionRejection.of(
                DecisionRejection.Reason.STALE_REVISION,
                "The answer was built on revision " + basedOnRevision
                    + " and the current revision is " + currentRevision + ".",
                currentRevision
            ));
        }
        Set<String> unique = new LinkedHashSet<>(selections);
        if (unique.size() != selections.size()) {
            return Optional.of(DecisionRejection.of(
                DecisionRejection.Reason.DUPLICATE_SELECTION,
                "The same option was selected more than once.",
                currentRevision
            ));
        }
        Map<String, DecisionOption> byId = new HashMap<>();
        for (DecisionOption option : request.options()) {
            byId.put(option.id(), option);
        }
        for (String selection : selections) {
            DecisionOption option = byId.get(selection);
            if (option == null) {
                return Optional.of(DecisionRejection.of(
                    DecisionRejection.Reason.UNKNOWN_OPTION,
                    "Option " + selection + " is not part of decision " + request.id() + ".",
                    currentRevision
                ));
            }
            if (!option.available()) {
                return Optional.of(DecisionRejection.of(
                    DecisionRejection.Reason.UNAVAILABLE_OPTION,
                    "Option " + selection + " is not legal now: "
                        + option.unavailableReason(),
                    currentRevision
                ));
            }
        }
        if (selections.size() < request.minSelections()
            || selections.size() > request.maxSelections()) {
            return Optional.of(DecisionRejection.of(
                DecisionRejection.Reason.SELECTION_COUNT,
                "Decision " + request.id() + " needs between "
                    + request.minSelections() + " and " + request.maxSelections()
                    + " selections and received " + selections.size() + ".",
                currentRevision
            ));
        }
        return Optional.empty();
    }
}
