/*
 FILE CONTRACT (Non-Null):
 - All text fields are non-null. The option list is immutable and holds no nulls.
 - A request always allows at least one selection unless maxSelections is zero.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A question core asks the consumer during generation or combat.
 *
 * <p>The request owns the legal options, the number of selections, and the
 * revision it belongs to. A consumer answers with option ids. It does not add,
 * remove, rank, or price options.</p>
 */
public record DecisionRequest(
    String id,
    String kind,
    String prompt,
    String ownerElementId,
    int minSelections,
    int maxSelections,
    List<DecisionOption> options,
    long requestedAtRevision
) {

    public DecisionRequest {
        id = Objects.toString(id, "").trim();
        kind = Objects.toString(kind, "").trim();
        prompt = Objects.toString(prompt, "");
        ownerElementId = Objects.toString(ownerElementId, "").trim();
        List<DecisionOption> safeOptions = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DecisionOption option : Objects.requireNonNullElse(options, List.<DecisionOption>of())) {
            if (option == null) {
                continue;
            }
            if (!seen.add(option.id())) {
                throw new IllegalArgumentException(
                    "Duplicate decision option id: " + option.id()
                );
            }
            safeOptions.add(option);
        }
        options = List.copyOf(safeOptions);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("A decision request needs an id.");
        }
        if (kind.isEmpty()) {
            throw new IllegalArgumentException("A decision request needs a kind.");
        }
        if (minSelections < 0 || maxSelections < minSelections) {
            throw new IllegalArgumentException(
                "Selection bounds are invalid for decision " + id + "."
            );
        }
        if (maxSelections > options.size()) {
            throw new IllegalArgumentException(
                "Selection maximum exceeds the options for decision " + id + "."
            );
        }
        if (requestedAtRevision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
    }

    /** True when the answer must select at least one option. */
    public boolean requiresSelection() {
        return minSelections > 0;
    }

    public List<String> optionIds() {
        List<String> ids = new ArrayList<>();
        for (DecisionOption option : options) {
            ids.add(option.id());
        }
        return List.copyOf(ids);
    }
}
