/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
 - Absent lists become empty. Absent amounts become 0 and are omitted.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.GameMechanics;

import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What one Character Class grants a character at a level.
 *
 * <p>Core derives the grant from the Class data: Class Skills, automatic Skills,
 * proficiencies, and the resource amount for the level. A character applies the
 * grant through core, and a Class change replaces the old grant.</p>
 */
public record ClassGrants(
    String classId,
    int level,
    List<String> classSkillIds,
    List<String> automaticSkillIds,
    List<String> weaponProficiencyIds,
    List<String> armorProficiencyIds,
    List<String> toolProficiencyIds,
    List<String> savingThrowProficiencyIds,
    Map<String, Integer> resourceAmounts
) {

    public ClassGrants {
        classId = Objects.toString(classId, "").trim();
        level = Math.max(1, level);
        classSkillIds = copyStrings(classSkillIds);
        automaticSkillIds = copyStrings(automaticSkillIds);
        weaponProficiencyIds = copyStrings(weaponProficiencyIds);
        armorProficiencyIds = copyStrings(armorProficiencyIds);
        toolProficiencyIds = copyStrings(toolProficiencyIds);
        savingThrowProficiencyIds = copyStrings(savingThrowProficiencyIds);
        LinkedHashMap<String, Integer> safeAmounts = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry
            : Objects.requireNonNullElse(resourceAmounts, Map.<String, Integer>of()).entrySet()) {
            String key = Objects.toString(entry.getKey(), "").trim();
            int amount = Objects.requireNonNullElse(entry.getValue(), 0);
            if (!key.isEmpty()) {
                safeAmounts.put(key, Math.max(0, amount));
            }
        }
        resourceAmounts = Map.copyOf(safeAmounts);
    }

    /** Reads the grant a Class gives at one level. */
    public static ClassGrants of(CharacterClass characterClass, int level) {
        CharacterClass safeClass = Objects.requireNonNullElseGet(
            characterClass,
            () -> new CharacterClass("")
        );
        int safeLevel = Math.max(1, level);
        LinkedHashMap<String, Integer> amounts = new LinkedHashMap<>();
        for (Map.Entry<String, Map<Integer, Integer>> resource
            : safeClass.getResourcesPerLevel().entrySet()) {
            String key = Objects.toString(resource.getKey(), "").trim();
            if (key.isEmpty()) {
                continue;
            }
            int amount = 0;
            int bestLevel = 0;
            for (Map.Entry<Integer, Integer> entry
                : Objects.requireNonNullElse(resource.getValue(), Map.<Integer, Integer>of()).entrySet()) {
                int atLevel = Objects.requireNonNullElse(entry.getKey(), 0);
                if (atLevel >= 1 && atLevel <= safeLevel && atLevel >= bestLevel) {
                    bestLevel = atLevel;
                    amount = Math.max(0, Objects.requireNonNullElse(entry.getValue(), 0));
                }
            }
            if (amount > 0) {
                amounts.put(key, amount);
            }
        }
        return new ClassGrants(
            safeClass.getId(),
            safeLevel,
            copyStrings(safeClass.<String>getArray("classSkills")),
            copyStrings(safeClass.<String>getArray("automaticSkills")),
            copyStrings(safeClass.<String>getArray("weaponProficiencies")),
            copyStrings(safeClass.<String>getArray("armorProficiencies")),
            copyStrings(safeClass.<String>getArray("toolProficiencies")),
            copyStrings(safeClass.<String>getArray("savingThrowProficiencies")),
            amounts
        );
    }

    private static List<String> copyStrings(Collection<String> source) {
        Collection<String> safeSource = Objects.requireNonNullElse(source, List.of());
        ArrayList<String> copy = new ArrayList<>();
        for (String value : safeSource) {
            String safeValue = Objects.toString(value, "").trim();
            if (!safeValue.isEmpty() && !copy.contains(safeValue)) {
                copy.add(safeValue);
            }
        }
        return List.copyOf(copy);
    }
}
