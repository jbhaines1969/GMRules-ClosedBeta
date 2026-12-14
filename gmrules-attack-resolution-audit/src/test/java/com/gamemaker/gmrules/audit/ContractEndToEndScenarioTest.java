package com.gamemaker.gmrules.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.contract.CapabilityIds;
import com.gamemaker.gmrules.contract.ContractCompatibility;
import com.gamemaker.gmrules.contract.ContractVersion;
import com.gamemaker.gmrules.contract.Contribution;
import com.gamemaker.gmrules.contract.ContributionChange;
import com.gamemaker.gmrules.contract.ContributionLedger;
import com.gamemaker.gmrules.contract.DecisionAnswer;
import com.gamemaker.gmrules.contract.DecisionOption;
import com.gamemaker.gmrules.contract.DecisionOutcome;
import com.gamemaker.gmrules.contract.DecisionRequest;
import com.gamemaker.gmrules.contract.GameContract;
import com.gamemaker.gmrules.contract.RollTape;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * End-to-end contract scenario.
 *
 * <p>One consumer conversation: check the contract, answer a decision, record the
 * answer in the ledger, retract a dependency, and replay the recorded rolls. The
 * test proves the published types work together, not only one at a time.</p>
 */
class ContractEndToEndScenarioTest {

    @Test
    void decisionAnswerFeedsLedgerAndReplays() {
        Game game = new Game("Scenario Game", "1.0", "Audit");
        GameContract contract = game.contract();

        // 1. The consumer asks what core can do and stops on an explicit no.
        ContractCompatibility compatibility = contract.check(new ContractVersion(1, 0));
        assertTrue(compatibility.compatible());
        assertTrue(contract.supports(CapabilityIds.RANDOM_REPLAY));
        assertTrue(contract.supports(CapabilityIds.SESSION_DECISIONS));

        // 2. Core asks a question. Only core supplies the legal options.
        long revision = 0;
        DecisionRequest request = new DecisionRequest(
            "decision-boost",
            "choose-one",
            "Choose the Attribute to improve.",
            "race-scenario",
            1,
            1,
            List.of(
                DecisionOption.of("boost-str", "Strength"),
                DecisionOption.of("boost-dex", "Dexterity")
            ),
            revision
        );

        // 3. The consumer answers with an option id and the revision it saw.
        DecisionAnswer answer = DecisionAnswer.of("decision-boost", revision, "boost-str");
        assertTrue(answer.validateAgainst(request, revision).isEmpty());
        DecisionOutcome outcome = DecisionOutcome.accepted(revision + 1, List.of());
        assertTrue(outcome.complete());
        revision = outcome.revision();

        // 4. Core records the definition, the chosen value, and a derived total.
        ContributionLedger ledger = ContributionLedger.EMPTY
            .apply(Contribution.definition("c-str", "attr:str", 10, revision))
            .ledger();
        ContributionChange selected = ledger.apply(Contribution.selected(
            "c-boost",
            "attr:str",
            request.id(),
            "boost-str",
            2,
            List.of("c-str"),
            revision
        ));
        assertTrue(selected.accepted());
        ledger = selected.ledger();

        ContributionChange total = ledger.apply(new Contribution(
            "c-total",
            "attr:str",
            com.gamemaker.gmrules.contract.ContributionKind.CALCULATED,
            request.id(),
            "boost-str",
            12,
            List.of("c-boost"),
            revision
        ));
        assertTrue(total.accepted());
        ledger = total.ledger();
        assertEquals(3, ledger.contributions().size());

        // 5. Record the rolls the answer produced.
        RollTape recorder = RollTape.recording(sides -> sides);
        assertEquals(20, recorder.roll(20));
        assertEquals(6, recorder.roll(6));
        List<RollTape.Entry> recorded = recorder.entries();

        // 6. Retracting the base value removes the chosen and derived values too.
        ContributionChange retraction = ledger.retract("c-str");
        assertTrue(retraction.accepted());
        assertEquals(List.of("c-boost", "c-str", "c-total"), retraction.affectedIds());
        assertEquals(0, retraction.ledger().contributions().size());

        // 7. A replay returns the same rolls in the same order, then refuses more.
        RollTape replay = RollTape.replay(recorded);
        assertEquals(20, replay.roll(20));
        assertEquals(6, replay.roll(6));
        assertTrue(replay.replayConsumed());
        assertEquals(recorded, replay.entries());
    }
}
