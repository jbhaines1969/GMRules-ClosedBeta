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

    private static ContributionCalculator sumCalculator() {
        return (target, dependencies) -> {
            int total = 0;
            for (Contribution dependency : dependencies) {
                total += dependency.amount();
            }
            return java.util.OptionalInt.of(total);
        };
    }

    private static ContributionLedger ledgerWithTotal() {
        return ContributionLedger.EMPTY
            .apply(base())
            .ledger()
            .apply(dependent())
            .ledger()
            .apply(Contribution.calculated(
                "c-total",
                "attr:str",
                12,
                List.of("c-attr", "c-mod"),
                3
            ))
            .ledger();
    }

    @Test
    void retractRebuildsCalculatedValueFromRemainingDependencies() {
        ContributionLedger ledger = ledgerWithTotal();

        ContributionChange change = ledger.retract("c-mod", sumCalculator());

        assertTrue(change.accepted());
        assertEquals(List.of("c-mod", "c-total"), change.affectedIds());
        assertTrue(change.ledger().contains("c-attr"));
        assertTrue(change.ledger().contains("c-total"));
        assertEquals(10, change.ledger().find("c-total").orElseThrow().amount());
        assertEquals(ContributionKind.CALCULATED,
            change.ledger().find("c-total").orElseThrow().kind());
    }

    @Test
    void returningDependencyRestoresCalculatedValue() {
        ContributionLedger ledger = ledgerWithTotal();
        ContributionLedger reduced = ledger.retract("c-mod", sumCalculator()).ledger();

        Contribution replayed = Contribution.selected(
            "c-mod",
            "attr:str",
            "decision-1",
            "boost-strength",
            2,
            List.of("c-attr"),
            4
        );
        ContributionChange restored = reduced.apply(replayed, sumCalculator());

        assertTrue(restored.accepted());
        assertTrue(restored.ledger().contains("c-total"));
        assertEquals(12, restored.ledger().find("c-total").orElseThrow().amount());
    }

    @Test
    void calculatedValueIsRemovedWhenItsDependenciesCannotBeRebuilt() {
        ContributionLedger ledger = ledgerWithTotal();

        ContributionChange change = ledger.retract("c-attr", sumCalculator());

        assertFalse(change.ledger().contains("c-attr"));
        assertFalse(change.ledger().contains("c-mod"));
        assertFalse(change.ledger().contains("c-total"));
        assertEquals(List.of("c-attr", "c-mod", "c-total"), change.affectedIds());
    }

    @Test
    void retractWithoutCalculatorStillDeletesCalculatedValue() {
        ContributionLedger ledger = ledgerWithTotal();

        ContributionChange change = ledger.retract("c-mod");

        assertFalse(change.ledger().contains("c-total"));
    }

    private static ContributionCalculator chainedCalculator() {
        return (target, dependencies) -> {
            if (dependencies.isEmpty()) {
                return java.util.OptionalInt.empty();
            }
            if (target.id().equals("c-top")) {
                return java.util.OptionalInt.of(dependencies.get(0).amount() * 2);
            }
            int total = 0;
            for (Contribution dependency : dependencies) {
                total += dependency.amount();
            }
            return java.util.OptionalInt.of(total);
        };
    }

    @Test
    void retractionRebuildsTwoChainedCalculatedValues() {
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(base())
            .ledger()
            .apply(dependent())
            .ledger()
            .apply(Contribution.calculated(
                "c-mid", "attr:str", 12, List.of("c-attr", "c-mod"), 3))
            .ledger()
            .apply(Contribution.calculated(
                "c-top", "attr:str", 24, List.of("c-mid"), 4))
            .ledger();

        ContributionChange change = ledger.retract("c-mod", chainedCalculator());

        assertTrue(change.accepted());
        assertEquals(10, change.ledger().find("c-mid").orElseThrow().amount());
        assertEquals(20, change.ledger().find("c-top").orElseThrow().amount());
    }

    @Test
    void applyRebuildsChainedCalculatedValuesWhenDependentIsListedFirst() {
        Contribution top = Contribution.calculated(
            "c-top", "attr:str", 0, List.of("c-mid", "c-mod"), 2);
        Contribution mid = Contribution.calculated(
            "c-mid", "attr:str", 0, List.of("c-attr", "c-mod"), 2);
        ContributionLedger ledger = ContributionLedger.of(
            List.of(base(), top, mid));
        Contribution boost = Contribution.selected(
            "c-mod",
            "attr:str",
            "decision-1",
            "boost-strength",
            2,
            List.of(),
            3
        );

        ContributionChange change = ledger.apply(boost, chainedCalculator());

        assertTrue(change.accepted());
        assertEquals(12, change.ledger().find("c-mid").orElseThrow().amount());
        assertEquals(24, change.ledger().find("c-top").orElseThrow().amount());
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
