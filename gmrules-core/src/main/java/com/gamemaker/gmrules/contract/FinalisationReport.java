/*
 FILE CONTRACT (Non-Null):
 - The diagnostics list is immutable and holds no null values.
 - A blocked report carries a reason or at least one diagnostic.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import com.gamemaker.gmrules.GameDiagnostic;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Core's answer when a consumer asks to finalise.
 *
 * <p>Only core decides whether the result is complete and legal. A blocked
 * report lists the typed diagnostics that prevent finalisation.</p>
 */
public record FinalisationReport(
    LifecycleState state,
    long revision,
    List<GameDiagnostic> blockers,
    String reason
) {

    public FinalisationReport {
        state = Objects.requireNonNullElse(state, LifecycleState.OPEN);
        List<GameDiagnostic> safeBlockers = new ArrayList<>();
        for (GameDiagnostic blocker : Objects.requireNonNullElse(blockers, List.<GameDiagnostic>of())) {
            if (blocker != null) {
                safeBlockers.add(blocker);
            }
        }
        blockers = List.copyOf(safeBlockers);
        reason = Objects.toString(reason, "").trim();
        if (revision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
        if (state == LifecycleState.FINALISED && !blockers.isEmpty()) {
            throw new IllegalArgumentException("A finalised report cannot carry blockers.");
        }
        if (state == LifecycleState.INVALID && blockers.isEmpty() && reason.isEmpty()) {
            throw new IllegalArgumentException("An invalid report needs a reason or blockers.");
        }
    }

    public static FinalisationReport finalised(long revision) {
        return new FinalisationReport(LifecycleState.FINALISED, revision, List.of(), "");
    }

    public static FinalisationReport blocked(
        long revision,
        List<GameDiagnostic> blockers,
        String reason
    ) {
        return new FinalisationReport(LifecycleState.INVALID, revision, blockers, reason);
    }

    public boolean finalised() {
        return state == LifecycleState.FINALISED;
    }
}
