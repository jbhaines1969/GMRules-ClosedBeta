# GMRules Closed Beta Agent Handoff

Updated: 2026-12-15
Repo root: `C:\Users\John\IdeaProjects\GMRules-ClosedBeta`

This is the primary recovery document for the next session. Read `AGENTS.md`, `PROJECT_NOTES.md`, `TODO.md`, `PROJECT_STRUCTURE.md`, `PRODUCT_DESIGN_CONTEXT.md`, and local `USER.md` before editing. Inspect `git status --short`.

Backlog order lives in `TODO.md`. This file records state, decisions, and
blockers and points there for order. John committed and pushed the verified ORC source conversion batch on 2026-09-07 as `1cfe9a9`; `main` and `origin/main` matched and the worktree was clean immediately afterward.

The ORC converter now uses neutral names: `OrcLevelOneConverter`, `OrcConversionMain`,
and `ConversionReport`. It reads `games/orc-source` by default. Attribution lives in
`NOTICE`. That change was verified with `mvn test` at the time, and the ignored
`OrcLevelOneConversionLocalTest` adds 2 passing checks.

## Current State (2026-12-15)

- `main` and `origin/main` both hold `a9c94ed` ("Make Game the character authority
  and remove legacy fields"). The worktree is clean. The old chat branch
  `freebuff/7ca605bae43b881f5f48b799` was pushed by mistake and still exists on
  GitHub; delete it in the GitHub Branches page if it is still there.
- Contract version: 1.28.
- `mvn test` passes: 135 core, 70 audit, 8 demo, 2 converter, 2 builder tests,
  BUILD SUCCESS.
- The loaded `Game` owns Character Creation and Skills: `createCharacter`,
  `setSkills`, `setCharacterClass`, `skillPointBudget`, `spendSkillPoint`, and
  `validateSkillPoints`. Every `GMRCharacter` setter is package-private. Consumers
  read with public getters and change a character only through `Game`.
  `new GMRCharacter()` stays public for auto save, because a consumer needs an
  empty character before a session can start. It cannot fill that character.
- `CharacterFile` in the builder holds only its `GMRCharacter`. Its 24 legacy
  fields, `readObject`, and migration code are gone.
- `GameIO` only serializes and loads a Game object: `writeGame`, `writeGameSilent`,
  `readGame`, and `loadGame`. It does no cleanup, migration, session load, or
  compatibility check.
- **Migration policy:** John decided on 2026-12-15 that migration is handled
  separately from `GameIO`, at runtime. `GameIO` stays a plain serializer. A
  separate runtime step will convert old loaded state. Character-to-Game
  compatibility is no longer checked at character load.
  `SessionDocument.refusalReason` still refuses a session from another Game
  version on resume.
- Legacy serialization-compatibility code is gone from `HPMethod`,
  `AttributeGenerationMethod`, `Weapon`, and `NaturalWeapon`. See contract 1.28
  below.
- Still open in core: the Game-taking static entry points listed in `TODO.md`
  P3.2 (`CharacterCreationSession.start`, `AttributeGenerationSession.start`,
  `SkillPointBudget.of`, then the `GameSaveIO` and `SessionDocument` utilities);
  the unused `cleanupOrphanedReferences` methods in element classes; and the
  notation parsing in `Spell` and `Effect`.
- Resume point: follow `TODO.md` order. For the character slice, finish the open
  P3.2 details and P3.3 (overlaps, specialisation, required abilities), then P3.5
  to P3.7.

Contract spine (TODO P2.1) is in place. `Game.contract()` returns a versioned
`GameContract` with per-domain `ContractCapability` entries and an explicit
`ContractCompatibility` result. Core reports `char.creation-session`,
`combat.damage`, `combat.session`, `combat.saves`, `char.leveling`, and
`combat.armor-class` as unsupported with a reason. `CharacterFileBuilder` still
reads `CombatMethod` flags when it writes a `.gmcf`; removing that read is TODO
P4.5.

Contract 1.1 adds the decision protocol (TODO P2.2): typed `DecisionRequest`,
`DecisionAnswer` and `DecisionRejection`, revision-bound answers checked by
`DecisionAnswer.validateAgainst(...)`, `DecisionOutcome`, `LifecycleState`,
`FinalisationReport`, and an immutable `ContractEventLog`. `session.decisions`
stays UNSUPPORTED because no session runs the protocol yet.

The first execution-first slice exists. `AttributeGenerationSession` (package
`session`) runs dice Attribute generation end to end: it rolls through `RollTape`,
asks one placement decision per Attribute, records each answer in the ledger, and
blocks finalisation until every Attribute has a score. It honours
`numberOfSets`: all declared sets are rolled, and a set-choice decision keeps one.
The same session also executes `point-buy`: core prices every value from the
Game's cost table, refuses unaffordable values, and blocks finalisation below the
minimum spend. Both modes are proven by tracked tests. Contract 1.4 adds
`SessionDocument`: an open session saves as versioned text and resumes on the same
Game version, with ledger, events, revision, and pending decision intact.
`session.decisions` and `session.contributions` now report SUPPORTED because the
session really runs them; `char.creation-session` stays UNSUPPORTED because there
is no general creation session yet.

Contract 1.5 closes the recalculation half of TODO P2.3. `ContributionCalculator`
lets a retraction rebuild a calculated value from the dependencies that remain,
and a later re-add rebuilds it again. Chained calculated values settle in any
list order: the rebuild loop repeats until no amount changes, and it skips a
target only when the calculator returns the amount the target already holds.
P2.3 is complete: revision, contribution, dependency, retraction, and
rules-revision binding work. `RulesRevision` is checked when a session resumes
(`SessionDocument.refusalReason`), and a mismatch is refused with
`IllegalStateException`. Contract 1.27 removed the load-boundary compatibility
helpers from `GameIO` (`characterRefusalReason`, `sessionRefusalReason`,
`readSession`, `renameGame`, and the orphan-cleanup helpers), removed the character
import check in `ApiRoutes`, and deleted `RulesRevisionLoadTest`. `GameIO` now only
serializes and loads a Game object. A character saved by another Game version loads
without a check. Legacy state migration will be handled separately at runtime, not
in `GameIO` (John, 2026-12-15).

Contract 1.6 starts the rest of P2.4 with the generation receipt.
`AttributeGenerationSession.receipt()` issues a `GenerationReceipt` for a
finalised session only, and an open or invalid session refuses with a reason.
The receipt records the Game revision, generation type, rolled sets, kept set,
final Attribute values, point counters, revision, and ledger. `GenerationReceipt`
writes as text and reads back, so the evidence outlives the session.
`GenerationReceiptTest` covers both generation types, the text round trip, and
both refusals. The remaining P2.4 item, legacy evidence migration, is deferred to
a separate runtime migration step; `GameIO` does not do it. Next core work follows
`TODO.md`: the open P3.2 details and P3.3.

Contract 1.7 adds core class selection, the first part of P3.2.
`ClassSelection` gives every Character Class an eligible flag and a typed reason:
an unknown id or a missing Attribute minimum. `Game.getClassSelectionOptions(...)`
returns the legal Classes and `Game.selectClass(...)` revalidates one id.
`GMRCharacter.construct` runs the same gate and reports `INVALID_SELECTION` for
an ineligible Class, so the direct gate and construction cannot disagree.
`char.class-selection` is SUPPORTED when the Game defines Classes and
UNSUPPORTED with a reason when it does not. `ClassSelectionTest` covers the
match, the refusal, the contract status, and both construction paths. Still open
in P3.2: exclusions, alignment and multiclass limits, the Skill-point budget,
and the session decision for the Class choice.

Contract 1.8 applies Class grants in core. `ClassGrants.of(characterClass, level)`
reads Class Skills, automatic Skills, weapon, armor, tool, and saving-throw
proficiencies, and the resource amount for the level. `ClassGrants` applies
granted Skills through the package-private `applyClassGrants` without lowering a
draft rank and sets proficiencies and resources. `Game.setCharacterClass(character,
classId)` is the one call that gives a Class, for creation or a change. (Contract
1.8 first put it on `GMRCharacter`; contract 1.24 moved it to `Game`.) It checks
the Class through
`ClassSelection` first, then clears the old Class Skills and every Skill that
points bought, clears the old proficiencies and resources, and applies the new
grants. A refused Class leaves the character unchanged. Construction calls the
same method for a supplied Class id; no other public method sets a Class.
`ClassGrantsTest` covers the grant contents, both refusals, the draft-rank case,
and recalculation across a Class change.

Contract 1.9 adds the Skill-point budget, the other open part of P3.2.
`SkillPointBudget.of(game, character)` builds the allowance from the Game: the
Class starting points and per-level points for `byClass`, or the LevelingMethod
table for other progressions, plus the Background starting points. It reports
spent and remaining points, the Class and automatic Skill ids, and the Class and
other Skill rank caps from the declared formulas. `Game.spendSkillPoint`
refuses an unknown Skill, a negative rank, a rank over the cap, or an overspend,
and leaves the character unchanged on refusal. `validateSkillPoints` checks a
whole plan. A Class change starts the plan fresh and never refuses because the old
plan was larger.
`char.skill-points` is a capability. `SkillPointBudgetTest` covers the allowance
sources, the refusals, the disabled cap, the plan check, the Class-change guard,
and the capability status. Not enforced yet: an Attribute modifier for Skill
points and a non-Class cost multiplier, because the Game declares no field for
either.

Contract 1.10 adds `CharacterCreationSession`, the Class and Skill creation
session. It starts from a character and asks the Class decision with the core
eligibility gate, then one Skill-rank decision per batch of up to 20 Skills while
points remain. An answer may set any subset of the batch, and an empty answer
leaves the batch unchanged.
The session requires the Class decision even when the character already carries a
Class from construction, so the choice is always recorded. Each accepted answer
records a Contribution (c-class, c-skill-<id>) and raises the revision; a stale or
illegal answer changes nothing. `finalise()` blocks with CLASS_UNCHOSEN or
SKILL_POINTS_INVALID, and a finalised session issues `CreationReceipt` with the
Class, its Skill grants, the selected ranks, the proficiencies, the resources, the
revision, and the ledger. `char.class-skill-session` is a capability.
`CharacterCreationSessionTest` covers the option list, contributions, revisions,
stale and unknown answers, the blocked and allowed finalise, the receipt, the
no-legal-Class refusal, and the capability. The loaded Game object is the Core and
runs itself. A consumer saves and edits the `.gmrf` at each phase; core keeps no
session file and needs no other state store. Not built: a text form of the
receipt.

`GameIO` only serializes and loads a Game object (contract 1.27). It has no other
purpose. Migration is a separate runtime concern, not part of `GameIO`.

Contract 1.11 handles Skills that are not ranked. `Game.usesSkillRanks()` is the
only switch. `SkillPointBudget.skillCapFor(skill)` returns 1 when the Game gives
Skills no ranks, honours a declared `maxRanks`, and otherwise uses the Class or
other cap. `spendSkillPoint` and `validateSkillPoints` enforce that cap per Skill.
The creation session labels the options "Not known" and "Known" for an unranked
Skill and asks whether the character knows it. A Class grant of an unranked Skill
sets rank 1, so a granted Skill is known. One rank still costs one point under the
Game's allowance. `SkillPointBudgetTest` covers the unranked cap and the declared
maximum; `CharacterCreationSessionTest` covers the Known / Not known options;
`ClassGrantsTest` covers the known grant.

Contract 1.12 connects the Game-level Skill-rank switch. `Game.usesSkillRanks()`
reads the stored `systemConfig` flag `usesSkillRanks`, which defaults to true, and
`setUsesSkillRanks(...)` writes it. When it is false, no Skill has ranks:
`SkillPointBudget.hasSkillRanks()` is false, the cap is 1, the session offers
Known / Not known, and every Class grant is known. An unranked Skill costs one
point, so the allowance caps how many Skills a character knows. A Skill with one
rank is not a special case: when the Game allows ranks, `Skill.maxRanks` of 1 states that limit,
and a rank-based Game leaves `maxRanks` at 0 for an unlimited Skill.

Contract 1.14 makes the budget the only owner of the per-Skill caps.
`SkillPointBudget.of(...)` builds a cap for every Skill in the Game, and both
`skillCapFor(...)` overloads and `validate(...)` read that one map. A Game without
ranks gives every Skill cap 1. `GMRCharacter.validateSkillPoints` now delegates to
`validate`, so `spendSkillPoint`, `validateSkillPoints`, and a direct
`budget.validate(ranks)` call give the same answer.
`SkillPointBudgetTest.budgetValidationAndCharacterValidationAgree` checks both paths
for a Game without ranks and for a Skill with `maxRanks` of 1.

Contract 1.16 batches the Skill decisions. `SKILL_BATCH_SIZE` is 20, and one
decision offers every legal rank for up to 20 Skills. Option ids are
`<skillId>|<rank>`, so one answer sets several Skills at once with one revision,
and it may set none. `assignSkillRanks` builds the whole plan, validates it with
the budget, then applies it, so a refused answer changes nothing. ORC's 1,151
Skills now need 58 decisions instead of 1,151.

Contract 1.18 gives the character one Skill map. `skills` holds Skill to rank and
`skillSources` holds a text label: racial, background, class, or selected. Rank 0
is not possession, so it is never stored, and a spend to rank 0 removes the Skill.
A Race grants each id in its `racialSkills` array at rank 1, and a Class grants each
Class and automatic Skill at rank 1, in a Game with ranks or without them. Core
reads both grants itself; the consumer supplies no grant ranks, and a grant spends
no points. The first rank of a granted Skill is free:
`paidSkillRanks()` returns only the ranks bought with points, and the budget's
`spent`, `validateSkillPoints`, and the Class-change check use it. A spend on a
granted Skill keeps its grant label, and points cannot remove a grant. Points buy
every rank after the free one, so a granted Skill raised to rank 2 costs 1 point.
The receipt's `selectedSkillRanks` lists the character's total ranks. The four
Skill getters are read-only views by label; there is no setter per label.
Contract 1.23 makes two Skill calls and no more. `Game.setSkills(character,
source, ranks)` gives Skills from one source for creation and for a change. The
call lives on the Game, which owns the rules, and every other class and consumer
calls it there. A given Skill is at
least rank 1, a Skill already held keeps a higher rank and its label, and an
unknown Skill is ignored. The `selected` source is refused there, because points
buy those ranks. `spendSkillPoint(game, skillId, rank)` is the only way to spend,
raise, lower, or remove a point-bought rank, and it keeps a grant's free rank. The
session applies a whole answer by calling `spendSkillPoint` for each changed Skill,
lowest rank first, so a refund frees points before a raise. Construction uses the
same two calls. `setSkills(Map)`, `setSkills(Map, source)`, `setSkillSources`,
`setRacialSkills`, `setBackgroundSkills`, `setClassSkills`, `setSelectedSkills`,
`applySkillPlan`, and the public `applyClassGrants` are gone.
Contract 1.22 closes two gaps. `Game.setSkills` refuses a lower rank or a rank above
the cap with `IllegalArgumentException`, and `construct` turns that refusal into a
diagnostic instead of a character. The session applies a whole answer by spending
each changed Skill, lowest rank first, on a copy of the character; if any spend is
refused, it puts the copy back and refuses the whole answer, so no partial plan
stays. With the options Core offers, that refusal path is defensive: the plan check
and the offered ranks should stop a refused spend first.

Contract 1.24 makes the Game the program for Character Creation. Every Character
Creation call a consumer needs now lives on the loaded Game: `createCharacter`,
`setSkills`, `setCharacterClass`, `skillPointBudget`, `spendSkillPoint`, and
`validateSkillPoints`. `GMRCharacter` keeps its data and read-only views and has no
public method that takes a Game. It has package-private writers (`writeSkills`,
`writeSkillRank`, `resetClassState`, `recordCharacterClass`, `applyClassGrants`) that
only `Game` calls, and construction is a package-private static that only
`Game.createCharacter` calls. Consumers hold the loaded Game and operate from it.
The survey also found entry points outside this slice that still take a Game and
belong on the loaded Game under the same rule: `CharacterCreationSession.start`,
`AttributeGenerationSession.start`, and `SkillPointBudget.of`, then the `GameSaveIO`
and `SessionDocument` utilities. They keep working as they are. `GameIO` was closed
at contract 1.27 (`readGame`, `loadGame`, `writeGame`, `writeGameSilent` only). The
migration order is a TODO item.

Contract 1.25 makes `Game` the only way to change character state. Every setter on
`GMRCharacter` is package-private, so only `Game` and the element class itself can
call it. Consumers read through the public getters and change the character only
through `Game.createCharacter`, `Game.setSkills`, `Game.setCharacterClass`,
`Game.spendSkillPoint`, and the other Game calls. `CharacterFile` in the builder no
longer has setter wrappers, and its legacy migration branch is gone: a `.gmrf`
without a `character` object loads with an empty character. `new GMRCharacter()`
still makes an empty character that a consumer cannot fill, and the builder needs
it for auto save before a session starts.
Contract 1.26 removes the legacy fields. `CharacterFile` now holds only its
`character` object, with no deprecated `characterName`, `race`, `attributeScores`,
Skill maps, or other old fields, and no `readObject`/`clearLegacyState` code.
Contract 1.27 removed the `GameIO` migration hook and made `GameIO` only write and
read a Game object. Contract 1.28 removed the remaining legacy fields and
serialization-compatibility code in these classes:
- `HPMethod`: the stale legacy field-name comment, `readObject`, and the
  `calculateLegacyAverageGain` name (now `calculateAverageGain`).
- `AttributeGenerationMethod`: `LEGACY_DICE_SUBSTITUTION_ID`, the mirroring of the
  three dice-substitution fields into a synthetic `RollAdjustmentMethod`, all
  sync helpers, and `readObject`. Dice substitution and roll adjustment methods are
  now two separate models.
- `Weapon` and `NaturalWeapon`: the legacy `setDamageRoll(String)` setter and the
  raw `damageRoll` text field. Damage is only the dice fields (`damageDiceCount`,
  `damageDiceSides`, `damageDiceModifier`, `setDamageDiceSpec`). The weapon editor
  in `ApiRoutes` now parses simple `NdM+K` text into a `DiceSpec`.

Still present in core: the per-class `cleanupOrphanedReferences` methods (now
unused by `GameIO`), and the notation parsing in `Spell` and `Effect`.
A Class change starts the Skill plan fresh. It clears the old Class Skills and every
Skill that points bought, keeps Race and Background grants, and applies the new
Class grants. It does not refund, move, or convert old points, and it never refuses
a Class because the old plan was larger; the player spends the new allowance from
zero.
`CharacterFileRoundTripTest` in `gmrules-builder` writes a `.gmrf`, reads it back,
and checks that a class-granted Skill raised to rank 2 keeps rank 2, its `class`
label, and 1 paid point.

Contract 1.15 is a cleanup of the same slice. The budget holds one cap map and no
blanket Class or other cap fields; `skillCapFor(id)` is the only cap read.
`isAutomaticSkill`, `rankCapFor`, `Outcome.missingPoints`, and the session's
duplicate `budget()` accessor are gone. `spendSkillPoint` builds one budget per
call, and the session validates the plan once. The Class answer needs no separate
eligibility search because the decision protocol already checked the option.

Contract 1.3 adds TODO P2.3: `Contribution` with `ContributionKind` provenance,
`ContributionLedger` with monotonic revision and transitive retraction,
`ContributionChange` faults, and `RulesRevision` for character-to-Game binding.
The randomness half of P2.4 is also done through `RollTape`, which records rolls
or replays them exactly; `random.replay` is SUPPORTED. One tracked end-to-end
test joins the parts: `ContractEndToEndScenarioTest` checks the contract, answers
a decision, records the answer in the ledger, retracts a dependency, and replays
the recorded rolls. Next core step is the rest
of P2.4: versioned session format, save and resume, generation receipt. Then P2.5
runs the protocol end to end.

Governing architecture rule: core is the only executable authority for rules and
mechanics. Descendant applications are purpose-specific UIs, automators, bridges,
or derived database/spreadsheet projections. They may supply runtime context and
react to core outputs, but must not reproduce core calculations. A video-game
consumer, for example, receives `AttackSuccess.SUCCEEDED` and plays its hit behavior;
it does not calculate the Attack, Defense, comparison, or equality rule itself.

This rule applies to the whole platform, not only Character Generation and
Combat. Everything needed to operate a `.gmrf` must be reachable through a
published, versioned Game contract: capability discovery, legal operations and
decisions, authoritative outcomes and state changes, structured events, and
explicit incompatibility responses. The boundary is transport-neutral. A
consumer may call the loaded `Game` in the same process, a background JVM, a
service, or a language bridge, but it may not inspect configuration to infer a
formula or maintain a game-specific fallback. The product promise is that a VTT
implements a compatible contract once and can run any compatible GMRules Game.
Movement, spellcasting, and every later rules domain inherit this ownership rule.

## Explicit Object and Runtime Contract (2026-09-06)

John's requirement is that all consumers remain mechanically dumb. Every game
element's data and executable behavior belongs in Java core, including the
interpretation of mechanical strings, flags, and booleans. The authoritative
character is a Java object whose member arrays/collections contain actual Java
objects for Skills, gear, modifiers, and other elements, identified and linked
through stable IDs. Do not substitute a bag of IDs that consumers must interpret.

**Rule: every consumer requires a loaded Game object, and relies on it.** A
consumer loads the `.gmrf` Game, holds that Game, and asks it for every rules
operation. It does not make a character, set a Class, give a Skill, spend a point,
or decide a rule on its own. In core, each such call is a method on `Game`:
`createCharacter`, `setSkills`, `setCharacterClass`, `skillPointBudget`,
`spendSkillPoint`, and `validateSkillPoints`. Element objects hold data and
package-private writers that only the Game calls. A consumer that has no loaded
Game can do nothing.

An operation such as `resolveAttack(attacker, defender)` receives character
objects. This is an illustrative operation, not a finalized method signature.
Core traverses their internal collections and ID relationships, resolves the
applicable Skill/Gear/Modifier objects, and invokes their behavior. Core owns
applicability, modifier assembly, validation, mechanical sequencing, and state
changes. Objects may delegate common operations to shared core implementations.
Consumers submit choices/context and present results; core determines when a
player decision or reaction is needed and returns the legal answers. Consumers
must not translate rules strings into mechanics or coordinate repeated partial
calculations to complete a rules operation.

The loaded `.gmrf` Game may be accessed through direct Java references or hosted
in a background JVM, whichever suits the consumer. Both paths must expose the
same authoritative behavior. Transport handles/IDs and data projections may
represent objects across a bridge, but core resolves them to the authoritative
Java objects; the bridge only translates transport. Java serialization restores
the object graph using compatible runtime classes; it does not embed method
bytecode in the `.gmrf` stream.

This is the required architecture, not a claim that the complete character or
combat-session contract is already implemented. Preserve it while defining the
three-system support matrix and completing the contracts below.

### Core Character Ownership Established (2026-09-06)

`gmrules-core` now owns `com.gamemaker.gmrules.GMRCharacter`. It has a stable
character ID, source Game ID/name/version/hash metadata, and actual core objects
for the currently supported Race, Background, Class, Attribute scores, distinct
Race/Background/Class/selected Skill ranks, spells, weapons, armor, equipment,
currency, provisional money/Defense values, and roll-adjustment accounting.
Definitions are snapshotted once when entering the character, preserving their
stable IDs while isolating characters from later mutable Game edits and one
another. Collection reads are structurally read-only and do not serialize the
object graph on ordinary access; consumers must treat the returned
character-owned definition snapshots as read-only.

`GMRCharacter.ConstructionInput` is the small core-owned boundary for current
choices and values. `GMRCharacter.construct(Game, input)` performs registry
resolution and assembly and returns explicit missing-reference or wrong-type
diagnostics. Empty optional Race, Background, Class, and Currency IDs remain
intentionally absent. Web `CharacterFileBuilder` now only translates
`CharacterDraft` into that input.

Builder `CharacterFile` remains at its original fully qualified name as a v1
serialization compatibility shell and persistence wrapper around one
`GMRCharacter`. Old object files migrate retained fields on read; files without a
character ID receive one during migration, and later saves preserve it.
Lightweight drafts now preserve character ID and Game name/version, while
object-to-draft conversion includes the previously omitted racial Skills and
traits.

This is structural construction, not complete Character Generation validation.
Scores, money, and Defense are still provisional. Item-instance identity,
specializations, multiclass state, general resources, combat state, and core
legality/combat-readiness validation remain open; a Weapon ID still identifies a
catalog definition rather than one uniquely owned item.

Verification on 2026-09-06: focused ignored core/builder tests cover core-only
construction, stable character and definition IDs through serialization,
explicit missing/wrong-type diagnostics, isolation, all supported object and
lightweight fields, racial Skill/trait conversion, and a representative
pre-change serialized fixture. Full `mvn test` passed 121 tests. Full
`mvn package` passed the same 121 tests and rebuilt `target/gmrules-app.jar`.
`git diff --check` passed after the final documentation update. The first attempt
at each final Maven command encountered the sandbox's intermittent classpath/JAR
access denial immediately after compilation; unchanged reruns passed.

The local earlier-importer comparison at `<local source checkout>` supplied
a cruncher plus an ORC pack, not the complete earlier-importer host/combat implementation or
Hedron. Useful abstractions include dependency-ordered calculations, reusable
build operations, parameterized definitions, and modifier provenance/stacking.
Do not equate descriptive rule data with executable support: required behavior
must be demonstrable through core contracts without consumer interpretation.

## Resume Here: Contract-Driven Character-to-Combat PoC

### ORC Level-One Provisional Conversion Verified (2026-09-07)

John approved a first conversion batch limited to level-one Character Generation
plus direct ORC dependencies, and approved a first-class core `Action` model rather
than collapsing actions into `Skill`. The interrupted implementation has now been
regenerated and verified. Do not restart the design audit or mark the two-ruleset
prerequisite complete. John directed that the active pass remain ORC-only: finish
the ORC source-field-to-core-member mapping before inspecting, mapping,
or implementing the second system.

Committed implementation in `1cfe9a9`:

- New core `CatalogMetadata`, `GameLicenseNotice`, and `GameDiagnostic` types retain
  typed element provenance, structured distribution notices, and explicit
  provisional/unsupported capability diagnostics without preserving or exposing
  the source pack rules DSL.
- New core `Action extends GameElement` and `Heritage extends GameElement` types are
  registered through new `ElementRegistryKey.ACTIONS` and `.HERITAGES` registries.
  `Action` has a future-facing core mechanic-key association collection; no action
  execution was invented in this batch.
- `Game` now serializes the new registries, license notices, and catalog diagnostics,
  and exposes `registerElement(...)` as the core registration boundary. Legacy Game
  deserialization initializes all new state.
- `GameElement` now serializes defensive `CatalogMetadata` and normalizes it when
  older element streams are loaded.
- `GMRCharacter.ConstructionInput` now accepts an optional Heritage ID. Core resolves
  it, snapshots the actual `Heritage`, distinguishes absence from invalid identity,
  and rejects a restricted Heritage paired with the wrong Race/Ancestry through an
  explicit `INVALID_SELECTION` diagnostic.
- New reactor module `gmrules-json-converter` contains the permanent offline
  `OrcLevelOneConverter`, report, and CLI. It reads ignored local
  `games/orc-source`, accepts exact `system.publication.license == ORC`, excludes OGL and
  unknown licenses, uses source pack IDs only in a transient source-to-core join map,
  creates new core identities, selects level-one seeds, traverses non-description
  mechanical references, and writes only to ignored `target/generated-games/`.
- Converter mappings currently produce Race, Heritage, Background, CharacterClass,
  Skill categories/types, Action, Spell, Weapon, Armor, Equipment, Deity, Status,
  six Attributes, and the standard ORC Skills. source pack rule-element keys are retained
  only as unsupported-type diagnostics on element metadata; consumers must not run
  them.
- Focused ignored local tests were added at
  `gmrules-core/src/test/java/com/gamemaker/gmrules/ActionHeritageLocalTest.java` and
  `gmrules-json-converter/src/test/java/com/gamemaker/gmrules/converter/OrcLevelOneConversionLocalTest.java`.

Final verified checkpoint:

- Full `mvn test` and `mvn package` passed 132 tests: 38 core local, one converter local, 61 Attack
  audit, eight combat PoC, and 24 builder local tests.
- The regenerated target artifact contains 31 Races, 198 Heritages, 232 Backgrounds,
  28 Classes, 1,151 Skills, 482 Actions, 402 Spells, 237 Weapons, 50 Armor entries,
  486 Equipment entries, 447 Deities, and six Attributes. The scan excluded 5,340
  OGL records and found zero missing/unknown licenses.

- Seven ORC Heritages (Dijiang, Gandharva, Kanchil, Leungli, Palace Echoes Kitsune,
  Shimmertongue Nagaji, and Tsukumogami Poppet) reference OGL-only Ancestries. The
  converter now omits them rather than leaving invalid relationships and emits
  `OMITTED_HERITAGE_ANCESTRY` warnings. Expected Heritage count is 198.
- Level-one class item grants now resolve to core Skill IDs through
  `CharacterClass.automaticSkillsPerLevel`; Background trained Skills and granted
  feats resolve through `Background.backgroundSkillIds`; Ancestry features resolve
  through `Race.racialSkills`; and Heritage `GrantItem` rules resolve through
  `Heritage.grantedSkillIds`.
- Source UUID references may contain source IDs or display names. Registration now
  creates transient lookup aliases for both forms. The duplicate class-feature
  wrapper `Shield Block` aliases to the actual Feat Skill instead of creating a
  second Skill. The local converter test now asserts the class receives that actual
  Skill ID and that the final Game has no ERROR diagnostics.
- The generated Game reports eleven warnings: the duplicate `Shield Block`, the seven
  omitted Heritages, the provisional level-one scope, unsupported source rule
  elements, and unsupported Attribute Generation. It reports no ERROR diagnostics.
  `git diff --check` passes.

Resume at `TODO.md` P0.1: produce the complete ORC source-field-to-core-member
crosswalk. Classify each relevant field as mapped,
core-refactor-required, explicitly unsupported, or intentionally omitted, including
relationship resolution and diagnostics. Do not inspect, map, or implement the second system in
this pass. Work in the current shared Builder order, one Character element at a
time. Advance without a separate manual acceptance gate when mapped fields,
relationships, and operations resolve through core `Game` and `GMRCharacter`
ownership and focused verification passes. Dice Options may be filled manually
later. ORC needs no Attribute category; the existing six core Attributes are
sufficient, with transient short-slug aliases still required for later references.
Keep boosts, flaws, and key-ability decisions with their owning later elements and
generation contracts. After completing the ORC mapping, return separately to the second
conversion. Leave the prerequisite unchecked until John explicitly confirms both
conversions are finished; then start A2.1, select the third demonstration Game,
build the support matrix, and choose the first complete delivery boundary.

The first detailed increment, Attribute Categories and Attributes, is now mapped in
`OrcCharGenMapping.md`. The converter retains the six existing core Attribute
definitions and now adds transient `str`/`dex`/`con`/`int`/`wis`/`cha` aliases to
their fresh core IDs. Missing alias targets emit `ATTRIBUTE_ALIAS_TARGET_MISSING`
as an ERROR. No scores, boosts, flaws, key-ability decisions, modifier calculation,
or generation sequencing were pulled forward. Focused core/converter tests pass
40 tests total, including the new alias assertions and a full source conversion
with zero ERROR diagnostics. John removed the per-element manual acceptance gate;
advance to Attribute Generation, the next shared Builder element. Full `mvn test` and
`mvn package` also pass all 133 tests and rebuild `target/gmrules-app.jar`.

Attribute Generation is now completely crosswalked in `OrcCharGenMapping.md`.
The converter preserves canonical Strength-through-Charisma order, clears the
inherited default dice type, stores an explicit empty generation-option list, and
emits `UNSUPPORTED_ATTRIBUTE_GENERATION`. It does not expose boost arrays or encode
them as point buy. The crosswalk records all 31 Ancestry shapes, 232 Background
shapes, 28 Class key-ability shapes including one feature-owned exception,
and every current Builder generation field. The required future boundary remains a
system-agnostic typed decision/contribution session with provenance, dependency,
retraction, persistence, and authoritative final state; no source-named core API was
added. Focused tests, full `mvn test`, and full `mvn package` pass all 133 tests,
including generation capability/order persistence. The mapping pass continues at Hit Points
(`TODO.md` P0.1).

The entire local `games/` tree is ignored and must never be added to Git. It contains
conversion inputs and reference checkouts that may mix redistributable and licensed
content. Generated conversion output remains under ignored `target/generated-games/`.

No server was started. The Java process left by the interrupted Maven run was
stopped before this checkpoint. The local source pack directory remains ignored and
must never be added to Git. Do not overwrite any user/runtime `.gmrf` or `.gmcf`.

John's immediate priority is complete core-owned Character Generation and a usable
character file, followed by the action-sequence consumer. Revised `CharGenPlan.md`
defines four gates: resumable session foundation, first complete Game, three-system
proof, and product presenter. Phase A step A1 (A1.1 through A1.5) is complete in
`CharGenAudit.md`. The file inventories current core operations, `GMRCharacter`
construction, builder/web adapters, browser stages, persistence, and verification,
then classifies every responsibility by current and required owner. It records 16
explicit builder/browser mechanics that must eventually move behind core contracts;
no migration was implemented. A1.3 confirms write-boundary snapshot isolation and
stable definition IDs, while identifying live element/nested-collection getters,
public character setters, result/file aliases, live Game registries/mechanics, and
cached DraftStore Games as mutation paths outside core operations. The focused core
ownership probes, focused builder alias probe, full reactor tests, and reactor
package pass; the first builder attempts hit the intermittent Windows Maven
classpath `Access is denied` failure, then passed unchanged after packaging rebuilt
module outputs. A1.4 maps both `.gmcf` encodings and confirms current object/text
round trips, racial Skill/trait conversion, and one-time legacy ID migration. It
also records that source hash/version are not validated, no generation receipt or
core character/session persistence contract exists, object imports lack the
`GameIO` deserialization filter, and object-to-lightweight conversion cannot restore
draft-only Skill-point configuration or starting-money method. Its published A1
findings are now the concise ownership map, 12 dependency/authority violations,
compatibility map, and ordered core migration set. Resume at the added single
Pre-A2 data prerequisite in `TODO.md`: convert both JSON rulesets to `.gmrf`, and
do not mark it complete until John explicitly confirms both conversions are
finished. The full earlier-importer 0.1.0 audit is preserved in
`JSON_to_gmrf_OpenQuestions.md`. The standalone ORC JSON is byte-identical to the
ORC system pack. Contrary to the initial hypothesis, the source plugin has no hidden
Python option definitions; generic Cruncher recalculates caller-supplied state and
does not execute the class `features` or `choices` arrays as Character Generation.
Fifteen level-1 class-choice families and most symbolic features lack definitions.
The complete PF2ools checkout does not fill that gap: its generated datatype index
has backgrounds and support records but no classes, ancestries, heritages, feats,
spells, or equipment; only six records, all backgrounds, are from its sole
ORC-identified source. Its scripts only index and bundle existing data. John has
now supplied the complete ORC packs under ignored `games/`; never add that
local source tree to Git because it mixes redistributable and licensed content. Each
object is expected to identify its license at `system.publication.license`. Analyze
the packs by accepting only records explicitly marked `ORC` and ignoring records
marked `OGL`; treat missing, blank, or unknown license values as excluded with an
explicit diagnostic. Do not infer permission from a pack, source, directory, or
related record. The completed first converter batch uses the scoped source plan in
`OrcSourceFolderPlan.md`, follows ORC-only references, and excludes unrelated
bestiaries, pregens, macros, and campaign content. The source pack `class-features/`
records supplied the fifteen choice families absent from earlier-importer, including Hunter's
Edge candidates and Patron.
John designated source records as authoritative over conflicting earlier-importer
catalog/progression data. The scoped scan found 12,479 ORC definition records and
1,561 ORC support records, with no missing license fields. The source resolves the
background feats and revised class options. The converter uses the source's class-feature
progression rather than the earlier importer's legacy requirement. John selected,
and the implementation preserves, an explicitly provisional level-one catalog with
resolved core object relationships, unsupported-capability diagnostics, and no
claim of automated legal Character Generation. Higher-level-only content remains
deferred, and no consumer may execute or interpret source pack rule elements.
After both conversions, resume A2.1, select the third materially different milestone Game,
build the support matrix, and choose the first complete delivery boundary in plan
order.
Establish revision binding, contributions/dependencies, persistence, documentation,
and consumer tests early. Sessions retain their original Game revision; migration
requires explicit core revalidation. Defer new UI work until core proof, then
choose adaptation or replacement from the audit; replacement is not mandatory.
The broader funding milestone below remains in place.

John clarified the near-term partner/funding goal on 2026-09-02. The target is
not independent completion of the existing Character Generator and Attack
Resolution screens. It is one vertical architecture proof: load a `.gmrf` Game,
generate two legal combat-ready characters from that Game, and run their combat
from start to a rules-defined conclusion using public core contracts only.

The completed proof must support at least three materially different combat
systems. Each system must generate two characters and complete combat in fully
automated and player-input modes. Human, automated, and mixed control should
differ only in who answers the same core decision requests. The contract must
cover Attack, Defense, Damage Calculation, Damage Mitigation, Harm Resolution,
the resources/statuses required by the selected systems, and defeat/end
conditions. Preserve structured intermediate events so consumers can explain,
animate, pause for reactions, transmit, or replay combat without calculating it.
This character-to-combat slice is the first proof of the universal contract, not
the architectural boundary. Do not expand the immediate PoC to movement or
spellcasting unless one of the selected systems requires them, but do not design
the PoC contract in a way that makes those domains require consumer mechanics.

Treat all existing consumers as provisional. The web Character Generator,
external `C:/Users/John/IdeaProjects/untitled/gmrules-character`, tracked Attack
audit, and current one-round combat PoC are evidence and scaffolding, not
architectural constraints. Rebuild a consumer from near scratch when that is
safer than extracting locally owned calculations. The governing test is: can a
new application load the Game, submit only decisions/runtime inputs, and obtain
complete character and combat outcomes without reading another consumer?

### Current Attribute Generation Foundation

`AttributeGenerationMethod.generateAttributeRollValueSets(...)`,
`AttributeGenerationMethod.adjustAttributeRolls(...)`, and
`AttributeGenerationMethod.getAttributeScores(...)` form the current core
runtime boundary. Package-private `AttributeGenerationResolver` contains the
stateless implementation. Requests contain player decisions; results return
authoritative scores, candidate step results, Point Buy totals, category
accounting, completion, and explicit failure reasons. `Game` supplies the method,
ordered Attributes, generation options, and Attribute Category registry.

Category-budget Point Buy is implemented in core. Creator mode maps every loaded
Attribute Category to a fixed pool. Player mode requires every named slot and
every loaded category exactly once. Each Attribute spends only from its category,
an individual negative remainder blocks completion, aggregate totals are
returned, and `minimumPointsToSpend` remains one global minimum. Slot assignments
persist through lightweight and object-backed character files.

Pre-assignment roll adjustment is now creator-authored rather than a fixed
Substitution special case. `RollAdjustmentMethod` supports fixed replacement,
raise-highest-to-floor, ratio-based transfer, and resource-funded increase.
Core-generated roll identities survive each operation; the result describes legal
target/source/amount decisions and returns authoritative values, deltas, per-method
uses, resource costs/spending, and next options. The Rules Builder edits the
collection through one list endpoint, and the Character Generator renders the
core-described choices before assignment. Old fixed-substitution rules migrate to
`legacy-dice-substitution`; generic accounting persists in both character-file forms.

The web backend routes roll, generic adjustment, legacy substitution, and resolve
requests through that gate.
The web Point Buy scope fault is fixed (2026-12-14). Category setup values such as
`usesCategoryBudgets`, `categoryPointSlots`, and `categoryAssignmentMarkup` were
declared inside `renderCharGenAttributes()` but used by the separate
`renderCharGenPointsBuy()` function. The Point Buy screen now reads one shared `buildCharGenCategoryPointContext(method)`
helper, which derives the category context and the assignment markup and prunes
stale saved slot assignments. The Attributes screen never used those values, so
it holds no copy. This
workspace's Node checked the file (`node --check`) and ran a helper harness; the
earlier Windows sandbox had no Node. Launcher smoke of shared, creator-fixed, and
player-assigned Point Buy is still John's to run, and consumer repair is not core
completion.

Ignored `AttributeGenerationGameLocalTest` and `RollAdjustmentLocalTest` cover the current generation gate,
including creator-fixed and player-assigned category pools. Builder local tests
cover category configuration and both character-file persistence forms. Full
`mvn test` passed 115 tests on 2026-09-02: 28 core local, 61 tracked Attack audit,
eight combat PoC, and 18 builder local tests. The Attribute Generation tests are
still ignored local verification; add a tracked downstream audit that depends
only on `gmrules-core`.

Race is the first post-Attribute step currently routed through core. Public `Game` operations
return Race options evaluated by core for playable status and minimum/maximum
Attribute bounds, plus stable Race Skill, trait, and fixed Attribute-modifier
application data. The web Race stage calls that gate and persists returned
Skill/trait applications; its JavaScript eligibility formula was removed.
This remains incomplete for the revised goal: creator policy must still decide
whether a non-viable Race/Class choice is rejected or may invoke configured roll
adjustments, and core must return the warning and legal repair decisions.

Background is now the second completed post-Attribute step. Public `Game`
operations return only Backgrounds legal for the supplied optional Race ID and
Attribute scores, revalidate a stable selection ID, and return the one-time
starting Skill-point, money, and Skill package. Background stores stable Race
limits in its generic array handler; empty means unrestricted, and the limit is
inactive when no Race is selected. The web stage calls this gate and no longer
evaluates Attribute requirements. The Rules Builder can author the Race limits.

After the deferred Race/Class repair-policy pass, audit Class, Skill, equipment, weapon, armor, health,
starting-resource, Defense, and final-validity calculations. Move every formula,
eligibility rule, application rule, and state transition required for a
combat-ready character behind core contracts. Do not expand a descendant to fill
a missing core contract.

The repository is web-first at the product UI layer. John explicitly removed the legacy Swing `UI` package and its `App.java`/`Main.java` launchers on 2026-08-05; do not restore or maintain them. Purpose-limited contract demonstrations may use new thin consumers and need not inherit the current web calculations or stage structure. If a future general standalone product UI is requested, design it anew from the accepted product workflows after the core contracts are settled.

The Rules Builder now presents the internal `EffectType` registry as **Affected Systems**. The revised guidance defines entries as rules areas or recurring interactions that actions, events, Effects, and Statuses can change or invoke. Navigation, collection and inline editors, Effect/Status fields, confirmations, toasts, and visible API errors use the new term. Java names, API routes, serialized keys, and the existing defaults remain unchanged. John launcher-smoked and accepted this terminology pass on 2026-08-07.

## Completed Spreadsheet Schema CSV Package

John requested a resumable set of header-only CSV files under `spreadsheet-schema/`, one per concrete spreadsheet-relevant `GameElement`, for a spreadsheet specialist to turn into automation sheets. Use canonical model field names, repeat inherited fields in every applicable CSV, and keep list/map relationships as collection-valued columns in their owning object CSV. Do not create separate relationship files. All stored fields on included objects belong in their CSV even when mechanics consume them or they resemble persisted instance state; John explicitly applied this rule to `Attribute.modifierMap` and `Attribute.scoreBonuses`, and it also governs the state-like fields on `Effect`. Exclude abstract bases, registry/helper infrastructure, external builder workflow bookkeeping, and resolution-mechanic objects themselves.

The planned inventory contains 33 CSVs: `Game`; atomic/reference objects `AdvantageType`, `Attribute`, `AttributeType`, `EffectType`, `EquipmentType`, `FlawType`, `MovementType`, `SkillCategory`, `SoftwareType`, `SpellComponents`, and `SpellSchool`; character objects `Advantage`, `Background`, `CharacterClass`, `Flaw`, `Race`, and `Skill`; game-content objects `Armor`, `Creature`, `Currency`, `DamageType`, `Deity`, `Equipment`, `Material`, `NaturalWeapon`, `Pantheon`, `Software`, `Spell`, and `Weapon`; and support objects `Ability`, `Effect`, and `Status`.

After every CSV, immediately update `PROJECT_STRUCTURE.md`, `PROJECT_NOTES.md`, and this handoff with the completed filename and next object so interruption is recoverable. Do not run Maven tests for this documentation/data-shell task; verify only that the selected stored model fields and inherited fields are represented in the CSV header.

The Type CSVs retain all stored type/configuration fields; `EffectType` currently adds none beyond inherited fields. `Attribute.csv` includes score bounds, type/category, `modifierMap`, and `scoreBonuses`. Re-audited `Game.csv` includes stored Attribute-modifier/default-bound data, custom dice ranges, Attribute Generation configuration/options, and logical dice/weight-unit collections; it still excludes completed-stage UI state, registries/helpers, and the resolution-method objects.

CSV progress: complete. All 33 planned object CSVs are present through `Status.csv`. Final static review verified the complete inventory, one unique nonblank header row per file, 999 represented columns, model-field coverage for all 32 non-Game objects, and the documented selected-field coverage for `Game.csv`. No build or application tests were run because this package contains schema headers only. Unless John requests revisions to the CSV boundary or naming, resume normal feature work at the Attack/Defense routing section below.

## Existing Attack Resolution Consumer Audit Findings

Attack/Defense backend work began with `GameMechanics.AttackMethod`, a `GameElement` carrying the shared dice configuration plus a signed `singleRollModifier`. Negative rolls and die sides normalize to zero. Dice per Roll normalizes by count mode: a fixed/standard count is at least one, while an adjustable base pool may be zero so Attributes, Skills, gear, or other systems can build the actual pool. The modifier is unrestricted, defaults to zero for older rulesets, and is added only when exactly one attack die is rolled once. Deserialization reapplies the dice invariants. `Game.attackMethod` is eagerly initialized as `new AttackMethod("Attack Method")`; its setter normalizes null to a fresh default, and `Game.readObject(...)` repairs the absent member when older `.gmrf` files are loaded.

John directed implementation into three Rules Builder screens: Attack Method, then Defense, then Attack Resolution. Attack Method replaces the former Armor Class sidebar stage after Hit Points, exposes its author-facing configuration through authenticated GET/POST endpoints, autosaves on change, and offers either a shared dice roll or source-driven attack values. `singleRollModifier` is temporarily exposed for the one-die/one-roll path so exported rulesets can visibly demonstrate core modifier behavior in the combat PoC; it remains signed and retained while hidden. John launcher-smoked and accepted the original screen on 2026-08-11, but the modifier addition still needs his smoke. Cosmetic cleanup is deferred.

Defense and Attack Resolution are now implemented directly after Attack Method and before Currency. Defense exposes passive value, active roll, attack-generation adjustment, and no accuracy defense. Its conditional sections cover final versus adjustable passive values; additive, roll-under, and success-count active rolls; complete dice configuration; and all five attack-adjustment methods. Attack Resolution exposes attack-versus-passive, opposed results, defender-versus-threat, and automatic contact; comparison and reusable equality handling; automatic outcome key; stable attack-source route Add/Edit/Remove/default management; and validated nonoverlapping outcome bands. Both screens autosave, validate active configurations before Continue, use the shared tutorial/description/localization/navigation systems, and still exclude parry, soak, armor reduction, and damage.

Do not remove the legacy `/api/drafts/{id}/armor-class` endpoints yet. The Rules Builder no longer exposes Armor Class, but the Character Generator's final Armor screen still reads that calculation.

The implemented architecture separates generation, resolution configuration, and later damage:

- `AttackMethod` configures and executes the common dice-based attack generator. A standard count is final and has a minimum of one; a nonstandard count is the base pool that Attributes, Skills, Effects, gear, or other systems may adjust and may begin at zero. Its first modifier contract is deliberately narrow: `singleRollModifier` is one signed direct adjustment to the derived result of exactly one die rolled once, with set/add/subtract methods. It does not affect raw dice, external values, pools, or multiple rolls.
- Card-based and other source-driven systems supply their completed scalar through `AttackMethod.useSuppliedAttackValue(...)`; they do not bypass the core runtime contract.
- Core `DiceRoller` owns complete-roll generation. `GeneratedValue` retains immutable raw rolls, optional scalar output, availability, and an explicit reason when the configured rules cannot yet produce one scalar. Its injectable roller supports deterministic tests and language bridges without moving mechanics into consumers.
- `DefenseMethod` configures and executes initial defense generation: passive value, active roll, attack-generation modifier, or no accuracy defense. Active additive totals and unmodified success counts are derived in core; unresolved roll-under and modifier semantics remain explicit indeterminate results. Attack modifiers support flat adjustments, difficulty dice, removed dice, disadvantage, and threshold adjustment.
- `AttackResolution` configures and executes attack-versus-passive, attack-versus-defense-result, defender-versus-threat, and automatic-contact resolution. It supports meet-or-exceed, strict exceed, lower-wins, success-count, and outcome-band comparisons, a reusable `attackerWinsTies` equality boolean, and attack/defense/margin outcome metrics. Its core-owned `ResolutionInput`, `ResolutionResult`, and `AttackSuccess` contracts let consumers supply generated values and receive the ruleset's answer without recreating comparison formulas.
- Hybrid attack-source routing lives in `AttackResolution`. Each attack explicitly selects a stable `AttackSourceRoute` id; an explicitly configured default is the only fallback. Routes identify `AttackMethod`, card, Attribute, Skill, gear, or other sources and may carry a collection key plus stable source reference.
- Parries, reaction costs, soak, armor reduction, and other later result modifiers are deliberately excluded from `DefenseMethod` and initial Attack Resolution. Soaking armor belongs to the later damage/mitigation contract.

`Game.defenseMethod` and `Game.attackResolution` are eagerly initialized, normalize null setter input, serialize with the ruleset, and are repaired by `Game.readObject(...)` when older `.gmrf` files lack them. Both are exposed through the Rules Builder API/UI. Preliminary core generation and resolution runtime results now exist; they still need expansion when later damage and effects establish which additional generated and computed values must survive.

Focused ignored verification `AttackDefenseResolutionLocalTest` covers all four defense families, numeric normalization, explicit route selection and default fallback, defensive copies, outcome-band validation/resolution, non-null `Game` ownership, legacy absent-field repair, and complete serialization. `AttackMethodGameLocalTest` continues to cover the attack generator. The 2026-08-11 `mvn package` run after the Defense/Resolution UI/API pass passed all 28 local tests and rebuilt `target/gmrules-app.jar`. Focused static checks verified route wiring, DOM references, unique per-screen IDs, and all 119 directly referenced English/French combat localization keys; `git diff --check` passed and port 8080 was free afterward. Direct JavaScript syntax verification was unavailable because `node` is not on the sandbox command path. John still needs to launcher-smoke Defense and Attack Resolution.

John requested an executable sufficiency audit rather than further speculative design. The tracked Maven module `gmrules-attack-resolution-audit` depends only on `gmrules-core` and acts as a downstream consumer. `AttackSequenceConsumer` delegates both value generation/derivation and resolution to core. `AttackSequenceConsumerTest` covers all four modes, five comparison methods, both equality settings, three outcome metrics, six source kinds, default routing, raw attack dice, signed single-roll modifier behavior and serialization, the mode-dependent fixed/pool Dice per Roll minimum, all four attack-pool reducers against passive Defense, value-producing defense cases, a direct core-only generate-then-resolve flow, the initial roll-direction/target-source choices, a four-comparator matrix, legacy migration, and chart-owned equality. Pool coverage explicitly exercises strict and inclusive over/under resolution for highest, lowest, and sum plus inclusive over/under per-die thresholds and final equality for success counts. A reflection-based coverage guard includes the pool-method registry and fails when a new Attack Resolution constant is added without updating the scenario inventory.

The audit result is mixed and concrete. Core owns raw dice generation, currently determinate Attack/Defense scalar derivation, selection of the configured Resolution section, automatic contact, ordinary scalar comparisons, margin as attack minus defense, defender-versus-threat inversion, equality, route selection, and returned success state. For one attack pool against passive Defense, `AttackResolution` persists a pool method and reduces the raw pool by inclusive success count, highest die, lowest die, or sum. All four preserve raw rolls in the returned available `GeneratedValue`. Success-count direction selects `>= threshold` or `<= threshold`, more counted successes remain better, and final equality against the Defense requirement follows `attackerWinsTies`. Highest, lowest, and sum use the shared over/under direction and equality directly against passive Defense, selecting `>`, `>=`, `<`, or `<=`. The one-die modifier remains excluded from pools. Attack Resolution intentionally answers one attack; the future core combat-session contract or another owning core mechanic decides how many attacks occur and invokes this flow for each. A UI consumer must not own that rules decision. The remaining contract does not define the resolution-facing value of roll-under active Defense, does not define how a nonzero active-defense Base Roll Modifier affects success counts, and does not classify Outcome Bands as attack success/failure. Outcome charts own equality through their inclusive ranges.

The `gmrules-combat-poc` module is a useful one-round contract probe. It depends only on core, loads an exported `.gmrf` through `GameIO`, and enables one combat round for either the one-die direct-comparison path or any of the four one-pool reducers against final passive Defense. `SingleRoundCombatConsumer` is intentionally isolated: it obtains the core-generated Attack and Defense values, then passes both to `AttackResolution`. This makes intermediate presentation or reaction timing possible without moving formulas into the consumer. It does not generate two combat-ready characters, resolve damage, maintain combat state, request actions, or reach a defeat condition, so it must be reworked or replaced for the funding PoC. The generated `.gmrf` files are intentionally ignored and currently live in `games/combat-poc-examples`; rerun generation with `generate-combat-poc-rulesets.ps1` only into a new/empty destination. `target/gmrules-combat-poc.jar` is the packaged standalone artifact.

John chose to divide Attack Resolution into input-aware UI sections. The first focused section detects exactly one attack die rolled once against passive Defense. It shows an input summary, only `Roll over target value`/`Roll under target value`, a separate persisted `Attacker wins ties` checkbox, and a persisted `Target value is Defense value` checkbox. When the Defense target is unchecked, it hides equality and reveals an Add/Edit/Remove Attack Chart editor backed by the existing outcome bands. Checking the Defense target again restores the equality control without erasing either setting or any chart entries; the save payload always carries all retained data. New persisted fields record roll direction, target source, and equality. Deserialization infers equivalent defaults from older comparison/tie settings; legacy attacker maps true, while defender and the incomplete custom-outcome value map false. All other Attack/Defense combinations deliberately retain the existing full Resolution screen until their focused sections are designed, but their former three-way Tie Resolution selector is also replaced by the same independent equality checkbox.

Full `mvn test` passed 107 tests across the five-project reactor on 2026-09-02: 21 core local tests, 61 tracked Attack audit tests, eight combat PoC tests, and 17 builder local tests. The Attack audit remains valid foundation coverage, but its current matrix is not the final support matrix. Select the three end-to-end demonstration systems before expanding the combat contracts; use those systems to drive named outputs, active Defense, damage, mitigation, harm, decisions, and combat-session design rather than extending one-roll variants speculatively.

## Advantages And Flaws Rules Builder State

Skills now follows Effects, with Advantages and Flaws immediately afterward and before Spells. This keeps the referenced capability available before character options that may grant or limit it: Effects Continue opens Skills, Skills Continue opens Advantages, Advantage Continue opens Flaws, and Flaw Continue opens Spells. Equipment and Weapons remain at the end of the Rules Builder; Class Continue opens Equipment, Equipment Continue opens Weapons, and Weapon Done owns the existing ruleset-download prompt. The Advantage and Flaw screens use the established optional section name, Add/Edit/Remove collection, focused modal, tutorial, creator section-description, localization, and sidebar patterns.

The ordered `steps` registry in `app.js` is now the single source for each Rules Builder stage's id, renderer, sidebar position, tutorial metadata, and ordinary next-stage navigation. The old separately maintained `stepRoutes` table was removed; routes are derived and validated from the registry, and Continue handlers call the shared next-stage helper after their existing save/validation work. Attribute Generation retains registry-owned conditional resolvers that skip unused Standard Array, Dice Rolling, or Points Buy screens, while Weapons remains the intentional terminal download action. The only route outside the visible registry is the compatibility alias from retired `armor-class` history entries to Attack Method. Moving Skills ahead of Advantages/Flaws required moving one registry block and no route or Continue-handler edits, directly validating the refactor's maintenance benefit. The final registry check verified 28 ordered stages/routes and all 29 unchanged shared transition call sites; `mvn test` and `mvn package` pass all 29 local tests and rebuilt `target/gmrules-app.jar`.

The creator-facing item contract is intentionally limited to Name, Description, and Effects. The older `Advantage` fields (`typeKey`, `level`, `cost`, `systemType`, and `systemProperties`) and corresponding `Flaw` fields remain serialized for compatibility but are not exposed. Both core classes retain the legacy serialized `effectNames` array name while adding explicit `getEffectIds()`/`setEffectIds(...)` accessors, duplicate/blank normalization, and deserialization repair. The API validates requested stable Effect IDs against the current registry, and live Effect deletion clears Advantage/Flaw references.

Authenticated GET/POST/DELETE/update routes exist at `/api/drafts/{id}/advantages` and `/api/drafts/{id}/flaws`. The editors present existing Effects as a checkbox list; they do not create Effects inline because the Effects stage precedes them. English and French copy is present. The 2026-08-12 `mvn test` and `mvn package` runs passed all 29 local tests and rebuilt `target/gmrules-app.jar`; focused `AdvantageFlawEffectsLocalTest` covers effect normalization and complete `Game` serialization. Static checks verified the exact late-stage order and Continue/download wiring, route wiring, unique DOM ids, and unique localization keys. John launcher-smoked and accepted the Advantage/Flaw editors, final `Effects -> Skills -> Advantages -> Flaws -> Spells` sequence, and shared registry navigation on 2026-08-12.

Current completeness boundary: the Rules Builder is broad enough to author a complete descriptive proof-of-concept ruleset, and Backgrounds are wired through authoring and the current Character Generator. The data contract is not yet sufficient to generate combat-ready characters and complete combat without consumer calculations. Advantages and Flaws currently store only description and Effect IDs, so a rule that grants or limits one specific Skill is human-readable but not represented by a stable Skill relationship. Full Character Generation ownership, remaining Attack/Defense results, Damage Calculation, Damage Mitigation, Harm Resolution, combat decisions/state, and defeat remain unfinished.

## Existing Attribute Generation UI Context

John divided the substantial Character Generator Attribute work into workflow, UI design, and testing. Dice assignment, canonical Attribute order, Standard Array/Base Scores, Choose, and shared-budget hybrid Point Buy were implemented and launcher-smoked before the mechanic-owned execution refactor. Preserve useful UX evidence, but re-audit the current consumer before treating it as working or authoritative.

Standard Array has now been renamed Standard Array/Base Scores and restricted to the first recipe step. The old destructive second-step Replace mode is now Choose: both step results are retained and the Character Generator presents them side by side after generation so the player selects the final score set. The builder and Character Generator controls are launcher-smoked and accepted for the PoC.

Rules Builder Auto Assigned arrays now configure a whole array at once. Standard and Elite each persist an independent shared-score boolean and integer. When shared score is selected, the Character Generator API resolves that score across the current Attribute list, including Attributes added later; the previously stored explicit mapping remains available if normalization is turned off. When normalization is off, Set Scores opens a wide modal containing every Attribute and saves the exact complete mapping atomically. Player Assigned arrays retain the one-value collection workflow. These builder controls are launcher-smoked and accepted for the PoC.

John decided that `AttributeGenerationMethod.baseAttributeValue` is obsolete: do not add a Builder control for it. Its removal, valid edge-case method/application pairings, Spend renaming, and point-cost-table tooling remain follow-up items unless required by one of the selected three demonstration systems. Keep older serialized rulesets loadable when that work resumes. Hybrid Point Buy uses the completed first step as its baseline.

The original Character Generator shared-budget Point Buy calculation distinguished second-step modes correctly, and John launcher-smoked that workflow on 2026-08-05. The current `AttributeGenerationMethod` contract now owns Add, Spend, standalone, Choose, shared-budget, and category-budget pricing. Consumers must submit baseline/player choices and present the returned accounting; do not restore the former formulas to a screen. Progressive score-cost-table tooling, `baseAttributeValue` removal, and Spend wording remain separate follow-up work unless selected-system coverage requires them.

The assignment screen now resolves Standard Array before revealing later recipe actions. Auto Assigned arrays populate read-only Attribute fields. Player Assigned arrays use a one-to-one available pool plus per-Attribute dropdowns, with duplicate values tracked by array position; incomplete arrays cannot continue or expose Dice. Assignment-screen numeric fields are read-only, leaving direct score editing to Point Buy. Lightweight drafts persist `attributeArrayType` and `attributeArrayAssignment.<attribute-id>` entries. This sequencing is launcher-smoked and accepted for the PoC.

The Character Generator now always enters an Attribute Generation option/dice screen after the character name:

- Multiple player options show a selector; a single option is selected automatically and the selector is hidden.
- Dice controls remain hidden until the selected recipe contains Dice.
- Roll generates every allowed set in one action.
- Choose records one set as an ordered intermediate array for the assignment screen.
- Recipes without Dice still use this consistent option screen but show no Dice mechanics.
- The creator-authored `AttributeGenerationMethod` description appears in a drawer that is open by default and can be closed through either the normal drawer toggle or an explicit Close button.

Attribute assignment is now a separate screen. It temporarily retains the existing array selector and numeric Attribute inputs so behavior remains available while John settles its design. Point Buy remains a following screen. Do not treat this temporary assignment layout as visually accepted.

Dice-specific assignment behavior now follows `AttributeGenerationMethod.isAssignInOrder()`:

- In-order rolls bind roll position to Attribute position and render read-only. Their redundant top roll list is hidden because the assigned score and roll result already appear with each Attribute.
- Player-assigned rolls appear in an available pool above per-Attribute dropdowns.
- Roll positions, not numeric values, are the stable choices, so duplicates remain independently assignable.
- Assigning removes that roll from the pool and every other dropdown; Clear returns it.
- Continue remains unavailable until every Attribute has one unique roll.
- The creator description drawer is repeated on this screen but defaults closed and retains its internal Close button.

The Rules Builder Dice Rolling screen now presents Roll Assignment beside Number of Sets, with Player assigns rolls and Assign in Attribute order choices. It autosaves through `POST /api/drafts/{id}/dice-rolling/assignment`. `Game.isAssignAttributeRollsInOrder()` and `setAssignAttributeRollsInOrder(...)` delegate to the serialized `AttributeGenerationMethod.assignInOrder` field and update the Game modification timestamp.

When Assign in Attribute order is active, Set Attribute Order opens a dropdown popup defaulted to the current understood order. The creator may temporarily leave positions blank or reuse an Attribute while editing, but Save refuses the edit unless every Attribute is represented exactly once and shows a simple one-button warning. The API validates the same exact set, and `Game.setAttributeAssignmentOrder(...)` rejects partial, duplicate, or unknown-ID input without mutating the saved order. A valid Save posts stable Attribute IDs to `/api/drafts/{id}/dice-rolling/attribute-order` and persists them in the pre-existing `AttributeGenerationMethod.attributeOrder` array. The resolved order drives the web Attributes collection, Attribute association selectors, and Character Generator roll-to-Attribute mapping without changing stable IDs or breaking references. New Attributes append automatically; deleted/stale IDs are ignored. The ignored local serialization test confirms the assignment method and custom order survive a complete `Game` object round trip, rejects an invalid replacement, and verifies append/delete normalization.

Browser/server lightweight character drafts persist the chosen ordered roll set as `attributeGenerationValue.<index>=<value>` and player assignments as `attributeRollAssignment.<attribute-id>=<roll-index>`. Absence of those lines remains compatible with older drafts. The Character Generator attribute-generation API includes `AttributeGenerationMethod.getDescription()` as `description`.

Choose recipes additionally persist both completed score maps as `attributeStepResult.<step-index>.<attribute-id>=<score>` and the player's final selection as `attributeResultChoice=<step-index>`. The comparison screen copies only the chosen map into final `attributeScores`. `Game.AttributeGenerationOption` migrates a legacy later-step `set` to `choose`, removes Standard Array from later positions during legacy normalization, and the API rejects new invalid later-step Standard Array or set requests. The ignored migration test covers both rules.

The Character Generator Point Buy screen no longer throws a scope error. Its category setup values and assignment markup now come from the shared `buildCharGenCategoryPointContext(method)` helper, which only this screen uses. Remaining acceptance work is John's launcher smoke of shared, creator-fixed, and player-assigned modes, plus generation-option recipes, local/server autosave, Back behavior, Continue, and character-file round trips; this workspace verified syntax and helper behavior only.

Backgrounds are an independent one-time character-creation package, not an alias or replacement for Classes. Authenticated CRUD, Rules Builder authoring, Character Generator selection, draft persistence, and `.gmcf` snapshots are now implemented as described in the Background state below.

## Point Buy Core Contract Already Available

Source of truth: `gmrules-core/src/main/java/com/gamemaker/gmrules/GameMechanics/AttributeGenerationMethod.java`.

The model persists:

- `assignByCategory`: `false` uses the existing shared `basePoints` pool; `true` uses category pools.
- `categoryAssignmentMode`: normalized to `creator` or `player`.
- `CategoryPointRule`: creator-fixed pair of stable Attribute Category key and available points.
- `CategoryPointSlot`: stable slot id, creator-defined slot name, and available points. Slots remain unattached to categories until character generation.
- Player-mode configuration is complete only when slot count equals Attribute Category count.
- `areCategoryPointSlotAssignmentsComplete(...)` requires every configured slot and every Attribute Category exactly once.

`GET /api/drafts/{id}/chargen/attribute-generation` already returns:

- `assignByCategory`
- `categoryAssignmentMode`
- `categoryPointRules`
- `categoryPointSlots`
- `categoryPointConfigurationComplete`
- `attributes`, each with `attributeCategoryKey`
- existing global Point Buy values, point costs, score bounds, generation options, and application modes

Serialized entries use these shapes:

```text
categoryPointRules[]:
  attributeCategoryKey
  attributeCategoryName
  availablePoints

categoryPointSlots[]:
  id
  name
  availablePoints
```

The Rules Builder already prevents Continue when the active category configuration is incomplete. Character generation should still defend against incomplete or stale ruleset data and explain the problem rather than silently falling back to a shared pool.

## Character Point Buy Consumer Acceptance Criteria

Keep the existing shared-budget screen when `assignByCategory=false`.

When `assignByCategory=true` and mode is `creator`:

- Show each fixed category budget clearly.
- Group or label Attributes by `attributeCategoryKey`.
- Present the core result that charges each Attribute only against its category's budget.
- Show spent and remaining totals per category.
- Prevent Continue if any category overspends.

When mode is `player`:

- First let the player attach each named point slot to one Attribute Category.
- Enforce one-to-one assignment: every slot once and every category once.
- Then present core-owned spending of each slot's budget only on Attributes in its assigned category.
- Make the assignment readable during spending, not just during the initial choice.
- Preserve assignments when navigating away, resuming a server draft, importing/exporting `.gmcf`, or revisiting the screen.

The current global `minimumPointsToSpend` still exists; there is no per-category minimum in the backend. Preserve it as the total minimum-spend rule unless John chooses a different interpretation.

Do not break additive Point Buy recipes. The consumer submits the completed
first-step baseline and current player choices to `AttributeGenerationMethod`;
core applies Add/Spend pricing and returns the authoritative result. The screen
may preserve and display baseline state but must not calculate its cost.

## Character Assignment Persistence Already Available

The Java backend and object-backed character files already support the mapping:

```text
slot id -> Attribute Category key
```

Relevant implementation:

- `CharacterDraft.categoryPointSlotAssignments`
- `CharacterFile.categoryPointSlotAssignments`
- `CharacterFileBuilder` copies assignments into the final character file.
- `CharacterFileIO` reads/writes lightweight lines with prefix `pointBuyCategorySlot.`
- Example: `pointBuyCategorySlot.<slot-id>=physical`

Browser-side `app.js` now carries this mapping through initial/reset state, draft
payloads, text serialization/parsing, restored-state application, and Point Buy
requests. The current function-scope fault prevents complete UI acceptance, but
the persistence path exists and Point Buy now renders and wires the assignment
selects through the shared category helper. Keep old character drafts compatible:
absence of these lines means an empty assignment map.

## Background Creation-Package State

Core files:

- `gmrules-core/src/main/java/com/gamemaker/gmrules/CharacterElements/Background.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/GameMechanics/BackgroundSelection.java`

Current behavior:

- Extends `GameElement` and implements `Serializable`.
- Has standard `(String name)` and `(String name, String description)` constructors plus creation-time starting Skill points, starting money, stable Background Skill IDs, minimum Attribute requirements, and stable Race limits. Backgrounds deliberately have no primary Attribute.
- Uses generic array operations for `backgroundSkills` and `limitedToRaces`; an empty Race list permits every Race, and older files receive an empty list during deserialization.
- `ElementRegistryKey.BACKGROUNDS` uses stable key `backgrounds`.
- `Game` initializes a typed registry and legacy-compatible named array for Backgrounds.
- `usesBackgrounds` is independent of `usesClasses`.
- `Game.readObject` gives older `.gmrf` files an empty Background registry.
- Game summaries report Background counts.
- Classes and Backgrounds can coexist. Backgrounds have no hit die, level table, per-level Skill points, or other advancement mechanisms.
- Authenticated `/api/drafts/{id}/backgrounds` GET/POST/DELETE/update routes validate stable Attribute, Skill, and Race references. Live Attribute, Skill, or Race deletion and `.gmrf` load cleanup remove stale references.
- The Rules Builder registry places Backgrounds immediately after Races and before Classes. The shared creation-package modal switches labels and hides primary Attribute, hit-die, and per-level controls in Background mode, preserving the legacy Class serialization contract.
- The Character Generator follows Race -> Background -> Class. Its Background screen requests legal options from `/chargen/background-selection`, submits the chosen stable ID for revalidation, and stores the returned Skill package without evaluating Race or Attribute rules. Background Skills receive distinct badges; Background starting Skill points appear in the Skill summary; and Background starting money adds to the base/Class starting amount.
- Lightweight `.gmcf` drafts persist `backgroundId` and `backgroundSkill.*` ranks. Object-backed character files snapshot both the selected `Background` and resolved Background Skill objects.
- `spreadsheet-schema/Background.csv` reflects the complete stored field contract, including `limitedToRaces`.

## Accepted Work in the Prior Feature Batch

- Rules Builder collection rows now use shared content/action helpers and consistent Edit-then-Remove controls. All audited editable collections, including nested editor collections, expose both actions. Custom Dice Ranges, Player Options, Player Assigned Standard/Elite values, Dice Terms, Currencies, and Denominations reuse their Add modals for Edit and persist through focused update routes. John launcher-smoked and accepted this pass on 2026-08-07.
- Urban Fantasy / Fantastique urbain was added to the English and French game-type resources.
- All 14 Rules Builder screens with Alternate Name fields now retain change autosave and also show a functional Rename button plus a separator before collection/settings controls.
- Point Buy backend supports shared, creator-fixed category, and player-assigned category-slot budgets.
- Rules Builder Point Buy uses hide/show for those modes, provides Add/Edit/Remove collection modals, progress feedback, and incomplete-configuration blocking.
- Attribute Score Bonuses now select stable Effect IDs rather than accepting free text. The Attribute editor can create an Effect inline using the existing shared Effect editor; it snapshots and restores the unfinished Attribute, automatically adds the saved Effect at the pending threshold, and leaves the Effect in the main collection even if the Attribute is later canceled. Existing name-based bonus values are accepted and normalized when encountered, while Effect deletion clears matching Attribute Bonus references.
- Inline creation in nested selectors now uses a New <element> option above existing entries instead of separate Create buttons. This covers Effects from Attributes, Weapons, Skills, and Spells; Skills from Classes and Races; Categories from Skills; and Affected Systems from Effects and Statuses. The existing return-and-auto-attach behavior is preserved, including nested Effect-to-Affected-System creation. John launcher-smoked and accepted the dropdown behavior on 2026-08-06: the new Effect entered the correct collection and was available in subsequent lists and editors.
- Full element descriptions have been removed from Rules Builder management lists and Character Generator multi-choice lists. Rows retain names plus concise metadata where available: Affected Systems, Skill Categories, Spell level/school, Damage Types, damage rolls, weights, and armor values. Descriptions remain stored and editable. John launcher-smoked and accepted this compact-list pass on 2026-08-07.
- Hit Points now begins with an Independent Hit Points or Attribute Derived choice. Independent mode visually separates Starting Hit Points from Hit Point Gain, retains No Hit Point Gain, and offers only Rolled or Fixed advancement. Fixed gain can use one shared value or defer different values to the appropriate character-option sections, matching the shared-versus-variable Rolled dice flow. Average is retired as an active gain method; older serialized Average selections migrate to the equivalent fixed value from the stored shared dice expression and rounding rule.
- Attribute Derived replaces both starting HP and per-level gain. Its mutually exclusive Direct Attribute, Single-Attribute Formula, and Multi-Attribute Formula modes use stable Attribute IDs. Structured formulas persist a base value, one or more Attribute/multiplier terms, an optional divisor, and rounding; `HPMethod.calculateAttributeDerivedHP(...)` provides the descendant calculation contract. Direct Attribute returns one complete Attribute score. The direct Attribute Modifier bonus controls remain retired. Legacy HP Attribute Modifier values remain in editable drafts but are cleared only from a deep-copied downloaded `.gmrf`, leaving the server draft unchanged.
- Rolled gain retains the All characters use the same Hit Point dice choice and shared Die, Rolls, and one flat Modifier expression such as `3d4+3`. Variable dice remain open to future Background, Race, Class, or other character-option assignment rather than assuming Classes. John launcher-smoked and accepted the complete revised HP layout on 2026-08-07.
- Backgrounds were added to the core as described above.

John has visually accepted all implemented refactors and UI adjustments preceding the combat-system consideration track, including Rename controls, Point Buy modes, Attribute Score Bonuses, Affected Systems, compact and standardized collection rows, complete-array editing, and the separated Independent/Attribute Derived Hit Points layouts. The final launcher smoke passed on 2026-08-07; do not reopen these accepted layouts without new evidence.

## Verification State

Latest verification on 2026-09-02:

- Full `mvn test` after the generic roll-adjustment contract passed 115 tests:
  28 core local, 61 tracked Attack audit, eight combat PoC, and 18 builder local
  tests. Focused ignored local coverage verifies fixed replacement,
  raise-highest, roll transfer, resource spending, core-described legal choices,
  invalid-operation rejection, legacy substitution migration, and both character
  persistence forms. Static duplicate-ID/localization/reference checks and
  `git diff --check` passed. Full `mvn package` passed and rebuilt the deployable
  jars. Direct JavaScript syntax verification remains unavailable because
  Node/Deno/Bun are absent. John's launcher smoke remains outstanding.
- Full `mvn test` after the Background selection gate passed 111 tests: 25 core
  local, 61 tracked Attack audit, eight combat PoC, and 17 builder local tests.
  Focused ignored local Background coverage verifies optional Race filtering,
  Attribute minimums, missing IDs, returned package data, and serialization.
  Static duplicate-ID/localization checks and `git diff --check` passed.
  Full `mvn package` passed and rebuilt the deployable jars.
  JavaScript syntax verification remains unavailable because Node/Deno/Bun are
  absent. John's launcher smoke of the new Background Race-limit authoring field
  and filtered Character Generator list remains outstanding.

- Full `mvn test` passed 107 tests across the five-module reactor: 21 core local,
  61 tracked Attack audit, eight combat PoC, and 17 builder local tests. Static
  review found the web Point Buy category values declared in the wrong function
  scope; no visual/browser verification was performed.

- Background `mvn test` and `mvn package`: passed all 30 ignored local tests across the reactor and rebuilt `target/gmrules-app.jar`. `BackgroundRegistryLocalTest` now covers the complete one-time package through `Game` serialization and the selected Background/Skill-rank character snapshot.
- Static Background checks verified the exact late Builder order `... Races -> Backgrounds -> Classes -> Equipment -> Weapons`, all four authenticated routes, no duplicate JavaScript function declarations, no duplicate static DOM ids, and no duplicate English/French localization keys. `git diff --check` passed with only Windows line-ending warnings; port 8080 was free. Direct JavaScript syntax checking remains unavailable because `node` is not on the sandbox command path.
- John launcher-smoked and accepted the Background Rules Builder editor and Character Generator sequence on 2026-08-12, then explicitly removed Primary Attribute from the Background contract.

- AttackMethod `mvn test` on 2026-08-09: passed all 22 local tests across the reactor while recompiling 63 core Java sources and all 21 builder Java sources. The focused test covers eager `Game` initialization, null setter normalization, and complete `Game` serialization of all five AttackMethod values.
- Collection-action `mvn test` and `mvn package`: passed 20 local tests across the reactor while recompiling all 21 builder Java sources and the new focused update routes; the shaded `target/gmrules-app.jar` was rebuilt.
- Manual launcher acceptance on 2026-08-07 covered all implemented pre-combat-design refactors and UI adjustments. An older ruleset file also opened and migrated successfully; this is positive compatibility evidence, not completion of the broader ruleset/character migration matrix.
- Static collection assertions found matched shared Edit/Remove action usage, no remaining one-off `data-remove-*` markup, all four focused update routes, matching action names, and no duplicate localization keys.

- Post-Swing-removal `mvn test`: passed 20 local tests across the reactor while compiling the web-only builder's 21 Java sources, including stable Attribute Bonus Effect references, shared-versus-variable Fixed gain persistence, Attribute-derived HP calculation/serialization, legacy Average migration, independent Standard/Elite shared-score serialization, Attribute Generation migration, Point Buy category rules, and HP dice/export compatibility.
- Post-Swing-removal `mvn package`: passed after the compact collection-list pass and produced `target/gmrules-app.jar`.
- Static assertions confirmed that all eight separate nested Create controls are absent, all four New-option labels are wired, `index.html` has no duplicate IDs, and no collection row conditionally renders an element description.
- `git diff --check`: passed; only Windows line-ending warnings were reported.
- Port 8080 was free after verification.
- Node is unavailable on the sandbox command path, so the recent JavaScript changes did not receive a direct `node --check` run.

Ignored local verification tests currently compiled by Maven:

- `AdvantageFlawEffectsLocalTest`
- `AttackMethodGameLocalTest`
- `AttributeGenerationMethodMigrationLocalTest`
- `PointBuyCategoryRulesLocalTest`
- `CharacterCategoryPointAssignmentsLocalTest`
- `BackgroundRegistryLocalTest`
- `HitPointDiceExportLocalTest`
- `HitPointAttributeDerivedLocalTest`
- `AttributeEffectBonusLocalTest`

## Working Tree and Safety

John confirmed that the prior feature batch was committed and pushed through
IDEA after the previous session. `git status --short` was clean on 2026-09-06
before the architecture/handoff documentation edits. Earlier warnings that the
batch and required core classes were uncommitted/untracked are superseded.
Inspect the current worktree at each session rather than assuming this snapshot
still describes it. No code changes or new build verification accompanied this
documentation update; the verification results above remain dated evidence.

Do not commit, push, reset, revert, or discard changes unless John explicitly asks. Preserve unrelated user/runtime data in `server-data/`, `drafts/`, `.env`, and `.gmrf` files.

For UI verification, do not use the in-app browser in this repository. Run code/build/nonvisual checks, stop any verification server and launcher process, confirm port 8080 is free, then hand visual acceptance to John through the local launcher.

## Architecture Pointers

Core ruleset and persistence:

- `gmrules-core/src/main/java/com/gamemaker/gmrules/Game.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/GameIO.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/ElementRegistryKey.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/GameMechanics/AttributeGenerationMethod.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/GameMechanics/RollAdjustmentMethod.java`
- `gmrules-core/src/main/java/com/gamemaker/gmrules/GameMechanics/AttackMethod.java`

Character persistence:

- `gmrules-builder/src/main/java/com/gamemaker/gmrules/character/CharacterDraft.java`
- `gmrules-builder/src/main/java/com/gamemaker/gmrules/character/CharacterFile.java`
- `gmrules-builder/src/main/java/com/gamemaker/gmrules/character/CharacterFileBuilder.java`
- `gmrules-builder/src/main/java/com/gamemaker/gmrules/character/CharacterFileIO.java`

Web implementation:

- `gmrules-builder/src/main/java/com/gamemaker/gmrules/web/ApiRoutes.java`
- `gmrules-builder/src/main/resources/web/app.js`
- `gmrules-builder/src/main/resources/web/index.html`
- `gmrules-builder/src/main/resources/web/styles.css`
- `gmrules-builder/src/main/resources/i18n/strings.properties`
- `gmrules-builder/src/main/resources/i18n/strings_fr.properties`

The richer external `gmrules-character` project remains reference-only unless John explicitly requests integration:

- `C:\Users\John\IdeaProjects\untitled\gmrules-character`

## Backlog And Precedence

Order lives in `TODO.md` (P0 to P7 for the milestone, then the W, B, UI, Q, and L
groups). This handoff holds state, decisions, and blockers, not a list of its own.
If this file and `TODO.md` disagree about what comes next, `TODO.md` wins.

The remaining unsettled options in `OpenQuestions.md` stay nonbinding.
`CharGenPlan.md` and `CoreSystemCoveragePlan.md` supply detail for the matching
`TODO.md` items.

Build from the repo root:

```powershell
mvn test
mvn package
```

Always update this handoff again when the Character Generation, Attack, Damage,
combat-session, demonstration-system, blocker, or recommended resume state
changes.
