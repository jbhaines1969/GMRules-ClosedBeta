package com.gamemaker.gmrules.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for contribution provenance, revision, and retraction rules. */
class ContributionLedgerTest {

    private static Contribution base() {
        return Contribution.definition("c-attr", "attr:str", 10, 1);
    }

    private static Contribution dependent() {
        return Contribution.selected(
            "c-mod",
            "attr:str",
            "decision-1",
            "boost-strength",
            2,
            List.of("c-attr"),
            2
        );
    }

    @Test
    void applyAddsContributionAndRaisesRevision() {
        ContributionChange change = ContributionLedger.EMPTY.apply(base());

        assertTrue(change.accepted());
        assertFalse(change.unchanged());
        assertEquals(List.of("c-attr"), change.affectedIds());
        assertEquals(1, change.ledger().revision());
        assertTrue(change.ledger().contains("c-attr"));
    }

    @Test
    void repeatedIdenticalApplyIsIdempotent() {
        ContributionLedger ledger = ContributionLedger.EMPTY.apply(base()).ledger();
        ContributionChange again = ledger.apply(base());

        assertTrue(again.accepted());
        assertTrue(again.unchanged());
        assertEquals(1, again.ledger().contributions().size());
    }

    @Test
    void reusedIdWithDifferentContentIsRefused() {
        ContributionLedger ledger = ContributionLedger.EMPTY.apply(base()).ledger();
        ContributionChange change = ledger.apply(
            Contribution.definition("c-attr", "attr:dex", 12, 2)
        );

        assertFalse(change.accepted());
        assertEquals(ContributionFault.DUPLICATE_ID, change.fault().orElseThrow());
        assertEquals(ledger, change.ledger());
    }

    @Test
    void missingDependencyIsRefused() {
        ContributionChange change = ContributionLedger.EMPTY.apply(dependent());

        assertFalse(change.accepted());
        assertEquals(ContributionFault.UNKNOWN_DEPENDENCY, change.fault().orElseThrow());
        assertFalse(change.ledger().contains("c-mod"));
    }

    @Test
    void olderRevisionIsRefused() {
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(Contribution.definition("c-a", "attr:str", 10, 5))
            .ledger();

        ContributionChange change = ledger.apply(
            Contribution.definition("c-b", "attr:dex", 10, 4)
        );

        assertFalse(change.accepted());
        assertEquals(ContributionFault.OUT_OF_ORDER_REVISION, change.fault().orElseThrow());
    }

    @Test
    void retractionRemovesDependentsTransitively() {
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(base())
            .ledger()
            .apply(dependent())
            .ledger()
            .apply(Contribution.selected(
                "c-total",
                "attr:str",
                "decision-1",
                "boost-strength",
                12,
                List.of("c-mod"),
                3
            ))
            .ledger();

        assertEquals(
            Set.of("c-mod", "c-total"),
            ledger.dependentsOf("c-attr")
        );

        ContributionChange retraction = ledger.retract("c-attr");

        assertTrue(retraction.accepted());
        assertEquals(List.of("c-attr", "c-mod", "c-total"), retraction.affectedIds());
        assertEquals(0, retraction.ledger().contributions().size());
    }

    @Test
    void retractingOneBranchLeavesOtherValues() {
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(base())
            .ledger()
            .apply(Contribution.definition("c-other", "attr:dex", 12, 2))
            .ledger()
            .apply(dependent())
            .ledger();

        ContributionChange retraction = ledger.retract("c-mod");

        assertEquals(List.of("c-mod"), retraction.affectedIds());
        assertTrue(retraction.ledger().contains("c-attr"));
        assertTrue(retraction.ledger().contains("c-other"));
        assertFalse(retraction.ledger().contains("c-mod"));
    }

    @Test
    void unknownRetractionIsRefused() {
        ContributionChange change = ContributionLedger.EMPTY.retract("c-missing");

        assertFalse(change.accepted());
        assertEquals(ContributionFault.UNKNOWN_CONTRIBUTION, change.fault().orElseThrow());
    }

    @Test
    void selfDependencyIsRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new Contribution(
            "c-self",
            "attr:str",
            ContributionKind.CALCULATED,
            "",
            "",
            0,
            List.of("c-self"),
            1
        ));
    }

    @Test
    void provenanceIsPreserved() {
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(base())
            .ledger()
            .apply(dependent())
            .ledger();

        Contribution mod = ledger.find("c-mod").orElseThrow();
        assertEquals(ContributionKind.SELECTED, mod.kind());
        assertEquals("decision-1", mod.sourceDecisionId());
        assertEquals("boost-strength", mod.sourceOptionId());
        assertEquals(List.of("c-attr"), mod.dependsOn());
    }

    @Test
    void rulesRevisionBindsToGameAndVersion() {
        com.gamemaker.gmrules.Game game = new com.gamemaker.gmrules.Game("Rules", "1.0", "Author");
        RulesRevision bound = game.rulesRevision();

        assertTrue(bound.matches(bound));
        assertFalse(bound.matches(null));

        RulesRevision sameGameNewerVersion = new RulesRevision(
            bound.gameId(), bound.gameName(), "2.0", ContractVersion.CURRENT
        );
        assertFalse(bound.matches(sameGameNewerVersion));

        RulesRevision otherGame = new RulesRevision(
            "other-game", "Rules", "1.0", ContractVersion.CURRENT
        );
        assertFalse(bound.matches(otherGame));
        assertTrue(bound.describe().contains("1.0"));
    }

    @Test
    void ledgerListIsImmutable() {
        ContributionLedger ledger = ContributionLedger.EMPTY.apply(base()).ledger();
        assertThrows(UnsupportedOperationException.class, () ->
            ledger.contributions().add(base()));
    }
}
