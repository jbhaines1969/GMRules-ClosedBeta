/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Absent text becomes "".
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.Objects;

/**
 * The exact Game a saved character or session belongs to.
 *
 * <p>A character records this when it is created. Loading it against another
 * Game, or against another version of the same Game, is an explicit mismatch
 * rather than a silent reinterpretation.</p>
 */
public record RulesRevision(
    String gameId,
    String gameName,
    String gameVersion,
    ContractVersion contractVersion
) {

    public RulesRevision {
        gameId = Objects.toString(gameId, "").trim();
        gameName = Objects.toString(gameName, "");
        gameVersion = Objects.toString(gameVersion, "").trim();
        contractVersion = Objects.requireNonNullElse(contractVersion, ContractVersion.CURRENT);
        if (gameId.isEmpty()) {
            throw new IllegalArgumentException("A rules revision needs a Game id.");
        }
    }

    /** True when both revisions name the same Game and the same Game version. */
    public boolean matches(RulesRevision other) {
        if (other == null) {
            return false;
        }
        return gameId.equals(other.gameId()) && gameVersion.equals(other.gameVersion());
    }

    public String describe() {
        String version = gameVersion.isEmpty() ? "unversioned" : gameVersion;
        return gameName + " [" + gameId + "] " + version
            + " (contract " + contractVersion.describe() + ")";
    }
}
