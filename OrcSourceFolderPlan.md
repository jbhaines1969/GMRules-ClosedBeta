# ORC Source Folder Plan

## Purpose

This is the working source-scope plan for using the ignored ORC pack checkout in
`games/orc-source/` to complete the first character-generation conversion. It does
not authorize copying the complete pack set, define the final core architecture, or
begin conversion. Attribution for the licensed material is in [NOTICE](NOTICE).

Every selected object must be filtered independently by
`system.publication.license`. Include only an explicit `ORC` value. Ignore `OGL`.
Exclude missing, blank, or unknown values with diagnostics. Never infer permission
from a folder, publication, neighboring object, or referenced object. An ORC object
that references a non-ORC or unavailable object retains an explicit unresolved
reference diagnostic; the referenced object is not imported.

## Index Evidence

- The pack root contains 99 top-level folders and 29,673 JSON files.
- `_folders.json` files describe presentation taxonomy, not a complete element or
  dependency index.
- Actual relationships use compendium-style references such as
  `Compendium.<system>.classfeatures.Item.<id>` and embedded `system.items` records.
- The conversion must build a temporary pack/key-to-core-object map. Source `_id`
  values and compendium IDs remain source keys and never become core IDs.
- Filename inspection confirms that `class-features/` contains source records for
  all fifteen choice families that the earlier importer lacked, including
  subclass-defining choices for each class.

## Required Definition Folders

These are the initial Character Generation catalog roots. Scan their metadata for
license classification, but translate only accepted ORC records.

| Folder | Character-generation role |
| --- | --- |
| `ancestries/` | Core `Race` definitions, boosts, flaws, languages, speed, senses, HP, traits, and granted ancestry features. |
| `ancestry-features/` | Features embedded or referenced by ancestry definitions; translate Skill-like features as typed Skills where appropriate. |
| `heritages/` | Core `Heritage` definitions, ancestry restrictions, versatile heritage relationships, traits, rules, and granted actions. |
| `backgrounds/` | Background boosts, trained Skills, Lore choices, traits, and granted feats. |
| `classes/` | Class chassis, proficiencies, HP, key abilities, generation schedules, spellcasting declarations, and embedded class-feature references. |
| `class-features/` | Class features, subclass/choice-family requirements, and their candidates; this is the principal source for the earlier importer's gaps. |
| `feats/` | Ancestry, archetype, class, general, mythic, and Skill feats; map feat-like records to core `Skill` with category/type `Feat`. |
| `equipment/` | Weapons, armor, shields, gear, consumables, kits, prices, usage, traits, and starting-equipment candidates. Do not create owned-item instance identity in this task. |
| `spells/` | Cantrips, ranked spells, focus spells, and rituals required by class, deity, feat, or feature selections. |
| `deities/` | Deity decisions, granted Skills, weapons, fonts, domains, sanctification, and spell references. |
| `familiar-abilities/` | Familiar choices granted by classes and feats. Model only what current Character Generation requires; do not invent a full companion architecture. |
| `actions/` | Action definitions referenced by ancestries, heritages, feats, class features, spells, and familiar abilities. Core must own their meaning; consumers must not interpret action strings. |

## Reference-Driven Support Folders

Do not bulk-import these as initial Character Generation catalogs. Include an ORC
record only when an accepted required definition references it or core validation
needs it to determine character completion.

| Folder | Dependency role |
| --- | --- |
| `conditions/` | Typed conditions referenced by rules and needed to preserve authoritative prerequisites or granted state. |
| `feat-effects/` | Effect templates referenced by accepted feats or class features. |
| `equipment-effects/` | Effect templates referenced by accepted equipment. |
| `spell-effects/` | Effect templates referenced by accepted spells. |
| `other-effects/` | Shared effect templates referenced across actions and character elements. |

If dependency traversal identifies another pack, add it here only after inspecting
that pack's `_folders.json` when present and at most one representative element
record to establish its schema and role.

## Excluded From Initial Character Generation

- Every bestiary, monster-core, npc-core, npc-gallery, and blog-bestiary folder
  contains creatures or encounter material, not player-character definition
  catalogs.
- Pregen and iconics folders contain completed example characters, not authoritative
  generation definitions.
- Action-macro, macro, and adventure-specific-action folders are consumer or scenario
  automation, not core Character Generation contracts.
- Campaign-effect, campaign-specific feature, society-boon, boon-and-curse, critical
  deck, rollable table, hazard, vehicle, journal, and adventure folders remain out of
  the initial scope unless an accepted required record creates a concrete dependency
  that cannot be represented without them.

## Sampled Schema Evidence

Only one element JSON was inspected from each candidate folder. Folder indexes and
filenames were used for the rest.

| Folder | Evidence |
| --- | --- |
| `ancestries/` | `type: ancestry`; ORC; embeds an ancestry-feature reference. |
| `ancestry-features/` | `type: feat`; feature rules and equipment/feat references; the sampled record is OGL and therefore excluded. |
| `backgrounds/` | `type: background`; ORC; boosts, trained Skills, and feat references. |
| `classes/` | `type: class`; ORC; class schedules, proficiencies, rules, and class-feature references. |
| `class-features/` | `type: feat`; ORC; references three candidate features of one choice family. |
| `feats/` | `type: feat`; ORC; prerequisites, traits, and action reference. |
| `heritages/` | `type: heritage`; ORC; ancestry and action references. |
| `equipment/` | `type: weapon`; ORC; complete catalog weapon fields. |
| `spells/` | `type: spell`; ORC; spell rank, damage, defense, duration, targeting, and traits. |
| `deities/` | `type: deity`; ORC; attributes, domains, font, Skill, spells, and weapons. |
| `familiar-abilities/` | `type: action`; ORC; action metadata and action reference. |
| `actions/` | `type: action`; ORC; authoritative action metadata. |
| `conditions/` | `type: condition`; ORC; rules and condition relationships. |
| `feat-effects/` | `type: effect`; ORC; feat/effect references and source rule elements. |
| `equipment-effects/` | `type: effect`; ORC; equipment reference and effect rule. |
| `spell-effects/` | `type: effect`; ORC; spell/effect references and effect rule. |
| `other-effects/` | `type: effect`; ORC; shared action reference and effect rules. |

## Execution Plan

1. Freeze the ignored pack manifest and hashes.
2. Map source pack names to local folders.
3. Scan object licenses and emit exclusions.
4. Seed accepted required definitions.
5. Build transient source-reference indexes.
6. Traverse accepted object dependencies.
7. Reject non-ORC dependency content.
8. Compare candidates with the earlier importer's requirements.
9. Inventory missing core element contracts.
10. Define core-owned construction requests.
11. Translate definitions through core APIs.
12. Verify no excluded content persisted.
13. Verify relationships and diagnostics reload.

## Known Non-Pack Inputs

The packs do not expose first-class folders for base Attributes, Skills, languages,
proficiency-rank definitions, trait definitions, currencies, or the full
level-one generation sequence. Treat their slugs and embedded values as
references/evidence, not consumer-owned mechanics. Compare them with the earlier
importer's `system.json` and existing core definitions, then add or refactor
authoritative core contracts where required.
