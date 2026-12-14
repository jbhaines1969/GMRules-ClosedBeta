/*
 FILE CONTRACT (Non-Null):
 - Fields are immutable and non-null. Lookup of an unknown id returns Optional.empty().
 - The capability list is sorted by id and holds no duplicates.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The published, transport-neutral view of what core can do for one Game.
 *
 * <p>A consumer reads this before it acts, then asks core for results. It never
 * reads configuration flags to choose mechanics. A capability is
 * {@link ContractCapability.Status#SUPPORTED} only when core executes that
 * domain for the loaded Game.</p>
 */
public final class GameContract {

    private final ContractVersion version;
    private final List<ContractCapability> capabilities;
    private final Map<String, ContractCapability> byId;

    private GameContract(ContractVersion version, Collection<ContractCapability> values) {
        this.version = Objects.requireNonNullElse(version, ContractVersion.CURRENT);
        List<ContractCapability> sorted = new ArrayList<>();
        Map<String, ContractCapability> index = new LinkedHashMap<>();
        for (ContractCapability capability : Objects.requireNonNullElse(values, List.<ContractCapability>of())) {
            if (capability == null) {
                continue;
            }
            if (index.putIfAbsent(capability.id(), capability) != null) {
                throw new IllegalArgumentException(
                    "Duplicate capability id: " + capability.id()
                );
            }
            sorted.add(capability);
        }
        sorted.sort(Comparator.comparing(ContractCapability::id));
        this.capabilities = List.copyOf(sorted);
        this.byId = Map.copyOf(index);
    }

    public static GameContract of(
        ContractVersion version,
        Collection<ContractCapability> capabilities
    ) {
        return new GameContract(version, capabilities);
    }

    public ContractVersion version() {
        return version;
    }

    /** Every capability, sorted by id. Immutable. */
    public List<ContractCapability> capabilities() {
        return capabilities;
    }

    public Optional<ContractCapability> capability(String id) {
        String key = Objects.toString(id, "").trim();
        return Optional.ofNullable(byId.get(key));
    }

    public boolean supports(String id) {
        return capability(id).map(ContractCapability::isSupported).orElse(false);
    }

    /** Ids of the capabilities core can execute for this Game, sorted. */
    public List<String> supportedIds() {
        List<String> ids = new ArrayList<>();
        for (ContractCapability capability : capabilities) {
            if (capability.isSupported()) {
                ids.add(capability.id());
            }
        }
        return List.copyOf(ids);
    }

    /**
     * Answers whether this contract can serve a consumer that requires
     * {@code required}. A mismatch is explicit and carries a reason.
     */
    public ContractCompatibility check(ContractVersion required) {
        ContractVersion need = Objects.requireNonNullElse(required, ContractVersion.CURRENT);
        if (need.major() != version.major()) {
            return ContractCompatibility.incompatible(
                need,
                version,
                "Core publishes contract " + version.describe()
                    + " and cannot serve major version " + need.major() + "."
            );
        }
        if (need.minor() > version.minor()) {
            return ContractCompatibility.incompatible(
                need,
                version,
                "Core publishes contract " + version.describe()
                    + " and cannot serve the newer minor version "
                    + need.describe() + "."
            );
        }
        return ContractCompatibility.compatible(need, version);
    }
}
