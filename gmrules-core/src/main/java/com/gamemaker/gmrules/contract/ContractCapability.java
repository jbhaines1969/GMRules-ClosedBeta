/*
 FILE CONTRACT (Non-Null):
 - All fields are non-null. Absent text becomes "".
 - The requires list is immutable and holds no null values.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.List;
import java.util.Objects;

/**
 * One capability a consumer can ask about before it acts.
 *
 * <p>A capability is a promise about core, not about configuration the consumer
 * must inspect. Core reports {@link Status#SUPPORTED} only when it can execute
 * the domain for the loaded Game. A data-only element that exists only for a
 * consumer to interpret is always {@link Status#UNSUPPORTED}.</p>
 */
public record ContractCapability(
    String id,
    int version,
    Status status,
    String reason,
    List<String> requires
) {

    public enum Status {
        SUPPORTED,
        UNSUPPORTED
    }

    public ContractCapability {
        id = Objects.toString(id, "").trim();
        reason = Objects.toString(reason, "").trim();
        requires = requires == null ? List.of() : List.copyOf(requires);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("A capability needs an id.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("A capability version starts at 1.");
        }
        if (status == Status.UNSUPPORTED && reason.isEmpty()) {
            throw new IllegalArgumentException("An unsupported capability needs a reason.");
        }
    }

    public static ContractCapability supported(String id, int version) {
        return new ContractCapability(id, version, Status.SUPPORTED, "", List.of());
    }

    public static ContractCapability supported(
        String id,
        int version,
        List<String> requires
    ) {
        return new ContractCapability(id, version, Status.SUPPORTED, "", requires);
    }

    public static ContractCapability unsupported(String id, int version, String reason) {
        return new ContractCapability(id, version, Status.UNSUPPORTED, reason, List.of());
    }

    public boolean isSupported() {
        return status == Status.SUPPORTED;
    }
}
