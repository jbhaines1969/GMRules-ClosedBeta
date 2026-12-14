/*
 FILE CONTRACT (Non-Null):
 - Both versions are always present.
 - A reason is always present; a compatible result carries "".
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.Objects;

/**
 * Result of comparing what a consumer needs with what this build of core serves.
 *
 * <p>An incompatible answer is explicit and carries a reason. Core never
 * degrades silently to a guessed behaviour.</p>
 */
public record ContractCompatibility(
    boolean compatible,
    ContractVersion required,
    ContractVersion available,
    String reason
) {

    public ContractCompatibility {
        required = Objects.requireNonNullElse(required, ContractVersion.CURRENT);
        available = Objects.requireNonNullElse(available, ContractVersion.CURRENT);
        reason = Objects.toString(reason, "");
        if (!compatible && reason.isEmpty()) {
            throw new IllegalArgumentException("An incompatible result needs a reason.");
        }
    }

    public static ContractCompatibility compatible(
        ContractVersion required,
        ContractVersion available
    ) {
        return new ContractCompatibility(true, required, available, "");
    }

    public static ContractCompatibility incompatible(
        ContractVersion required,
        ContractVersion available,
        String reason
    ) {
        return new ContractCompatibility(false, required, available, reason);
    }
}
