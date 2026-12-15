# GMRules Closed Beta TODO

Updated: 2026-12-15

## One Backlog, One Order

This file is the only ordered backlog. It holds **what** runs next and in which
order. The plan documents hold **how** and the acceptance detail.

Precedence:

1. **This file wins.** If a plan, a note, or a handoff suggests a different order,
   fix that document, not this one.
2. `CharGenPlan.md` supplies the detail for character-generation items: P0.1, P1,
   P2, P3, P5, P6. Gates A to D map to P2.5, P3.6, P5.2, P6.3.
3. `CoreSystemCoveragePlan.md` supplies the detail for platform items: P0.1, P2,
   P4, P6, P7, including the rule that core gains generic primitives, never
   system-specific code.
4. `AGENT_HANDOFF.md` records state, decisions, and blockers. It points here for
   order and holds no separate list.

Work top to bottom. Finish an item before you start a lower one unless John
redirects. An item counts as done only when its evidence exists. Take the highest
open item as the resume point.

## Milestone: Contract-Driven Character-To-Combat PoC

A loaded `.gmrf` Game must generate two combat-ready characters and run their
combat to a rules-defined end, through core contracts only. The same consumer must
do this for three materially different systems, in fully automated mode and in
player-input mode, with no game formula in the consumer. Changing the Game changes
the rules; the consumer contract and interface stay the same.

### P0. Close the open data prerequisite (Pre-A2)

- [ ] **P0.1** Finish the ORC source-field-to-core-member mapping in Builder
  order. Attribute Categories, Attributes, and Attribute Generation are crosswalked.
  **Next element: Hit Points.** Leave the second system untouched until this mapping is complete.
  Evidence: `OrcCharGenMapping.md` covers each Builder element, converted Game has
  no ERROR diagnostics, focused conversion tests pass.
- [ ] **P0.2** Convert the second ruleset to `.gmrf` (licence-gated and fail-closed),
  then get John's explicit confirmation that both conversions are finished. Evidence: second `.gmrf` under `target/generated-games/`, conversion
  report, John's confirmation on record.

### P1. Freeze the demonstration boundary (A2)

- [ ] **P1.1** Record the three demonstration systems and why they are
  mechanically distinct (A2.1). Chosen with John on 2026-12-14:
  the **ORC system** (ORC licence), the **second licensed system** (OGL 1.0a), and an
  **original dice-pool system** authored by John. The die type is configuration, never fixed: d4, d6, d8, d10, d12, d20,
  or any custom size. The third Game uses generic mechanics only and no protected expression:
  no name, rules prose, trait list, or stat block from a commercial book. That
  keeps it committable and showable without a licence question. Do not add a
  reference copy of any commercial system later "for comparison".
- [ ] **P1.2** Build the character/combat support matrix for those three systems:
  generation choices, resolution, damage and mitigation, health or harm, required
  decisions (A2.2). The dice-pool system adds pool resolution with a configurable
  die type, soak, health levels with wound penalties, initiative, and resource
  spend. See
  `CoreSystemCoveragePlan.md` for what that demands from core.
- [ ] **P1.3** Choose the first complete Game and state its exact Gate B scope,
  excluding domains it does not need (A2.3).
- [ ] **P1.4** Audit the current web Character Generator, external
  `gmrules-character`, Attack audit, and one-round combat PoC as provisional
  consumers. Rebuild rather than preserve where that is safer.

### P2. Contract spine (A3 to A6, Gate A)

- [x] **P2.1** Define the versioned, transport-neutral Game contract: capability
  discovery, compatible-version rules, explicit incompatibility. State the rule
  for every mechanics domain: consumers supply context and choices, never formulas.
  Include the smallest combat-ready character contract and equal direct-Java and
  background-JVM behaviour (A3.1, A3.2, A3.7, A3.8). Contract spine exists in
  `com.gamemaker.gmrules.contract`; `Game.contract()` reports each domain as
  supported or unsupported with a reason. A3.7 and A3.8 (smallest character
  contract, background-JVM equality) remain open under P2.5 and P5.4.
- [x] **P2.2** Define decisions and answers, revision and finalisation, partial-state
  inspection, and typed diagnostics and events (A3.3 to A3.6). Types are published
  at contract 1.1: `DecisionRequest`, `DecisionAnswer` with typed validation,
  `DecisionRejection`, `DecisionOutcome`, `LifecycleState`, `FinalisationReport`,
  `ContractEvent`, and `ContractEventLog`. `AttributeGenerationSession` now runs
  the protocol for Attributes; the general session and other domains are P2.5.
- [x] **P2.3** Establish revision, contribution, and dependency semantics: exact
  rules-revision binding, character-to-Game compatibility, contribution categories,
  revision and retraction, atomic and idempotent answers, minimal dependency model,
  safe recalculation (A4). **Done:** `Contribution`, `ContributionLedger`,
  `ContributionChange`, and `RulesRevision` exist. A repeated identical write is a
  no-op; a reused id with new content, a missing dependency, or an older revision
  is refused. Retraction removes dependents transitively. With a
  `ContributionCalculator`, `retract(id, calculator)` rebuilds a calculated value
  from the dependencies that remain instead of deleting it, and
  `apply(contribution, calculator)` rebuilds it again when the dependency returns.
  Chained calculated values settle in any list order, because the rebuild loop
  repeats until no amount changes. `RulesRevision` is checked when a session
  resumes (`SessionDocument.refusalReason`), which refuses a mismatch with
  `IllegalStateException`. `GameIO` no longer checks compatibility: it only
  serializes and loads a Game object. The old `GameIO` refusal helpers,
  `readSession`, and `RulesRevisionLoadTest` are removed. Character-to-Game
  compatibility is no longer checked when a character loads. Migration of old
  state will be a separate runtime step, not part of `GameIO` (John, 2026-12-15).
- [ ] **P2.4** Add session persistence and deterministic randomness: versioned
  session format, save and resume, injected and recorded randomness, generation
  receipt, legacy evidence migration (A5). **Done:** `RollTape` records every die
  result or replays a recorded run exactly; `SessionDocument` saves an open
  session as versioned text and `AttributeGenerationSession.resume(...)` rebuilds
  it on the same Game version. A newer contract version, another Game version, or
  a different generation type is refused with a reason. Resume matches an
  uninterrupted run. A finalised session issues a `GenerationReceipt` through
  `receipt()`: the Game revision, generation type, rolled sets, kept set, final
  values, point counters, revision, and ledger. The receipt writes as text and
  reads back, and an open or invalid session refuses to issue one.
  `GenerationReceiptTest` proves the refusals, both generation types, and the text
  round trip. **Still open:** legacy evidence migration, handled separately from
  `GameIO` at runtime (John, 2026-12-15).
- [ ] **P2.5** Implement Attribute decisions, random outcomes, and authoritative
  Attribute state, then the core-only controller. Exercise lifecycle and failure
  cases. **Prove Gate A** (A6). **Progress:** `AttributeGenerationSession` executes
  the dice generation type for one score set: it rolls through `RollTape`, asks one
  placement decision per Attribute, validates and records each answer, blocks
  finalisation while a score is missing, and replays identically. It honours
  `numberOfSets`: every declared set is rolled, and a set-choice decision reduces
  them to one before placement. It also executes `point-buy`: core offers each
  legal value with its cost, refuses a value the budget cannot pay for, records
  the spend, and blocks finalisation below the Game's minimum spend. **Still
  open:** standard arrays and other types, a controller independent of the
  builder, and the failure cases the gate lists. Save and resume work through
  `SessionDocument`, so an open session survives a restart.
- [ ] **P2.6** Replace ignored local Attribute verification with a tracked
  downstream consumer audit that depends only on `gmrules-core`.

### P3. First complete character (Gate B)

- [ ] **P3.1** Integrate Race and Background through the contract, including
  contribution provenance and revision behaviour. Settle the Race/Class repair
  policy: core returns the warning and legal repair decisions; strict rejection
  stays available.
- [ ] **P3.2** Integrate Class and required character options, with core-owned
  prerequisites, exclusions, and limits. **Progress:** core now has a
  `ClassSelection` gate, `Game.getClassSelectionOptions(...)` and
  `Game.selectClass(...)`. It reports each Class with an eligible flag and a
  typed reason: unknown id or a missing Attribute minimum. The gate also runs in
  `GMRCharacter.construct`, which refuses an ineligible Class with an
  `INVALID_SELECTION` diagnostic. `char.class-selection` is a contract capability
  at 1.7. **Grants:** `ClassGrants.of(characterClass, level)` reads Class Skills,
  automatic Skills, weapon, armor, tool, and saving-throw proficiencies, and the
  resource amount for the level. `ClassGrants` applies them through the
  package-private `applyClassGrants` without lowering a draft rank, and
  `Game.setCharacterClass(character, classId)` is the one call that gives a Class:
  it clears the old grants and point-bought Skills before it applies the new Class,
  so a change leaves no stale Skill, proficiency, or resource. Construction uses
  the same call. **Skill points:**
  `SkillPointBudget` reads the allowance from the Class points for `byClass`, or
  from the LevelingMethod table for other progressions, plus the Background
  starting points. It reports spent and remaining points and the declared Class
  and other Skill rank caps. `Game.spendSkillPoint` refuses an unknown Skill, a
  negative rank, a rank above the cap, or an overspend, and changes nothing on
  refusal. `Game.validateSkillPoints` checks a whole plan. A Class change starts
  the Skill plan fresh and is not refused for the size of the old plan.
  `char.skill-points` is a contract capability
  at 1.9. **Session:** `CharacterCreationSession` asks the Class decision with the
  core eligibility gate, then one Skill-rank decision per batch of up to 20 Skills
  with the core
  budget. Each accepted answer records a Contribution and raises the revision. A
  blocked finalisation names the reason. A finalised session issues a
  `CreationReceipt` with the Class, its Skill grants, the selected ranks, the
  proficiencies, the resources, the revision, and the ledger. `char.class-skill-session`
  is a capability at contract 1.10. The character holds one Skill map with a
  source label; rank 0 is not possession. One call gives Skills
  (`Game.setSkills(character, source, ranks)`), and one call spends points
  (`Game.spendSkillPoint`); creation and changes use both. Race and Class grants start at rank 1,
  and points pay only for the ranks after that free rank. A Class change clears
  the old Class Skills and the point-bought Skills, then grants the new Class, so
  the plan starts fresh with no refund. **Unranked Skills:** `Skill.usesRanks` defaults
  to false, so such a Skill is known or not known. The budget caps it at rank 1,
  honours a declared maximum rank, and the session offers "Not known" and "Known".
  A Class grant of an unranked Skill sets rank 1. **Still open:** exclusions and
  alignment or multiclass limits and a non-Class Skill cost multiplier. An
  unranked Skill costs one point, so the allowance is the number of Skills the
  character can know; no separate slot count is needed. The loaded Game object is the Core. A consumer saves
  and edits the `.gmrf`; core writes no session state and needs no side file.
  **Game entry points:** Character Creation runs from the loaded Game
  (`createCharacter`, `setSkills`, `setCharacterClass`, `skillPointBudget`,
  `spendSkillPoint`, `validateSkillPoints`), and every character setter is
  package-private, so `Game` is the only way to change character state. `GameIO`
  is closed: it only serializes and loads a Game object (`writeGame`,
  `writeGameSilent`, `readGame`, `loadGame`). Move the remaining Game-taking entry
  points the same way, in this order: `CharacterCreationSession.start`,
  `AttributeGenerationSession.start`, `SkillPointBudget.of`, then the `GameSaveIO`
  and `SessionDocument` utilities.
  **Migration:** handled separately from `GameIO`, at runtime (John, 2026-12-15).
  `GameIO` does no cleanup, migration, or compatibility check.
  **Legacy core fields:** removed at contract 1.28 from `HPMethod`,
  `AttributeGenerationMethod`, `Weapon`, and `NaturalWeapon`. The unused
  `cleanupOrphanedReferences` methods in each element class are still there. **Rank switch:**
  `Game.usesSkillRanks()` reads the stored `usesSkillRanks` system flag (default
  true); false makes every Skill known or not known. A Skill with a single rank uses
  `Skill.maxRanks` of 1; there is no per-Skill rank switch.
- [ ] **P3.3** Integrate Skills and required abilities: character-owned state,
  granted versus selected ranks, overlaps, specialisation only where required.
  **Progress:** the character holds one Skill map with rank and source labels
  (`racial`, `background`, `class`, `selected`). Race, Background, and Class
  grants start at rank 1 for no points. Points buy only the ranks after the free
  rank. `Game.setSkills`, `Game.spendSkillPoint`, `Game.skillPointBudget`, and
  `Game.validateSkillPoints` enforce the budget and caps, and the creation session
  runs the Skill-rank decision. **Still open:** overlaps between sources,
  specialisation, and required abilities.
- [ ] **P3.4** Add starting resources and minimal owned-item state: stable instance
  IDs linked to catalog definitions, acquisition separated from ownership and
  equipping, atomic spending.
- [ ] **P3.5** Complete derived character state: health, Defense, save values,
  proficiency, and declared action inputs. Keep resolved Defense, armour
  replacement values, and armour/shield modifiers distinct.
- [ ] **P3.6** Validate, finalise, and round-trip the first complete character.
  Include core legality and completeness validation for the provisional
  `GMRCharacter` fields. **Prove Gate B.**
- [ ] **P3.7** Return a complete combat-ready character result from core: every
  stable choice, derived value, available action, source relationship, resource,
  and explanation combat needs, with no consumer formulas.

### P4. Combat contracts and the first full combat

- [ ] **P4.1** Close the Attack/Defense gaps the support matrix requires: active
  defense reducers, modifiers, outcome classification, routes, and every raw and
  derived output later stages need.
- [ ] **P4.2** Define and implement the Damage Resolution contract with distinct
  core-owned stages: generation and calculation, type changes,
  armour/resistance/vulnerability or soak, harm application, and defeat. Keep each
  stage observable.
- [ ] **P4.3** Define and implement the combat-session contract: combat state,
  legal sequencing, action economy, targeting, resources and status changes, and
  the rules-defined end condition, delegating each mechanic to its owning object.
- [ ] **P4.4** Add the shared decision protocol (`DecisionRequired` with legal
  options, or authoritative events and completion), injected randomness, and a
  structured event log sufficient for deterministic tests, replay, explanation,
  animation, and external bridges.
- [ ] **P4.5** Resolve the data-only methods: make `CombatMethod`, `SaveMethod`,
  `LevelingMethod`, and `ArmorClassMethod` executable, or mark them explicitly
  unsupported and remove consumer flag reading.
- [ ] **P4.6** Research and model mixed-die generation with independently named
  outputs if a selected system needs it (Hammerheads/Cortex Prime is the study
  case). Do not hard-code output names such as `attack` or `effect`.
- [ ] **P4.7** Run two characters through a full combat in both control modes,
  sharing the same decision requests, and keep the replay evidence.

### P5. Three systems (Gate C)

- [ ] **P5.1** Complete the second system end to end: characters, combat, both
  control modes. Add only generic primitives; no system name enters core.
- [ ] **P5.2** Complete the third system the same way. **Prove Gate C:** one
  consumer, three Games, six characters, complete combats.
- [ ] **P5.3** Prove character-object traversal through the public contract:
  changing Skill, gear, or modifier relationships changes the authoritative result
  without consumer applicability checks, modifier assembly, or flag reading.
  Missing or incompatible references return explicit core results.
- [ ] **P5.4** Add dependency and coverage guards proving the demonstration
  consumers depend only on public core contracts and hold no duplicated mechanics.
- [ ] **P5.5** Retain verified complete combats for all three systems, including
  deterministic replay cases.

### P6. Conformance, published contract, presenter (Gate D)

- [ ] **P6.1** Build the conformance kit: a tracked test that takes any `.gmrf` and
  reports each capability as supported, unsupported, or failing.
- [ ] **P6.2** Publish the contract: capabilities, lifecycle, decisions, events,
  validation states, ownership, revision, persistence, migration, direct and
  background-JVM equivalence, plus concurrency and failure semantics.
- [ ] **P6.3** Adapt or replace the web presenter against the contract, then remove
  migrated formulas, fallbacks, and mechanical sequencing from builder code.
  **Prove Gate D.** Visual acceptance stays with John through the local launcher.
- [ ] **P6.4** Package the partner/funding demonstration: changing the Game changes
  the rules while the consumer contract and interface stay stable.

### P7. Breadth (after the milestone)

- [ ] **P7.1** Add the movement contract.
- [ ] **P7.2** Add the spellcasting contract.
- [ ] **P7.3** Add further conversion profiles as data and mapping only.

## After The Milestone

These items are real work, but none of them outrank the milestone. Do them when
the milestone item above them is blocked, or when John asks. W1 and W2 can run in
parallel because they need no core change.

### Web Character Generator Corrections (W)

- [ ] **W1** John's launcher smoke of Point Buy: shared, creator-fixed, and
  player-assigned modes, including Back, Continue, and save/resume.
- [ ] **W2** Re-audit the whole web Character Generator before treating any stage
  as a reference implementation. Accepted UX may be reused; its formulas may not.
- [ ] **W3** Decide whether the external `gmrules-character` project is worth
  keeping as a thin demonstration consumer. If integrated, remove its independent
  `AttributeGeneratorStage` mechanics.
- [ ] **W4** Post-PoC cleanup: remove legacy `baseAttributeValue` and its
  API/Character Generator fallback while keeping older `.gmrf` files loadable.
- [ ] **W5** Rename the second-step Spend application mode to clearer wording.
- [ ] **W6** Add progressive Point Buy score-cost table authoring and enforce
  completeness where used.
- [ ] **W7** Decide whether to hide Race, Class, and Spell screens when the ruleset
  has no entries, instead of showing an informational screen.
- [ ] **W8** Manually enter the Cities Without Number ruleset from the included
  CL-Open SRD and record builder workflow weaknesses.
- [ ] **W9** Hosted smoke of the full character flow through `.gmcf` export.
- [ ] **W10** Smoke ruleset and character migration: edit a saved server game,
  then load older character drafts and object-backed `.gmcf` files against it.
- [ ] **W11** Add compatibility tests for `.gmrf`, lightweight drafts, and
  object-backed `.gmcf` resume and export.

### Beta Operations (B)

- [ ] **B1** Add admin-only recent feedback viewing if Discord triage becomes
  insufficient.
- [ ] **B2** Decide whether PoC account and draft caps stay hardcoded or move to
  configuration.
- [ ] **B3** Compare production Nginx and response headers against
  `docs/REVERSE_PROXY_SECURITY.md` on the next console session.

### UI Polish (UI)

- [ ] **UI1** Add a short ruleset summary field for compact surfaces, separate from
  the full Game Description.
- [ ] **UI2** Support formatted-text Description entry and preserve formatting
  through the model, `.gmrf`, and descendant rendering, keeping plain text files
  compatible.
- [ ] **UI3** Add tutorial guidance that Describe This Section is creator copy for
  descendant applications, distinct from internal GMRules guidance.
- [ ] **UI4** Review which Rules Builder stages do not need a Describe This Section
  editor.
- [ ] **UI5** When the Character Generator presents ruleset reference content,
  verify it reads section descriptions from `Game.mechanicDescriptions` separately
  from element descriptions.
- [ ] **UI6** Settle whether Advantage/Flaw Skill grants and limits need stable
  Skill references or typed Effect targets.
- [ ] **UI7** Tighten modal layout for dense edit forms.
- [ ] **UI8** Review button hierarchy and action colour usage.
- [ ] **UI9** Verify mobile behaviour for the stage sidebar, lists, long labels,
  and form grids.
- [ ] **UI10** Review all user-facing copy for beta tone and consistency.

### Core And Builder Quality (Q)

- [ ] **Q1** Add focused unit tests around `GameIO`, `DraftStore`, `AccountStore`,
  `NdaAuditStore`, and `ApiRoutes`.
- [ ] **Q2** Add a short end-to-end manual smoke checklist for hosted beta deploys.
- [ ] **Q3** Review remaining in-code TODOs in `CharacterClass`, `Race`, `Skill`,
  and `GameIO`.
- [ ] **Q4** Later HP cleanup: remove or rename misleading fixed-hit and static-track
  concepts in `HPMethod`.
- [ ] **Q5** Add explicit armour, resistance, and vulnerability rules that modify
  incoming damage by type. Coordinate with P4.2; do not build a second damage path.
- [ ] **Q6** Add CI for `mvn test` at minimum, plus
  `node tools/web-js-scope-check/check-web-scope.js` and
  `node tools/web-js-render-smoke/render-smoke.js`.

### Later Product Work (L)

- [ ] **L1** Replace flat-file account storage with a database if beta usage grows.
- [ ] **L2** Add persistent sessions or refresh-token behaviour if restart logouts
  become painful.
- [ ] **L3** Add feedback report statuses: new, acknowledged, fixed, deferred,
  needs follow-up.
- [ ] **L4** Add optional feedback attachments only after private encrypted content
  storage is designed.
- [ ] **L5** Add product analytics only after deciding useful, privacy-appropriate
  metrics.
- [ ] **L6** Build formal beta onboarding email and tester instructions.

## Completed

History stays short here; `PROJECT_NOTES.md` holds the detail.

- 2026-12-14: Contract 1.3 adds contribution types and recorded randomness
  (`RollTape`). `AttributeGenerationSession` now executes dice Attribute
  generation end to end; safe recalculation stays open under P2.3.
- 2026-12-14: Contract spine added. `Game.contract()` publishes versioned
  capabilities and an explicit incompatibility result. Data-only methods report
  unsupported with a reason. Core and downstream tests cover it.
- 2026-12-14: Point Buy scope fault fixed; web JavaScript scope check and
  Character Generator render smoke test added; app.js cache key bumped. See
  `AGENT_HANDOFF.md`.
- 2026-09-27: ORC level-one conversion implemented in
  `gmrules-json-converter`; Attribute Categories, Attributes, and Attribute
  Generation crosswalked.
- 2026-09-07: Phase A1 character audit complete (A1.1 to A1.5).
- 2026-07 to 2026-08: beta launch blockers, Rules Builder feature work, host
  account, NDA, email, feedback, admin, and local-mode work.
