# Core System Coverage Plan

Updated: 2026-12-14

## Goal

Make core able to run any standard tabletop rules system that is publicly licensed,
without adding system-specific Java for each one.

"Publicly licensed" means the rules text permits redistribution and derived
machine-readable data under a named licence: ORC, OGL 1.0a, CC-BY, or public
domain. Systems whose rules cannot be redistributed are out of scope, not
"unsupported".

## Definition Of Done

Core can handle a known system when, for that system's `.gmrf` file, all of these
are true:

1. **Discovery.** Core reports which capabilities the Game supports, by version,
   with explicit unsupported results for the rest. No consumer reads rule flags
   to infer a formula.
2. **Character Generation.** Core generates a legal, combat-ready character
   through decisions that the Game supplies.
3. **Combat.** Core runs a full combat: opening order, turns, legal actions,
   attack, defense, damage, mitigation, harm, required statuses and resources,
   and a rules-defined end state.
4. **Decisions and events.** Core asks for every player or referee choice it
   needs, and returns structured events a consumer can display, pause, replay, or
   transmit.
5. **No system code in consumers.** A consumer written once runs the new Game
   without a code change.
6. **No system code in core.** Nothing in core names a system. A new system adds
   data, a conversion mapping, and diagnostics. If it needs a mechanic, that
   mechanic is added as a named, generic primitive and proven on a second system
   before it is trusted.

Condition 6 is the one that decides whether the product promise holds. Conditions
1 to 5 can be met for one system by writing that system into core, and that is the
failure mode this plan exists to prevent.

## Two Separate Problems

Most missing work falls into one of two buckets. Do not mix them.

- **Data.** Getting a licensed system into a `.gmrf`: licensing checks, source
  selection, field mapping, relationship resolution, diagnostics.
- **Mechanics.** Making core execute what the data describes, with no new Java
  per system.

A data gap cannot be fixed by mechanics work, and a missing mechanic cannot be
hidden by richer data. Existing docs have sometimes blurred this line; this plan
keeps them apart on purpose.

## Current Baseline (verified 2026-12-14)

Owned and executable in core:

- 25 typed element registries, licence and provenance metadata, `.gmrf` save/load.
- Attribute generation, including creator-authored roll adjustments.
- Race and Background selection gates.
- Attack generation, Defense generation, and one-attack Attack Resolution. The
  Attack Resolution module is the best existing example of a core-owned
  `ResolutionInput` / `ResolutionResult` contract.
- `GMRCharacter` with snapshotted element objects and stable IDs.

Owned as data only:

- `CombatMethod`, `SaveMethod`, `LevelingMethod`, `ArmorClassMethod`. Their own
  documentation says descendant applications interpret the flags and apply the
  values. That is the architecture violation this plan closes, in either
  direction: make them executable, or declare the capability unsupported.
- `Effect`, `Status`, `Action`, `Spell`, `MovementType`: described, not executed.

Absent:

- Damage calculation, mitigation, and harm application.
- Combat session: order, turns, action economy, targets, end condition.
- Decision protocol and event log.
- Capability discovery and contract versioning.
- Movement and spellcasting execution.
- Owned item instances, general resources, multiclass state.
- Conversion beyond one level-one ORC batch.

## Selected Demonstration Systems (2026-12-14)

| System | Licence | Why it is in the proof | What it stresses |
|---|---|---|---|
| First Game (ORC source) | ORC | First Game; licensed data already converted at level one | d20 plus modifier against a target number, graded critical outcomes, HP, decision-heavy generation |
| Second Game (OGL source) | OGL 1.0a | Second Game; licensed data, not yet converted | d20 plus modifier, damage save and soak, conditions instead of hit points, power effects |
| Dice-pool system (original) | Original expression | Third Game; strongest mechanical contrast | Any die size, variable difficulty, counted successes, soak, health levels with wound penalties, initiative, resource pools |

Why this trio: the two licensed systems share a d20-plus-modifier resolution shape, so they
test whether the contract stays generic when two systems look alike. The dice-pool
system changes the resolution family, so it tests the primitive boundary itself. A
third system that merely reskinned a d20 roll would prove nothing.

### Third Game: Original Expression Only

Mechanics are free to implement. Game systems and methods are not protected as
such. Expression is not free: names, rules prose, trait lists, and stat blocks from
any commercial book are protected, whether or not that book is easy to download.

Rules for this Game:

- Implement mechanics only: dice pools, difficulty, counted successes, soak,
  health levels, initiative, and resource pools.
- Use John's own names, his own prose, and his own numbers. Do not copy a trait
  list, a faction, a power, or a stat block from any published product.
- Do not add another system's text, data, or name to this repository, to `games/`,
  or to a converter profile, even as a comparison fixture.
- Do not describe the Game as a conversion of a commercial product. It is an
  original Game that happens to use generic dice-pool mechanics.
- The test: a reader cannot tell which commercial product inspired it. When that
  holds, the Game can be committed and shown publicly.

### What The Dice-Pool System Requires From Core

- **Dice-pool primitive with any die size.** Roll N dice of a configured type, count
  those meeting a per-die threshold, compare the count to a target. Die size is
  configuration: d4, d6, d8, d10, d12, d20, or any custom number of sides. Do not
  hard-code a size in a primitive, class name, test, or default value. The Attack
  pool reducers are a start, but this must be a general primitive, not attack-only
  (P4.1, P4.6).
- **Variable difficulty and botch handling.** Difficulty set per roll, ones
  cancelling successes, and an explicit failure state below zero.
- **Opposed and extended rolls.** Two pools compared; repeated rolls accumulated to
  a target.
- **Soak and damage reduction by type** before harm (P4.2).
- **Health levels with wound penalties**, not only hit points. Core must not force
  an HP model or a numeric armour class (P3.5, P4.2).
- **Initiative and turn order** (P4.3).
- **Resource pools with spend and refresh**, such as a resolve pool and a
  vitality pool (P3.4, P4.4).
- **Conditions with duration and stacking** (P4.4, G3).
- **Generation by category allocation plus freebie and merit choices**, with core
  owning the budget and legality (P3).

## Gap List, In Dependency Order

| # | Gap | Owner | Why it blocks the goal |
|---|---|---|---|
| G1 | Versioned Game contract: capability discovery, lifecycle, decisions, events, explicit incompatibility | core | Without it, a consumer must inspect flags, which is the thing the product forbids |
| G2 | Decision and contribution session: provenance, revision binding, retraction, save/resume, injected randomness | core | Chargen and combat both need the same decision loop; building it twice is how systems leak into consumers |
| G3 | Generic mechanic primitives: dice pools with named outputs, comparisons, modifier assembly with stacking, resource accounting, effect and status application, staged damage | core | These are what a new system should configure. Today each system risks its own method class |
| G4 | Combat session: initiative and order, turns, action economy, targeting, end conditions | core | A one-attack contract cannot finish a fight |
| G5 | Damage pipeline: generation, type changes, resistance/armour/soak, harm application, defeat | core | Combat stops at the attack today |
| G6 | Complete derived character state and owned item instances | core | Characters are not certifiably combat-ready |
| G7 | Resolution of the data-only methods: execute or mark unsupported | core | Flags interpreted by consumers are a direct contract breach |
| G8 | Conversion kit: licence gate, one mapping profile per system, full reports | converter | Each new system needs repeatable, reviewable import |
| G9 | Conformance kit: tests any Game can run to prove which capabilities work | audit module | "Supports any system" needs evidence, not opinion |
| G10 | Thin consumers: web chargen, combat probe, presenter | builder / poc | To prove 1 to 6, the consumers must stop holding formulas |

## Phases

The existing gates from `CharGenPlan.md` stay: A foundation, B first complete
Game, C three Games, D presenter. This plan fills in the combat and breadth work
around them.

### Phase 0 - Close the open prerequisite (1 to 2 weeks)

- Finish the ORC element mapping in Builder order, starting at Hit Points.
- Convert the second ruleset, then get explicit confirmation that both
  conversions are done.
- Exit evidence: both prerequisite boxes ticked, no ERROR diagnostics, mapping
  document complete in Builder order.

### Phase 1 - Contract spine (Gate A)

G1 and G2, proven on Attribute generation only.

- Capability list with versions, decision request/answer, event stream,
  diagnostics, incompatibility result.
- Session: start, inspect, answer, revise, save, resume, finalise. Randomness
  injected and recorded. Answers atomic and idempotent.
- One core-only controller that answers decisions without touching builder code.
- Exit evidence: save and resume of an in-progress session, with no reroll and no
  repeated grant; stale and invalid answers rejected; controller depends only on
  published core API.

### Phase 2 - First Game end to end (Gate B)

- Extend G2 across Race, Background, Class, Skills, gear, derived state, and
  finalisation for ORC.
- G3 grows only as ORC demands, one primitive at a time, each with a second
  later use in mind.
- Exit evidence: one legal, finalised, combat-ready ORC character created by the
  core-only controller, exported, reloaded, and identical.

### Phase 3 - First full combat (part of Gate C)

- G4, G5 and the required part of G6 for ORC.
- Damage stages stay separate: generation, type, mitigation, harm, defeat.
- Both control modes run on the same decision requests: fully automated, and
  player input. Same requests, different answerer.
- Exit evidence: two ORC characters fight to a defined end, twice, with replay
  from the recorded randomness.

### Phase 4 - Second and third systems (Gate C)

- Add the second system, then the original dice-pool system (chosen 2026-12-14). It carries
  any die size, so the pool primitive must take the die type as configuration and
  must not assume ten sides anywhere.
- For each: complete characters, complete combat, both control modes.
- **Rule of entry:** no system name in core. A missing capability becomes a
  generic primitive (G3) and is exercised by a second system in the same phase.
  If a system needs behaviour that cannot be generalized, record it as explicitly
  unsupported rather than special-cased.
- Exit evidence: one consumer, three Game files, six characters, complete combats.

### Phase 5 - Conformance kit and published contract (Gate D)

- G9: a tracked test module that takes any `.gmrf` and reports capability status:
  supported, unsupported, or failing.
- Publish the contract: versions, lifecycle, decisions, events, validation states,
  revision and migration rules, direct and background-JVM equivalence.
- Presenter: adapt or replace the web Character Generator against the contract.
- Exit evidence: a Game the core team has never seen runs the conformance kit and
  reports exactly which capabilities it supports.

### Phase 6 - Breadth

- Movement, spellcasting, and other domains as generic contracts.
- More conversion profiles. Each should show the Phase 4 rule held: data and
  mapping only.

## Engineering Rules For Keeping The Claim True

1. **No system name in core.** No source-system name or vocabulary in a class, method,
   field, or diagnostic name.
2. **Primitive before special case.** New behaviour enters as a generic primitive
   with typed input and output, then a Game configures it.
3. **Second-use test.** A primitive is not trusted until a second system uses it.
   One user is a special case wearing a generic name.
4. **Data-only means unsupported.** If a mechanic element only holds flags for
   consumers to interpret, core must report that capability as unsupported. It
   must not be listed as working.
5. **Consumer review.** Any consumer diff that contains arithmetic on rule
   values, or reads a rule flag to choose behaviour, is rejected.
6. **Evidence per increment.** Each phase ends with a runnable artifact and a
   recorded result, not a description.
7. **Die type is data.** Never bake a die size into a primitive, a class name, a
   test, or a default. Any size, including a custom one, is configuration that a
   Game supplies.

## Licence And Data Rules

- Do not copy protected expression from any system: no names, rules prose, trait
  lists, or stat blocks. Implement mechanics in your own words and data.
- Accept only records whose licence is explicit and in the allowed set. Missing,
  blank, or unknown licence fails closed with a diagnostic.
- Keep source checkouts out of Git; they mix redistributable and licensed text.
- Generated `.gmrf` files carry provenance and distribution notices.
- Core may not store rule prose. Description text belongs with the element data,
  not in code.
- The conversion report is part of the deliverable: counts, skipped records,
  diagnostics, and licence summary.

## Risks And Decisions Needed

- **Third system: an original dice-pool system with any die size.** Decided on
  2026-12-14. It uses generic mechanics and no protected expression, so it can ship
  in the public demonstration without a licence question. Do not reintroduce a
  commercial label, rules text, or stat block, and do not fix the die size.
- **Scope of "standard".** Decide whether core must support level-1 play only
  per system, or full progression, before Phase 5 conformance claims.
- **ORC depth.** The current catalog is level one. Progression, feats, and
  spellcasting need their own bounded increments.
- **Data-only method resolution.** For `CombatMethod`, `SaveMethod`, and
  `LevelingMethod`, decide per element: execute in core, or mark unsupported and
  remove the flag-reading paths from consumers.
- **Converter maintenance.** One profile per system is affordable; a general
  importer for arbitrary formats is not. Hand-authoring through the Rules Builder
  remains an allowed fallback for systems without a public dataset.
- **Legacy Swing and web consumers.** Rebuilding is allowed and often cheaper.
  Do not preserve them at the cost of contract purity.

## Where This Plan Sits In The Backlog

`TODO.md` sets the order. This plan supplies the detail and the reason for each
platform item. It holds no separate next-task list; if the two disagree, `TODO.md`
wins and this plan is corrected.

| Plan phase | `TODO.md` items |
|---|---|
| Phase 0 prerequisite | P0.1, P0.2 |
| Phase 1 contract spine | P2.1 to P2.5 |
| Phase 2 first complete Game | P3 |
| Phase 3 first full combat | P4 |
| Phase 4 second and third systems | P4.5, P4.6, P5 |
| Phase 5 conformance and presenter | P6 |
| Phase 6 breadth | P7 |

The gap list above maps the same way: G1 and G2 to P2, G3 to P3 and P4.6, G4 and
G5 to P4, G6 to P3.4 and P3.5, G7 to P4.5, G8 to P0.2 and P7.3, G9 to P6.1, and
G10 to P6.3.
