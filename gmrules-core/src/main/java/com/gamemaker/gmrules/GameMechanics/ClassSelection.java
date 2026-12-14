/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
 - Eligibility returns a result with a reason; it never returns null.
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
 * Core-owned Character Class eligibility for Character Generation.
 *
 * <p>Core names which Classes are legal for the current Attribute state and why
 * one is refused. A consumer chooses among the legal Classes; it does not decide
 * legality.</p>
 */
public final class ClassSelection {

    /** No refusal. */
    public static final String REASON_NONE = "";

    /** The requested Class id is not in this Game. */
    public static final String REASON_NOT_FOUND = "classNotFound";

    /** A required Attribute score is below the Class minimum. */
    public static final String REASON_ATTRIBUTE_MINIMUM = "attributeMinimum";

    private ClassSelection() {
    }

    /** Returns every Class with a core-owned eligibility result. */
    public static List<Result> evaluate(
        Collection<CharacterClass> classSource,
        Map<String, Integer> attributeScores
    ) {
        Collection<CharacterClass> safeClasses = Objects.requireNonNullElse(classSource, List.of());
        Map<String, Integer> safeScores = copyIntegerMap(attributeScores);
        ArrayList<Result> results = new ArrayList<>();
        for (CharacterClass characterClass : safeClasses) {
            results.add(evaluate(Objects.requireNonNull(characterClass, "characterClass"), safeScores));
        }
        return List.copyOf(results);
    }

    /** Returns only the Classes legal for the supplied Attribute state. */
    public static List<Result> eligibleOptions(
        Collection<CharacterClass> classSource,
        Map<String, Integer> attributeScores
    ) {
        ArrayList<Result> options = new ArrayList<>();
        for (Result result : evaluate(classSource, attributeScores)) {
            if (result.isEligible()) {
                options.add(result);
            }
        }
        return List.copyOf(options);
    }

    /** Revalidates and resolves one stable Class id. */
    public static Result select(
        Collection<CharacterClass> classSource,
        Map<String, Integer> attributeScores,
        String classId
    ) {
        String safeClassId = Objects.toString(classId, "").trim();
        for (Result result : evaluate(classSource, attributeScores)) {
            if (result.getClassId().equals(safeClassId)) {
                return result;
            }
        }
        return Result.unavailable(safeClassId, REASON_NOT_FOUND, "", 0, 0);
    }

    /** Evaluates one Class against the supplied Attribute state. */
    public static Result evaluate(
        CharacterClass characterClass,
        Map<String, Integer> attributeScores
    ) {
        CharacterClass safeClass = Objects.requireNonNullElseGet(
            characterClass,
            () -> new CharacterClass("")
        );
        Map<String, Integer> safeScores = copyIntegerMap(attributeScores);
        for (Map.Entry<String, Integer> requirement : safeClass.getRequiredAttributeScores().entrySet()) {
            String attributeId = Objects.toString(requirement.getKey(), "").trim();
            int requiredScore = Objects.requireNonNullElse(requirement.getValue(), 0);
            int actualScore = safeScores.getOrDefault(attributeId, 0);
            if (!attributeId.isEmpty() && requiredScore > 0 && actualScore < requiredScore) {
                return Result.fromClass(
                    safeClass,
                    false,
                    REASON_ATTRIBUTE_MINIMUM,
                    attributeId,
                    requiredScore,
                    actualScore
                );
            }
        }
        return Result.fromClass(safeClass, true, REASON_NONE, "", 0, 0);
    }

    private static LinkedHashMap<String, Integer> copyIntegerMap(Map<String, Integer> source) {
        Map<String, Integer> safeSource = Objects.requireNonNullElse(source, Map.of());
        LinkedHashMap<String, Integer> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : safeSource.entrySet()) {
            String key = Objects.toString(entry.getKey(), "").trim();
            if (!key.isEmpty()) {
                copy.put(key, Objects.requireNonNullElse(entry.getValue(), 0));
            }
        }
        return copy;
    }

    private static ArrayList<String> copyStringList(Collection<String> source) {
        Collection<String> safeSource = Objects.requireNonNullElse(source, List.of());
        ArrayList<String> copy = new ArrayList<>();
        for (String value : safeSource) {
            String safeValue = Objects.toString(value, "").trim();
            if (!safeValue.isEmpty() && !copy.contains(safeValue)) {
                copy.add(safeValue);
            }
        }
        return copy;
    }

    /** One Class with its eligibility result and its granted Class Skill ids. */
    public static final class Result {

        private String classId = "";
        private String name = "";
        private String description = "";
        private boolean eligible = false;
        private String reason = "";
        private String attributeId = "";
        private int requiredScore = 0;
        private int actualScore = 0;
        private List<String> classSkillIds = new ArrayList<>();

        private Result() {
        }

        private static Result fromClass(
            CharacterClass characterClass,
            boolean eligible,
            String reason,
            String attributeId,
            int requiredScore,
            int actualScore
        ) {
            Result result = new Result();
            result.classId = Objects.toString(characterClass.getId(), "").trim();
            result.name = Objects.toString(characterClass.getName(), "");
            result.description = Objects.toString(characterClass.getDescription(), "");
            result.eligible = eligible;
            result.reason = Objects.toString(reason, "");
            result.attributeId = Objects.toString(attributeId, "");
            result.requiredScore = requiredScore;
            result.actualScore = actualScore;
            result.classSkillIds = copyStringList(characterClass.<String>getArray("classSkills"));
            return result;
        }

        private static Result unavailable(
            String classId,
            String reason,
            String attributeId,
            int requiredScore,
            int actualScore
        ) {
            Result result = new Result();
            result.classId = classId;
            result.eligible = false;
            result.reason = Objects.toString(reason, "");
            result.attributeId = Objects.toString(attributeId, "");
            result.requiredScore = requiredScore;
            result.actualScore = actualScore;
            return result;
        }

        public String getClassId() { return classId; }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public boolean isEligible() { return eligible; }
        public String getReason() { return reason; }
        public String getAttributeId() { return attributeId; }
        public int getRequiredScore() { return requiredScore; }
        public int getActualScore() { return actualScore; }
        public List<String> getClassSkillIds() { return List.copyOf(classSkillIds); }
    }
}
