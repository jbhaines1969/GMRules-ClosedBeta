package com.gamemaker.gmrules.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.ContractCapability;
import com.gamemaker.gmrules.contract.ContractCompatibility;
import com.gamemaker.gmrules.contract.ContractVersion;
import com.gamemaker.gmrules.contract.GameContract;
import org.junit.jupiter.api.Test;

/**
 * Downstream audit of the contract spine.
 *
 * <p>This consumer depends on core only. It asks what core can do, then reports
 * the answer. It reads no configuration flag and holds no formula.</p>
 */
class ContractSpineConsumerTest {

    @Test
    void consumerAsksForCapabilitiesAndDoesNoWork() {
        Game game = new Game("Audit Game");
        game.getAttackMethod().setDiceRolled(true);

        GameContract contract = game.contract();
        ContractCompatibility compatibility = contract.check(ContractVersion.CURRENT);

        assertTrue(compatibility.compatible());
        assertTrue(contract.supports(CapabilityIds.ATTACK_RESOLUTION));
        assertTrue(contract.supports(CapabilityIds.CATALOG));
    }

    @Test
    void unsupportedDomainIsRefusedWithReason() {
        GameContract contract = new Game("Audit Game").contract();

        ContractCapability initiative = contract
            .capability(CapabilityIds.INITIATIVE)
            .orElseThrow();
        assertEquals(ContractCapability.Status.UNSUPPORTED, initiative.status());
        assertFalse(initiative.reason().isBlank());
        assertFalse(contract.supports(CapabilityIds.INITIATIVE));
    }

    @Test
    void consumerReportsDecisionContract() {
        GameContract contract = new Game("Audit Game").contract();

        ContractCapability decisions = contract
            .capability(CapabilityIds.SESSION_DECISIONS)
            .orElseThrow();
        assertEquals(ContractCapability.Status.SUPPORTED, decisions.status());
        assertTrue(contract.supports(CapabilityIds.SESSION_CONTRIBUTIONS));
        assertTrue(contract.supports(CapabilityIds.SESSION_PERSISTENCE));
    }

    @Test
    void newerMinorVersionIsRefusedExplicitly() {
        GameContract contract = new Game("Audit Game").contract();
        ContractCompatibility result = contract.check(
            new ContractVersion(contract.version().major(), contract.version().minor() + 1)
        );

        assertFalse(result.compatible());
        assertFalse(result.reason().isBlank());
    }
}
