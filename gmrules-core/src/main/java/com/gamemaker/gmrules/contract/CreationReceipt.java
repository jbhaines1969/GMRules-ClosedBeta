/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Core-issued evidence of one finalised Class and Skill creation.
 *
 * <p>The receipt records the chosen Class, the Skills the Class grants, the
 * automatic Skills, the selected Skill ranks, the proficiencies and resources the
 * Class grants, the revision, and the contribution ledger with decision
 * provenance.</p>
 */
public record CreationReceipt(
    int formatVersion,
    ContractVersion contractVersion,
    RulesRevision rules,
    String classId,
    String className,
    int classLevel,
    List<String> classSkillIds,
    List<String> automaticSkillIds,
    Map<String, Integer> selectedSkillRanks,
    List<String> weaponProficiencyIds,
    List<String> armorProficiencyIds,
    List<String> toolProficiencyIds,
    List<String> savingThrowProficiencyIds,
    Map<String, Integer> classResourceAmounts,
    long revision,
    ContributionLedger ledger
) {

    /** The only creation receipt format this build writes. */
    public static final int FORMAT_VERSION = 1;

    public CreationReceipt {
        contractVersion = Objects.requireNonNullElse(contractVersion, ContractVersion.CURRENT);
        rules = Objects.requireNonNull(rules, "A creation receipt needs a rules revision.");
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalArgumentException(
                "Unsupported creation receipt format " + formatVersion + "."
            );
        }
        classId = Objects.toString(classId, "").trim();
        className = Objects.toString(className, "").trim();
        classLevel = Math.max(0, classLevel);
        classSkillIds = copyStrings(classSkillIds);
        automaticSkillIds = copyStrings(automaticSkillIds);
        selectedSkillRanks = copyRanks(selectedSkillRanks);
        weaponProficiencyIds = copyStrings(weaponProficiencyIds);
        armorProficiencyIds = copyStrings(armorProficiencyIds);
        toolProficiencyIds = copyStrings(toolProficiencyIds);
        savingThrowProficiencyIds = copyStrings(savingThrowProficiencyIds);
        classResourceAmounts = copyRanks(classResourceAmounts);
        ledger = Objects.requireNonNullElse(ledger, ContributionLedger.EMPTY);
        if (revision < 0) {
            throw new IllegalArgumentException("A revision cannot be negative.");
        }
    }

    private static List<String> copyStrings(List<String> source) {
        ArrayList<String> copy = new ArrayList<>();
        for (String value : Objects.requireNonNullElse(source, List.<String>of())) {
            String safeValue = Objects.toString(value, "").trim();
            if (!safeValue.isEmpty()) {
                copy.add(safeValue);
            }
        }
        return List.copyOf(copy);
    }

    private static Map<String, Integer> copyRanks(Map<String, Integer> source) {
        LinkedHashMap<String, Integer> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry
            : Objects.requireNonNullElse(source, Map.<String, Integer>of()).entrySet()) {
            String key = Objects.toString(entry.getKey(), "").trim();
            if (!key.isEmpty()) {
                copy.put(key, Math.max(0, Objects.requireNonNullElse(entry.getValue(), 0)));
            }
        }
        return Map.copyOf(copy);
    }
}
