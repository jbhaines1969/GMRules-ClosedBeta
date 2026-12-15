# GMRules Closed Beta Deploy Structure

Updated: 2026-12-14

This file is the deploy-release filesystem map for `GMRules-ClosedBeta`.
Update it whenever tracked files or deploy-relevant directories are added, removed, or moved. Its purpose is to let agents find known paths from this document before falling back to repository searches.

Runtime/build directories intentionally excluded from this map:

- `.git/`
- `.idea/`
- `target/`
- `drafts/`
- `server-data/`
- `*.gmrf`
- `*.jar`
- `.env`
- `.local-dev/`

## Root

```text
GMRules-ClosedBeta/
|-- .env.example
|-- .gitignore
|-- AGENTS.md
|-- AGENT_HANDOFF.md
|-- CharGenAudit.md
|-- CharGenPlan.md
|-- CoreSystemCoveragePlan.md
|-- OrcSourceFolderPlan.md
|-- JSON_to_gmrf_OpenQuestions.md
|-- NOTICE
|-- OpenQuestions.md
|-- OrcCharGenMapping.md
|-- PROJECT_NOTES.md
|-- PRODUCT_DESIGN_CONTEXT.md
|-- PROJECT_STRUCTURE.md
|-- TODO.md
|-- deploy.sh
|-- docs/
|-- games/
|-- generate-combat-poc-rulesets.ps1
|-- spreadsheet-schema/
|-- tools/
|-- makebackup.sh
|-- pom.xml
|-- restore.sh
|-- run-combat-poc.ps1
|-- gmrules-core/
|-- gmrules-json-converter/
|-- gmrules-attack-resolution-audit/
|-- gmrules-combat-poc/
`-- gmrules-builder/
```

## Imported Ruleset References

The entire `games/` tree is local conversion/reference input and is ignored by Git.
It appears here only so future agents can identify the expected local sources.

```text
games/
|-- orc-json/        # Standalone ORC JSON set supplied for conversion analysis.
|-- orc-json-alt/
|   `-- pf2ools-data-master/ # Complete PF2ools data checkout; incomplete catalogs plus indexes, bundles, scripts, and license files.
`-- reference-repo-0.1.0/ # Earlier importer reference repository, including a generic cruncher and ORC and second-system packs.
```

The standalone ORC JSON files are byte-for-byte identical to the earlier importer's
`systems/<system>/src/cruncher/data/` content. The importer is conversion evidence,
not a runtime dependency or an architecture to copy. Its root/Cruncher software
is Apache-2.0, its ORC pack carries separate ORC notices, and its second-system pack
carries separate OGL 1.0a terms. The PF2ools checkout is a separate, incomplete
data source: its current index has backgrounds and support records but no classes,
ancestries, heritages, feats, spells, or equipment; preserve its per-source
license metadata if any records are later selected.

## Maven Modules

```text
pom.xml
|-- module: gmrules-core
|-- module: gmrules-json-converter
|-- module: gmrules-attack-resolution-audit
|-- module: gmrules-combat-poc
`-- module: gmrules-builder
```

- Java version: 17
- Parent artifact: `com.gamemaker.gmrules:gmrules:1.0-SNAPSHOT`
- Builder package target: `target/gmrules-app.jar` after `mvn package`
- Web main class: `com.gamemaker.gmrules.web.WebMain`
- Combat PoC package target: `target/gmrules-combat-poc.jar` after `mvn package`

### JSON Converter

```text
gmrules-json-converter/
|-- pom.xml
`-- src/main/java/com/gamemaker/gmrules/converter/
    |-- OrcConversionMain.java
    |-- ConversionReport.java
    `-- OrcLevelOneConverter.java
```

This permanent offline module converts the ignored local ORC source into
an explicitly provisional level-one ORC-only `.gmrf` catalog under
`target/generated-games/`. It fails closed on license metadata and records
unsupported source rule-element types as diagnostics rather than exposing a rules
DSL to consumers.

### Attack Resolution Consumer Audit

```text
gmrules-attack-resolution-audit/
|-- pom.xml
|-- README.md
`-- src/
    |-- main/java/com/gamemaker/gmrules/audit/
    |   `-- AttackSequenceConsumer.java
    `-- test/java/com/gamemaker/gmrules/audit/
        `-- AttackSequenceConsumerTest.java
```

This module depends only on `gmrules-core` and behaves like an independent
downstream application. Its tracked tests cover every current Attack Resolution
mode, comparison, tie policy, outcome metric, and source kind, plus success-count,
highest-die, lowest-die, and summed attack-pool paths in both directions against passive Defense. Indeterminate
results remain intentional audit findings when the stored configuration cannot
select a unique attack value, defense value, or success result. Resolution
calculations delegate to the core-owned `AttackResolution` runtime contract; the
audit consumer does not maintain a separate rules implementation.

### Combat Automator Proof of Concept

```text
gmrules-combat-poc/
|-- pom.xml
|-- README.md
`-- src/
    |-- main/java/com/gamemaker/gmrules/combatpoc/
    |   |-- CombatAutomatorFrame.java
    |   |-- CombatAutomatorMain.java
    |   |-- CombatPocRulesetGenerator.java
    |   |-- CombatRulesSupport.java
    |   `-- SingleRoundCombatConsumer.java
    `-- test/java/com/gamemaker/gmrules/combatpoc/
        |-- CombatPocRulesetGeneratorTest.java
        `-- SingleRoundCombatConsumerTest.java
```

This intentionally small standalone Swing application depends only on
`gmrules-core`. It loads an exported `.gmrf`, shows the three relevant mechanics,
and runs the currently supported one-roll/passive-defense combat path. The
mechanics-facing `SingleRoundCombatConsumer` obtains complete values from the core
Attack and Defense generators, then passes them to `AttackResolution`. This keeps
intermediate values available for presentation or reactions without moving any
generation or comparison formulas into the consumer.

## Root Deploy Files

```text
.env.example        # Hosted service env example, including storage, local-mode safety, Resend, NDA audit, and Discord webhook variables.
.gitignore          # Excludes build/runtime/secrets/data files and local-only USER.md.
deploy.sh           # Pull, clean-compile the Maven exec:java service classes, verify character routes, restart gmrules service, show status/logs.
generate-combat-poc-rulesets.ps1 # Package and generate the non-overwriting current combat PoC .gmrf matrix.
makebackup.sh       # Create encrypted droplet backup and remove unencrypted archive.
restore.sh          # Restore runtime data from encrypted backup after confirmation.
run-combat-poc.ps1  # Build and launch the standalone one-round combat automator, optionally opening a supplied .gmrf.
PROJECT_NOTES.md    # Current project status, risks, and launch path.
PRODUCT_DESIGN_CONTEXT.md # Concise product vision, journeys, terminology, UX invariants, concerns, and design-review resume point.
TODO.md             # Launch-ordered beta checklist.
AGENTS.md           # Operating instructions for future agents.
AGENT_HANDOFF.md    # Current handoff snapshot for recovery/continuation.
CharGenAudit.md     # Durable Phase A inventory and audit evidence for the core-owned Character Generation migration.
CharGenPlan.md      # Prompt-sized core-first plan for a fully contract-driven Character Generation boundary.
OrcCharGenMapping.md # Incremental ORC source-field-to-core-member Character Generation crosswalk.
JSON_to_gmrf_OpenQuestions.md # Questions to resolve before planning core refactors and JSON-to-.gmrf translation rules.
OpenQuestions.md    # Nonbinding design questions and unsettled options under active consideration.
PROJECT_STRUCTURE.md
docs/                  # Operational runbooks for deploy and server-side configuration.
spreadsheet-schema/    # One header-only CSV per spreadsheet-relevant GameElement object for automation sheet scaffolding.
```

## Web JavaScript Scope Check

```text
tools/
|-- web-js-scope-check/
|   `-- check-web-scope.js
`-- web-js-render-smoke/
    `-- render-smoke.js
```

Tracked Node script that parses each web `.js` file with Acorn and reports names
that are read but declared in no enclosing scope. This is the check for the fault
class that broke the Character Generator Point Buy screen: a value declared in one
screen function and read from another throws only at run time. Run it from the repo
root:

```shell
node tools/web-js-scope-check/check-web-scope.js
```

With no arguments it checks every `.js` and `.html` file under
`gmrules-builder/src/main/resources/web/`. Inline `<script>` blocks in HTML are
parsed with their line numbers mapped back to the HTML file; external
`<script src=...>` tags and non-JavaScript blocks such as `application/json`
templates are skipped. A path argument checks one file. Acorn installs into
ignored `target/js-scope-tools/` on first use, so no `node_modules` is tracked.
Exit code 1 means findings, 0 means clean, and 2 means the checker could not run.
It does not catch use before a `let`/`const` line or typos that match a real
browser global.

## Web JavaScript Render Smoke Test

```text
tools/web-js-render-smoke/
`-- render-smoke.js
```

Tracked Node script with no npm dependency. It loads `app.js` in a stubbed DOM,
replaces the trailing `boot()` call, stubs API responses per endpoint, and calls
each Character Generator screen. A screen fails the run when it throws, reports
through `renderCharGenLoadError`, renders no markup, or stays on its loading line
without handing off to another step.

```shell
node tools/web-js-render-smoke/render-smoke.js
node tools/web-js-render-smoke/render-smoke.js --app path/to/app.js
```

Exit code 1 means at least one screen failed. The `--app` flag exists to prove the
check catches a known fault: run it against an older `app.js` and the broken screen
fails. Add every new Character Generator screen to the `screens` list. It does not
check layout, copy, or event behavior.

## Spreadsheet Schema

```text
spreadsheet-schema/
|-- Ability.csv
|-- Advantage.csv
|-- AdvantageType.csv
|-- Armor.csv
|-- Attribute.csv
|-- AttributeType.csv
|-- Background.csv
|-- CharacterClass.csv
|-- Creature.csv
|-- Currency.csv
|-- DamageType.csv
|-- Deity.csv
|-- Effect.csv
|-- EffectType.csv
|-- Equipment.csv
|-- EquipmentType.csv
|-- Flaw.csv
|-- FlawType.csv
|-- Game.csv
|-- Material.csv
|-- MovementType.csv
|-- NaturalWeapon.csv
|-- Pantheon.csv
|-- Race.csv
|-- SkillCategory.csv
|-- Skill.csv
|-- SoftwareType.csv
|-- Software.csv
|-- Spell.csv
|-- SpellComponents.csv
|-- SpellSchool.csv
|-- Status.csv
`-- Weapon.csv
```

The completed package contains 33 CSVs. Each CSV is self-contained and uses canonical model field names as its single header row. Collection-valued model fields remain columns in the owning object CSV; separate relationship CSVs are not used. All stored fields on included objects remain represented, including data consumed by mechanics and persisted state-like fields. Abstract bases, internal registries/helpers, external builder workflow bookkeeping, and resolution-mechanic objects are excluded.

`Game.csv` also names logical stored collections exposed through the root object's array handler, such as `diceUsed` and the weight-unit lists; it does not expose the internal registry/handler fields that implement those collections.

Final static review verified all 33 filenames, unique single-row headers, 999 represented columns, model-field coverage for the 32 non-Game objects, and the documented selected-field coverage for `Game.csv`.

## Docs

```text
docs/
`-- REVERSE_PROXY_SECURITY.md
```

## gmrules-core

```text
gmrules-core/
|-- pom.xml
`-- src/main/java/com/gamemaker/gmrules/
    |-- ApplicationNotes.java
    |-- ArrayHandler.java
    |-- CatalogMetadata.java
    |-- CleanupReport.java
    |-- DiceSpec.java
    |-- ElementRegistry.java
    |-- ElementRegistryKey.java
    |-- Game.java
    |-- GameDiagnostic.java
    |-- GameElement.java
    |-- GameIO.java
    |-- GameLicenseNotice.java
    |-- GameSaveIO.java
    |-- GMRCharacter.java
    |-- AtomicElements/
    |-- CharacterElements/
    |-- GameElements/
    |-- GameMechanics/
    |-- SupportElements/
    |-- contract/
    `-- session/
```

### Core Top Level

```text
ApplicationNotes.java
ArrayHandler.java
CatalogMetadata.java
CleanupReport.java
DiceSpec.java
ElementRegistry.java
ElementRegistryKey.java
Game.java
GameDiagnostic.java
GameElement.java
GameIO.java
GameLicenseNotice.java
GameSaveIO.java
GMRCharacter.java
```

`Game.java` is the program a consumer loads. Every consumer requires a loaded
Game object and relies on it. Character Creation calls live on it:
`createCharacter`, `setSkills`, `setCharacterClass`, `skillPointBudget`,
`spendSkillPoint`, and `validateSkillPoints`. Element classes hold data and
package-private writers that only the Game calls.

`CharacterFile` in the builder wraps one `GMRCharacter` and holds no other state.
Contract 1.28 removed the remaining legacy fields and `readObject` methods in
`HPMethod` and `AttributeGenerationMethod`, the synthetic `legacy-dice-substitution`
roll adjustment, and the legacy `setDamageRoll(String)` setter and raw `damageRoll`
field in `Weapon` and `NaturalWeapon`. Weapon damage is only its dice fields.
`GMRCharacter.java` is the core-owned authoritative character model. Its setters are
package-private, so `Game` is the only way to change character state; consumers read
through public getters. It stores
stable character/source identity and character-owned snapshots of the currently
supported character elements and provisional values. Its construction boundary
resolves stable definition IDs against a supplied `Game` and returns explicit
diagnostics. One Skill map, `skills`, holds the rank of every Skill the character
has, with a `skillSources` text label per Skill (racial, background, class,
selected). Rank 0 means the character does not have the Skill and is never
stored. Race and Class grants start at rank 1, and `paidSkillRanks()` holds only
the ranks bought with points. `Game.setSkills(character, source, ranks)` is the one
call that gives Skills, and `spendSkillPoint` is the one call that spends points; the four
Skill getters are read-only views by label. `Game.setSkills` refuses a lower rank
or a rank above the cap, and `GMRCharacter.writeSkills` is the package-private
writer that only the Game calls. The session spends a whole answer on a copy and puts the copy
back if any spend is refused, so a refused answer changes nothing.

### AtomicElements

```text
AtomicElements/
|-- AdvantageType.java
|-- AdvantageTypes.java
|-- AtomicRegistry.java
|-- Attribute.java
|-- AttributeType.java
|-- AttributeTypes.java
|-- EffectType.java
|-- EffectTypes.java
|-- EquipmentType.java
|-- EquipmentTypes.java
|-- FlawType.java
|-- FlawTypes.java
|-- MovementType.java
|-- MovementTypes.java
|-- RegistryKey.java
|-- SkillCategories.java
|-- SkillCategory.java
|-- SoftwareType.java
|-- SoftwareTypes.java
|-- SpellComponents.java
|-- SpellSchool.java
`-- SpellSchools.java
```

### CharacterElements

```text
CharacterElements/
|-- Advantage.java
|-- Background.java
|-- CharacterClass.java
|-- Flaw.java
|-- Heritage.java
|-- Race.java
`-- Skill.java
```

### GameElements

```text
GameElements/
|-- Action.java
|-- Armor.java
|-- Creature.java
|-- Currency.java
|-- DamageType.java
|-- Deity.java
|-- Equipment.java
|-- Material.java
|-- NaturalWeapon.java
|-- Pantheon.java
|-- Software.java
|-- Species.java
|-- Spell.java
`-- Weapon.java
```

### GameMechanics

```text
GameMechanics/
|-- AttackMethod.java
|-- AttackResolution.java
|-- ArmorClassMethod.java
|-- AttributeGenerationMethod.java
|-- AttributeGenerationResolver.java
|-- BackgroundSelection.java
|-- ClassGrants.java
|-- ClassSelection.java
|-- CombatMethod.java
|-- DefenseMethod.java
|-- DiceRoller.java
|-- DifficultySystem.java
|-- GeneratedValue.java
|-- HPMethod.java
|-- LevelingMethod.java
|-- RaceSelection.java
|-- RollAdjustmentMethod.java
|-- SaveMethod.java
`-- SkillPointBudget.java

CharacterCreationSession.java (in session/) asks the Class decision and one
Skill-rank decision per batch of up to 20 Skills. Each accepted answer records a
Contribution and
raises the revision. A finalised session issues a CreationReceipt.
```

`ClassSelection`, `RaceSelection`, and `BackgroundSelection` are core-owned
eligibility gates. Each returns every option with an eligible flag and a typed
reason: an unknown id, a playable-flag refusal, a race restriction, or a missing
Attribute minimum. A consumer chooses among the eligible options and never
decides legality. `GMRCharacter.construct` runs the same Class gate, so a
character cannot enter with a Class whose Attribute requirement it fails.

`ClassGrants.of(characterClass, level)` reads what a Class gives: Class Skills,
automatic Skills, weapon, armor, tool, and saving-throw proficiencies, and the
resource amount for the level. `ClassGrants` applies them through the
package-private `applyClassGrants` without lowering a draft rank, and sets the
proficiencies and resources. `Game.setCharacterClass(character, classId)` is the
one call that gives a Class, for creation or a change. It checks the Class through
`ClassSelection`, clears the old Class Skills and every Skill that points bought,
clears the old proficiencies and resources, and applies the new grants, so a Class
change starts the Skill plan fresh and leaves no stale grant or old point. It keeps
Race and Background grants. Construction calls the same method for a supplied
Class id, and no other public method sets a Class.

`SkillPointBudget.of(game, character)` reads the allowance from the Game: the
Class starting points and per-level points for `byClass`, or the LevelingMethod
table for other progressions, plus the Background starting points. It reports the
spent and remaining points, the Class and automatic Skill ids, and the Class and
other Skill rank caps from the declared formulas. `Game.spendSkillPoint` checks the
Skill, the cap, and the remaining points before it changes one rank; a refusal
changes nothing. `Game.validateSkillPoints` checks a whole plan. A Class change
starts the Skill plan fresh and is not refused for the size of the old plan. When the Game gives Skills no
ranks, the cap is 1 and the Skill costs one point, so the allowance caps the number
of known Skills; the session offers "Not known" and "Known", and a Class grant sets
rank 1. A declared `maxRanks` caps a Skill either way. `Game.usesSkillRanks()` is the only rank
switch, over the stored `usesSkillRanks` system flag; false makes every Skill known
or not known, and a one-rank Skill states that with `Skill.maxRanks`. `SkillPointBudget` builds one cap per
Skill when it is created, and both the spend check and `validate` read it, so a
consumer never gets two answers.

### Session

```text
session/
`-- AttributeGenerationSession.java
```

`AttributeGenerationSession.start(game, tape)` executes the generation type the
Game declares. For `dice` it rolls the declared number of score sets from the
supplied `RollTape`, asks a set-choice decision when there is more than one, then
asks one placement decision per Attribute. For `point-buy` it asks one value per
Attribute, prices each option from the Game's cost table, refuses an unaffordable
value, and blocks finalisation below the minimum spend. Both modes validate and
record each answer as a `Contribution`. Any other type is refused with an
explicit reason.

`GameIO` only serializes and loads a Game object: `writeGame`, `writeGameSilent`,
`readGame`, and `loadGame`. It does no orphan cleanup, no migration, no session
load, and no compatibility check. Contract 1.27 removed `characterRefusalReason`,
`sessionRefusalReason`, `readSession`, `renameGame`, the orphan-cleanup helpers,
and `RulesRevisionLoadTest`, and removed the character import check in `ApiRoutes`.
Migration is a separate runtime step, not part of `GameIO`.

`session.document()` saves an open session as a versioned text document, and
`AttributeGenerationSession.resume(game, tape, document)` rebuilds it, including
the ledger, the event log, the revision, and the pending decision. Resume refuses
a document from another Game version, a newer contract version, or a different
generation type.

### Contract

```text
contract/
|-- CapabilityIds.java
|-- Contribution.java
|-- ContributionCalculator.java
|-- ContributionChange.java
|-- ContributionFault.java
|-- ContributionKind.java
|-- ContributionLedger.java
|-- ContractCapability.java
|-- ContractCompatibility.java
|-- ContractEvent.java
|-- ContractEventLog.java
|-- ContractVersion.java
|-- DecisionAnswer.java
|-- DecisionOption.java
|-- DecisionOutcome.java
|-- DecisionRejection.java
|-- DecisionRequest.java
|-- FinalisationReport.java
|-- GameContract.java
|-- GenerationReceipt.java
|-- LifecycleState.java
|-- RollTape.java
|-- RulesRevision.java
|-- CreationReceipt.java
`-- SessionDocument.java
```

`Game.contract()` publishes what core can execute for the loaded Game. A
consumer reads the capability list, then asks core for results. Data-only
elements are reported unsupported with a reason, so no consumer reads their
flags to choose a mechanic.

A decision request owns the legal options, the selection count, and the
revision. `DecisionAnswer.validateAgainst(...)` returns a typed rejection for a
stale revision, an unknown or unavailable option, a duplicate selection, or a
wrong count. `DecisionOutcome` reports the new revision and the decisions that
remain open. `ContractEventLog` records typed events in order.
`FinalisationReport` answers a finalise request; only core decides that a result
is complete and legal. `GenerationReceipt` is core-issued evidence of one
finalised Attribute generation: the Game revision, the generation type, the
rolled sets, the kept set, the final values, the point counters, the revision,
and the ledger. It writes as text and reads back, so the evidence survives
without the session.

`ContributionLedger` keeps values with provenance, a monotonic revision, and
retraction that removes dependents in one step. A repeated identical write is a
no-op, so a retried answer is safe. A `ContributionCalculator` rebuilds a
calculated value from the dependencies that remain, so retracting one input
changes the derived value instead of deleting it, and re-adding the input
restores it. `RulesRevision` binds a character or session
to one Game and Game version. `RollTape` records every die result or replays a
recorded run exactly, and refuses a missing or mismatched roll.

### SupportElements

```text
SupportElements/
|-- Ability.java
|-- AttributeModifiers.java
|-- Effect.java
`-- Status.java
```

## gmrules-builder

```text
gmrules-builder/
|-- pom.xml
`-- src/
    `-- main/
        |-- java/com/gamemaker/gmrules/
        `-- resources/
```

### Builder Java Packages

```text
src/main/java/com/gamemaker/gmrules/
|-- character/
`-- web/
```

### Character File Package

```text
character/
|-- CharacterDraft.java
|-- CharacterFile.java
|-- CharacterFileBuilder.java
`-- CharacterFileIO.java
```

`CharacterFile` is a serialization compatibility/persistence wrapper around core
`GMRCharacter`; its old serialized fields remain only to migrate v1 object files.
`CharacterDraft` remains the lightweight web workflow DTO, and
`CharacterFileBuilder` only maps it into the core construction input.

### Web Backend Package

```text
web/
|-- AccountStore.java
|-- BlockedAccessStore.java
|-- ApiRoutes.java
|-- CharacterDraftStore.java
|-- DiscordWebhookService.java
|-- DraftStore.java
|-- EmailService.java
|-- FeedbackStore.java
|-- NdaAuditStore.java
|-- RequestLogStore.java
|-- RequestContext.java
|-- Router.java
|-- SessionStore.java
|-- StaticFileHandler.java
|-- WebConfig.java
|-- WebMain.java
`-- WebServer.java
```

### Builder Resources

```text
src/main/resources/
|-- i18n/
|   |-- strings.properties
|   `-- strings_fr.properties
|-- legal/
|   `-- nda/
|       `-- nda-v1-en.txt
`-- web/
    |-- app.js
    |-- index.html
    |-- reference/
    |   `-- cities-without-number/
    |       `-- Cities_Without_Number_SRD_1.0.pdf
    `-- styles.css
```

## Runtime Data

These paths are intentionally ignored by Git and must be backed up on the droplet:

```text
server-data/
|-- accounts.properties
|-- blocked-access.properties
|-- nda-audit/
|-- feedback/
`-- request-logs/

drafts/
|-- *.gmrf
`-- characters/
    `-- *.gmcf
```

Local development mode uses a separate ignored tree and never points at the normal runtime paths:

```text
.local-dev/
|-- local-access.key     # 256-bit local session bootstrap key; ACL-restricted to the current Windows user.
|-- drafts/
`-- server-data/
```

The root `run-local.ps1` launcher is also intentionally ignored as a machine-local convenience file. Recreate it when setting up a fresh clone.

## External Local Reference

The richer character generator project is currently outside this repo:

```text
C:/Users/John/IdeaProjects/untitled/gmrules-character/
```

Key referenced file:

```text
src/main/java/com/gamemaker/gmrules/character/CharacterFile.java
```

Closed beta now keeps the web-side lightweight `.gmcf` draft flow for resume/save behavior and bridges finished downloads through `gmrules-builder/src/main/java/com/gamemaker/gmrules/character/CharacterFileIO.java`.
`gmrules-builder/src/test/java/com/gamemaker/gmrules/character/CharacterFileRoundTripTest.java`
writes a `.gmrf` and reads it back, both from a character and from a draft, and
checks that a raised granted Skill keeps its rank and its point cost.
