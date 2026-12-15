/*
 FILE CONTRACT (Non-Null):
 - No null fields; both values are primitives.
 - A version is always present.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

/**
 * Version of the consumer-facing Game contract.
 *
 * <p>A consumer states the version it needs. Core answers whether it can serve
 * that version. The major number changes when an existing operation changes
 * meaning or disappears. The minor number grows when operations are added.</p>
 */
public record ContractVersion(int major, int minor) {

    /** The contract version this build of core publishes. */
    public static final ContractVersion CURRENT = new ContractVersion(1, 15);

    public ContractVersion {
        if (major < 0 || minor < 0) {
            throw new IllegalArgumentException("Contract version parts cannot be negative.");
        }
    }

    /**
     * True when core at this version can serve a consumer that requires
     * {@code required}. A consumer may require an older minor of the same major
     * version, because additions do not remove earlier operations.
     */
    public boolean serves(ContractVersion required) {
        return required.major == major && required.minor <= minor;
    }

    public String describe() {
        return major + "." + minor;
    }
}
