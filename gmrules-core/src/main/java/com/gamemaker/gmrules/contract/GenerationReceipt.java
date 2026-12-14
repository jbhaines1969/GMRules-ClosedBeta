/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
 - Parse fails with a clear message; it never returns a partial receipt.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Core-issued evidence of one finalised Attribute generation.
 *
 * <p>The receipt records the Game it belongs to, the generation type, the rolled
 * sets, the kept set, the final Attribute values, the point counters, the
 * revision, and the contribution ledger with decision provenance. It is issued
 * only by a finalised session and can be saved as text so a later reader can
 * check how a character got its values.</p>
 */
public record GenerationReceipt(
    int formatVersion,
    ContractVersion contractVersion,
    RulesRevision rules,
    String generationType,
    List<List<Integer>> rolledSets,
    int chosenSetIndex,
    Map<String, Integer> finalValues,
    int pointsSpent,
    int pointsRemaining,
    long revision,
    ContributionLedger ledger
) {

    /** The only receipt format this build writes. */
    public static final int FORMAT_VERSION = 1;

    private static final String HEADER = "GMRULES-RECEIPT";

    public GenerationReceipt {
        contractVersion = Objects.requireNonNullElse(contractVersion, ContractVersion.CURRENT);
        rules = Objects.requireNonNull(rules, "A generation receipt needs a rules revision.");
        generationType = Objects.toString(generationType, "").trim();
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalArgumentException(
                "Unsupported receipt format " + formatVersion + "."
            );
        }
        if (generationType.isEmpty()) {
            throw new IllegalArgumentException("A generation receipt needs a generation type.");
        }
        List<List<Integer>> safeSets = new ArrayList<>();
        for (List<Integer> set : Objects.requireNonNullElse(rolledSets, List.<List<Integer>>of())) {
            safeSets.add(List.copyOf(Objects.requireNonNullElse(set, List.of())));
        }
        rolledSets = List.copyOf(safeSets);
        finalValues = Collections.unmodifiableMap(new LinkedHashMap<>(
            Objects.requireNonNullElse(finalValues, Map.of())));
        ledger = Objects.requireNonNullElse(ledger, ContributionLedger.EMPTY);
        if (revision < 0 || pointsSpent < 0 || pointsRemaining < 0) {
            throw new IllegalArgumentException("Receipt counters cannot be negative.");
        }
        if (chosenSetIndex < -1 || chosenSetIndex >= rolledSets.size()) {
            throw new IllegalArgumentException("Chosen set index is out of range.");
        }
    }

    /** Writes the receipt as text. */
    public String toText() {
        StringBuilder text = new StringBuilder();
        text.append(HEADER).append(' ').append(formatVersion).append('\n');
        text.append("contract|").append(contractVersion.describe()).append('\n');
        text.append("game|").append(rules.gameId()).append('|')
            .append(rules.gameVersion()).append('|')
            .append(rules.gameName()).append('\n');
        text.append("mode|").append(generationType).append('\n');
        text.append("sets|").append(rolledSets.size()).append('\n');
        for (List<Integer> set : rolledSets) {
            text.append("set|").append(join(set)).append('\n');
        }
        text.append("chosen|").append(chosenSetIndex).append('\n');
        for (Map.Entry<String, Integer> entry : finalValues.entrySet()) {
            text.append("final|").append(entry.getKey()).append('|')
                .append(entry.getValue()).append('\n');
        }
        text.append("points|").append(pointsSpent).append('|')
            .append(pointsRemaining).append('\n');
        text.append("revision|").append(revision).append('\n');
        for (Contribution contribution : ledger.contributions()) {
            text.append("ledger|").append(contribution.id()).append('|')
                .append(contribution.targetId()).append('|')
                .append(contribution.kind().name()).append('|')
                .append(contribution.sourceDecisionId()).append('|')
                .append(contribution.sourceOptionId()).append('|')
                .append(contribution.amount()).append('|')
                .append(joinText(new ArrayList<>(contribution.dependsOn()))).append('|')
                .append(contribution.revision()).append('\n');
        }
        return text.toString();
    }

    /** Reads a receipt written by {@link #toText()}. */
    public static GenerationReceipt fromText(String text) {
        String body = Objects.toString(text, "");
        String[] lines = body.split("\n");
        if (lines.length == 0 || !lines[0].startsWith(HEADER + " ")) {
            throw new IllegalArgumentException("Not a GMRules generation receipt.");
        }
        int format;
        try {
            format = Integer.parseInt(lines[0].substring(HEADER.length() + 1).trim());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Receipt format is not a number.", error);
        }
        ContractVersion contract = null;
        RulesRevision rules = null;
        String mode = "";
        List<List<Integer>> sets = new ArrayList<>();
        int setCount = -1;
        int chosen = -1;
        Map<String, Integer> finalValues = new LinkedHashMap<>();
        int pointsSpent = 0;
        int pointsRemaining = 0;
        long revision = 0;
        List<Contribution> contributions = new ArrayList<>();

        for (int index = 1; index < lines.length; index++) {
            String line = lines[index].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|", 9);
            switch (parts[0]) {
                case "contract" -> contract = parseVersion(parts);
                case "game" -> {
                    requireParts(parts, 4, "game");
                    rules = new RulesRevision(parts[1], parts[3], parts[2], contract);
                }
                case "mode" -> {
                    requireParts(parts, 2, "mode");
                    mode = parts[1].trim();
                }
                case "sets" -> {
                    requireParts(parts, 2, "sets");
                    setCount = parseInt(parts[1], "sets");
                }
                case "set" -> sets.add(parseIntList(parts.length > 1 ? parts[1] : ""));
                case "chosen" -> {
                    requireParts(parts, 2, "chosen");
                    chosen = parseInt(parts[1], "chosen");
                }
                case "final" -> {
                    requireParts(parts, 3, "final");
                    finalValues.put(parts[1].trim(), parseInt(parts[2], "final"));
                }
                case "points" -> {
                    requireParts(parts, 3, "points");
                    pointsSpent = parseInt(parts[1], "points");
                    pointsRemaining = parseInt(parts[2], "points");
                }
                case "revision" -> {
                    requireParts(parts, 2, "revision");
                    revision = Long.parseLong(parts[1].trim());
                }
                case "ledger" -> {
                    requireParts(parts, 9, "ledger");
                    contributions.add(new Contribution(
                        parts[1],
                        parts[2],
                        ContributionKind.valueOf(parts[3].trim()),
                        parts[4],
                        parts[5],
                        parseInt(parts[6], "ledger amount"),
                        parseTextList(parts[7]),
                        Long.parseLong(parts[8].trim())
                    ));
                }
                default -> throw new IllegalArgumentException(
                    "Unknown receipt line: " + parts[0]
                );
            }
        }
        if (rules == null) {
            throw new IllegalArgumentException("The receipt has no Game identity.");
        }
        if (setCount >= 0 && setCount != sets.size()) {
            throw new IllegalArgumentException(
                "The receipt declares " + setCount + " sets and holds " + sets.size() + "."
            );
        }
        return new GenerationReceipt(
            format,
            contract,
            rules,
            mode,
            sets,
            chosen,
            finalValues,
            pointsSpent,
            pointsRemaining,
            revision,
            ContributionLedger.of(contributions)
        );
    }

    private static ContractVersion parseVersion(String[] parts) {
        requireParts(parts, 2, "contract");
        String[] pieces = parts[1].trim().split("\\.");
        if (pieces.length != 2) {
            throw new IllegalArgumentException("Contract version is not major.minor.");
        }
        try {
            return new ContractVersion(
                Integer.parseInt(pieces[0].trim()),
                Integer.parseInt(pieces[1].trim())
            );
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Contract version is not numeric.", error);
        }
    }

    private static void requireParts(String[] parts, int count, String name) {
        if (parts.length < count) {
            throw new IllegalArgumentException(
                "Receipt line '" + name + "' needs " + count + " fields."
            );
        }
    }

    private static int parseInt(String value, String name) {
        try {
            return Integer.parseInt(Objects.toString(value, "").trim());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(
                "Receipt field '" + name + "' is not a number.", error
            );
        }
    }

    private static List<Integer> parseIntList(String value) {
        List<Integer> values = new ArrayList<>();
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                values.add(Integer.parseInt(trimmed));
            }
        }
        return values;
    }

    private static List<String> parseTextList(String value) {
        List<String> values = new ArrayList<>();
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                values.add(trimmed);
            }
        }
        return values;
    }

    private static String join(List<Integer> values) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                text.append(',');
            }
            text.append(values.get(index));
        }
        return text.toString();
    }

    private static String joinText(List<String> values) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                text.append(',');
            }
            text.append(values.get(index));
        }
        return text.toString();
    }
}
