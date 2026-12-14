package com.gamemaker.gmrules.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.Game;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for the published contract spine. */
class GameContractTest {

    @Test
    void versionServesSameMajorUpToPublishedMinor() {
        ContractVersion published = new ContractVersion(1, 3);
        assertTrue(published.serves(new ContractVersion(1, 3)));
        assertTrue(published.serves(new ContractVersion(1, 1)));
        assertFalse(published.serves(new ContractVersion(1, 4)));
        assertFalse(published.serves(new ContractVersion(2, 0)));
    }

    @Test
    void negativeVersionPartIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ContractVersion(-1, 0));
    }

    @Test
    void incompatibleAnswerCarriesReason() {
        GameContract contract = GameContract.of(
            new ContractVersion(1, 0),
            List.of(ContractCapability.supported(CapabilityIds.CATALOG, 1))
        );

        ContractCompatibility same = contract.check(new ContractVersion(1, 0));
        assertTrue(same.compatible());
        assertEquals("", same.reason());

        ContractCompatibility newer = contract.check(new ContractVersion(1, 1));
        assertFalse(newer.compatible());
        assertFalse(newer.reason().isEmpty());

        ContractCompatibility otherMajor = contract.check(new ContractVersion(2, 0));
        assertFalse(otherMajor.compatible());
        assertFalse(otherMajor.reason().isEmpty());
    }

    @Test
    void duplicateCapabilityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> GameContract.of(
            ContractVersion.CURRENT,
            List.of(
                ContractCapability.supported(CapabilityIds.CATALOG, 1),
                ContractCapability.supported(CapabilityIds.CATALOG, 1)
            )
        ));
    }

    @Test
    void unsupportedCapabilityRequiresReason() {
        assertThrows(IllegalArgumentException.class, () ->
            new ContractCapability(
                CapabilityIds.SAVES,
                1,
                ContractCapability.Status.UNSUPPORTED,
                "  ",
                List.of()
            ));
    }

    @Test
    void capabilitiesAreSortedAndImmutable() {
        GameContract contract = new Game().contract();
        List<String> ids = contract.capabilities().stream()
            .map(ContractCapability::id)
            .toList();
        List<String> sorted = ids.stream().sorted().toList();
        assertEquals(sorted, ids);
        assertEquals(ids.size(), ids.stream().distinct().count());
        assertThrows(UnsupportedOperationException.class, () ->
            contract.capabilities().add(ContractCapability.supported("x", 1)));
    }

    @Test
    void defaultGameReportsCoreExecutableDomains() {
        Game game = new Game("Contract Test");
        GameContract contract = game.contract();

        assertEquals(ContractVersion.CURRENT, contract.version());
        assertTrue(contract.supports(CapabilityIds.CATALOG));
        assertTrue(contract.supports(CapabilityIds.RANDOM_DICE));
        assertTrue(contract.supports(CapabilityIds.SESSION_DECISIONS));
        assertTrue(contract.supports(CapabilityIds.SESSION_CONTRIBUTIONS));
        assertTrue(contract.supports(CapabilityIds.SESSION_PERSISTENCE));
        assertTrue(contract.capability("no.such.capability").isEmpty());
        assertFalse(contract.supports("no.such.capability"));
    }

    @Test
    void dataOnlyElementsAreReportedUnsupported() {
        Game game = new Game("Contract Test");
        GameContract contract = game.contract();

        for (String id : List.of(
            CapabilityIds.CREATION_SESSION,
            CapabilityIds.CHARACTER_FINALISATION,
            CapabilityIds.DAMAGE_RESOLUTION,
            CapabilityIds.COMBAT_SESSION,
            CapabilityIds.INITIATIVE,
            CapabilityIds.SAVES,
            CapabilityIds.LEVELING,
            CapabilityIds.ARMOR_CLASS
        )) {
            ContractCapability capability = contract.capability(id).orElseThrow();
            assertEquals(ContractCapability.Status.UNSUPPORTED, capability.status(), id);
            assertFalse(capability.reason().isBlank(), id);
        }
    }

    @Test
    void configuredAttackDiceReportAttackSupport() {
        Game game = new Game("Contract Test");
        assertFalse(game.contract().supports(CapabilityIds.ATTACK_GENERATION));

        game.getAttackMethod().setDiceRolled(true);
        assertTrue(game.contract().supports(CapabilityIds.ATTACK_GENERATION));
        assertTrue(game.contract().supports(CapabilityIds.ATTACK_RESOLUTION));
    }

    @Test
    void configuredGenerationTypeReportsAttributeSupport() {
        Game game = new Game("Contract Test");
        game.getAttributeGenerationMethod().setGenerationType("");
        assertFalse(game.contract().supports(CapabilityIds.ATTRIBUTE_GENERATION));

        game.getAttributeGenerationMethod().setGenerationType("dice");
        assertTrue(game.contract().supports(CapabilityIds.ATTRIBUTE_GENERATION));
    }
}
