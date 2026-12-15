/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
 - A refused outcome changes no state.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.GameMechanics;

import com.gamemaker.gmrules.CharacterElements.Background;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.ElementRegistryKey;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Core-owned Skill-point budget for one character.
 *
 * <p>Every number comes from the Game: the Class point fields, the Background
 * starting points, the Leveling progression, and the rank-cap formulas. Core does
 * the arithmetic and refuses an illegal spend. It holds no fixed number and no
 * fixed formula of its own.</p>
 *
 * <p>Only declared values are used. Core does not add an Attribute modifier
 * because the Game declares no modifier rule for Skill points.</p>
 */
public record SkillPointBudget(
    int allowance,
    int spent,
    int remaining,
    List<String> classSkillIds,
    boolean gameUsesSkillRanks,
    Map<String, Integer> skillRankCaps
) {

    /** Outcome code: the spend is legal. */
    public static final String REASON_NONE = "";

    /** Outcome code: the Skill id is not in this Game. */
    public static final String REASON_UNKNOWN_SKILL = "unknownSkill";

    /** Outcome code: the requested rank is negative. */
    public static final String REASON_ILLEGAL_RANK = "illegalRank";

    /** Outcome code: the rank is above the declared cap. */
    public static final String REASON_RANK_CAP = "rankCap";

    /** Outcome code: the spend costs more points than remain. */
    public static final String REASON_BUDGET_EXCEEDED = "budgetExceeded";

    public SkillPointBudget {
        allowance = Math.max(0, allowance);
        spent = Math.max(0, spent);
        remaining = Math.max(0, remaining);
        classSkillIds = copyStrings(classSkillIds);
        skillRankCaps = copyRanks(skillRankCaps);
    }

    /** Reads the budget a Game gives this character right now. */
    public static SkillPointBudget of(Game game, GMRCharacter character) {
        GMRCharacter safeCharacter = Objects.requireNonNullElseGet(character, GMRCharacter::new);
        return of(game, safeCharacter, safeCharacter.getCharacterClass());
    }

    /** Reads the budget this character would have with a candidate Class. */
    public static SkillPointBudget of(
        Game game,
        GMRCharacter character,
        CharacterClass candidateClass
    ) {
        Game safeGame = Objects.requireNonNullElseGet(game, () -> new Game(""));
        GMRCharacter safeCharacter = Objects.requireNonNullElseGet(character, GMRCharacter::new);
        CharacterClass characterClass = Objects.requireNonNullElseGet(
            candidateClass,
            () -> new CharacterClass("")
        );
        Background background = safeCharacter.getBackground();
        int level = safeCharacter.getClassLevel();
        LevelingMethod leveling = safeGame.getLevelingMethod();
        int allowance = allowance(leveling, characterClass, background, level);
        int spent = spent(safeCharacter.getSelectedSkills());
        List<String> classSkills = copyStrings(characterClass.<String>getArray("classSkills"));
        int classCap = cap(
            leveling.isUsesSkillRankCaps(), leveling.getSkillRankCapFormula(), level);
        int otherCap = cap(
            leveling.isUsesSkillRankCaps(), leveling.getCrossClassRankCapFormula(), level);
        boolean gameUsesRanks = safeGame.usesSkillRanks();
        LinkedHashMap<String, Integer> skillCaps = new LinkedHashMap<>();
        for (Skill skill : safeGame.getElementRegistry(ElementRegistryKey.SKILLS)
            .getAllReadOnly()) {
            String skillId = Objects.toString(skill.getId(), "").trim();
            if (!skillId.isEmpty()) {
                skillCaps.putIfAbsent(
                    skillId,
                    capForSkill(
                        skill, classSkills.contains(skillId), classCap, otherCap,
                        gameUsesRanks)
                );
            }
        }
        return new SkillPointBudget(
            allowance,
            spent,
            Math.max(0, allowance - spent),
            classSkills,
            gameUsesRanks,
            skillCaps
        );
    }

    /** True when the id is a Class Skill of the current Class. */
    public boolean isClassSkill(String skillId) {
        return classSkillIds.contains(Objects.toString(skillId, "").trim());
    }

    /**
     * Whether Skills have ranks in this Game.
     *
     * <p>The Game switch {@code usesSkillRanks} owns this answer. When it is false,
     * every Skill is known or not known.</p>
     */
    public boolean hasSkillRanks() {
        return gameUsesSkillRanks;
    }

    /**
     * The rank cap for one Skill, from the caps this budget built.
     *
     * <p>When the Game gives Skills no ranks, the cap is 1: a Skill is known or not
     * known. A Skill that declares a maximum rank keeps that limit. The budget
     * builds every cap in {@link #of}, so the spend path and the plan check read one
     * answer.</p>
     */
    public int skillCapFor(String skillId) {
        String safeId = Objects.toString(skillId, "").trim();
        Integer declared = skillRankCaps.get(safeId);
        if (declared != null) {
            return Math.max(0, declared);
        }
        return gameUsesSkillRanks ? 0 : 1;
    }

    /** The rank cap for one Skill object. */
    public int skillCapFor(Skill skill) {
        if (skill == null) {
            return 0;
        }
        return skillCapFor(skill.getId());
    }

    /** Checks every selected rank against the budget, without changing state. */
    public Outcome validate(Map<String, Integer> selectedRanks) {
        Map<String, Integer> safeRanks = Objects.requireNonNullElse(selectedRanks, Map.of());
        int total = 0;
        for (Map.Entry<String, Integer> entry : safeRanks.entrySet()) {
            String skillId = Objects.toString(entry.getKey(), "").trim();
            int rank = Math.max(0, Objects.requireNonNullElse(entry.getValue(), 0));
            if (rank == 0) {
                continue;
            }
            int cap = skillCapFor(skillId);
            if (cap > 0 && rank > cap) {
                return new Outcome(
                    false,
                    REASON_RANK_CAP,
                    skillId,
                    rank,
                    remaining,
                    "The Skill may reach rank " + cap + "; the plan asks for " + rank + "."
                );
            }
            total += rank;
        }
        if (total > allowance) {
            return new Outcome(
                false,
                REASON_BUDGET_EXCEEDED,
                "",
                total,
                remaining,
                "The plan spends " + total + " points and the Game allows " + allowance + "."
            );
        }
        return new Outcome(true, REASON_NONE, "", 0, Math.max(0, allowance - total), "");
    }

    /** Result of one spend attempt. */
    public record Outcome(
        boolean accepted,
        String reason,
        String skillId,
        int rank,
        int remaining,
        String message
    ) {
        public Outcome {
            reason = Objects.toString(reason, "");
            skillId = Objects.toString(skillId, "").trim();
            message = Objects.toString(message, "");
        }
    }

    private static int allowance(
        LevelingMethod leveling,
        CharacterClass characterClass,
        Background background,
        int level
    ) {
        int backgroundPoints = background.getStartingSkillPoints();
        if (!leveling.isGrantsSkillPoints()) {
            return backgroundPoints;
        }
        String progression = Objects.toString(leveling.getSkillPointProgression(), "")
            .trim()
            .toLowerCase(Locale.ROOT);
        int points;
        if ("byclass".equals(progression)) {
            points = classPoints(characterClass, level);
        } else {
            points = levelingPoints(leveling, level);
        }
        return backgroundPoints + Math.max(0, points);
    }

    private static int classPoints(CharacterClass characterClass, int level) {
        int safeLevel = Math.max(1, level);
        int total = characterClass.getStartingSkillPoints();
        if (characterClass.isSkillPointsSameAllLevels()) {
            total += characterClass.getSkillPointsPerLevel() * (safeLevel - 1);
            return total;
        }
        Map<Integer, Integer> byLevel = characterClass.getSkillPointsByLevel();
        for (int current = 2; current <= safeLevel; current++) {
            total += Math.max(0, Objects.requireNonNullElse(byLevel.get(current), 0));
        }
        return total;
    }

    private static int levelingPoints(LevelingMethod leveling, int level) {
        int safeLevel = Math.max(1, level);
        int total = 0;
        for (int current = 1; current <= safeLevel; current++) {
            total += leveling.getSkillPointsForLevel(current);
        }
        return total;
    }

    private static int spent(Map<Skill, Integer> selectedSkills) {
        int total = 0;
        for (Map.Entry<Skill, Integer> entry : selectedSkills.entrySet()) {
            total += Math.max(0, Objects.requireNonNullElse(entry.getValue(), 0));
        }
        return total;
    }

    private static int capForSkill(
        Skill skill,
        boolean classSkill,
        int classCap,
        int otherCap,
        boolean gameUsesRanks
    ) {
        int cap = classSkill ? classCap : otherCap;
        if (!gameUsesRanks) {
            cap = cap > 0 ? Math.min(cap, 1) : 1;
        }
        int declaredMax = skill.getMaxRanks();
        if (declaredMax > 0) {
            cap = cap > 0 ? Math.min(cap, declaredMax) : declaredMax;
        }
        return Math.max(0, cap);
    }

    private static int cap(boolean usesCaps, String formula, int level) {
        if (!usesCaps) {
            return 0;
        }
        OptionalInt value = RankFormula.evaluate(Objects.toString(formula, ""), Math.max(1, level));
        return value.isPresent() ? Math.max(0, value.getAsInt()) : 0;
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

    /** Evaluates a small safe formula over the level: numbers, level, and arithmetic. */
    static final class RankFormula {

        private final String text;
        private final int level;
        private int index = 0;

        private RankFormula(String text, int level) {
            this.text = Objects.toString(text, "").trim().toLowerCase(Locale.ROOT);
            this.level = Math.max(1, level);
        }

        static OptionalInt evaluate(String text, int level) {
            RankFormula formula = new RankFormula(text, level);
            if (formula.text.isEmpty()) {
                return OptionalInt.empty();
            }
            try {
                int value = formula.expression();
                formula.skipSpace();
                if (formula.index != formula.text.length()) {
                    return OptionalInt.empty();
                }
                return OptionalInt.of(value);
            } catch (RuntimeException error) {
                return OptionalInt.empty();
            }
        }

        private int expression() {
            int value = term();
            while (true) {
                skipSpace();
                if (take('+')) {
                    value += term();
                } else if (take('-')) {
                    value -= term();
                } else {
                    return value;
                }
            }
        }

        private int term() {
            int value = factor();
            while (true) {
                skipSpace();
                if (take('*')) {
                    value *= factor();
                } else if (take('/')) {
                    int divisor = factor();
                    if (divisor == 0) {
                        throw new ArithmeticException("Divide by zero.");
                    }
                    value /= divisor;
                } else {
                    return value;
                }
            }
        }

        private int factor() {
            skipSpace();
            if (take('(')) {
                int value = expression();
                skipSpace();
                if (!take(')')) {
                    throw new IllegalArgumentException("Missing close bracket.");
                }
                return value;
            }
            if (take('-')) {
                return -factor();
            }
            if (text.startsWith("level", index)) {
                index += "level".length();
                return level;
            }
            int start = index;
            while (index < text.length() && Character.isDigit(text.charAt(index))) {
                index++;
            }
            if (start == index) {
                throw new IllegalArgumentException("Unknown token.");
            }
            return Integer.parseInt(text.substring(start, index));
        }

        private boolean take(char expected) {
            skipSpace();
            if (index < text.length() && text.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void skipSpace() {
            while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
                index++;
            }
        }
    }
}
