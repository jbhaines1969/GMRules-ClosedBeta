/*
 FILE CONTRACT (Non-Null):
 - Every field is present. Collections are immutable and hold no null values.
 - Parse fails with a clear message; it never returns a partial document.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A saved decision session.
 *
 * <p>The document is the durable form of a session: the Game it belongs to, the
 * generation type, the rolled sets, the values already placed, the ledger, and
 * the event log. It uses a small line format so core needs no extra library.</p>
 *
 * <p>A document is refused when it was written for another Game version, or by a
 * newer contract version than this core serves. Core never reinterprets old state
 * silently.</p>
 */
public record SessionDocument(
    int formatVersion,
    ContractVersion contractVersion,
    RulesRevision rules,
    String generationType,
    List<List<Integer>> sets,
    int chosenSetIndex,
    Set<Integer> usedScores,
    Map<String, Integer> assigned,
    int pointsSpent,
    int pointsRemaining,
    long revision,
    ContributionLedger ledger,
    ContractEventLog events
) {

    /** The only format this build writes. */
    public static final int FORMAT_VERSION = 1;

    private static final String HEADER = "GMRULES-SESSION";

    public SessionDocument {
        contractVersion = Objects.requireNonNullElse(contractVersion, ContractVersion.CURRENT);
        rules = Objects.requireNonNull(rules, "A session document needs a rules revision.");
        generationType = Objects.toString(generationType, "").trim();
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalArgumentException(
                "Unsupported session format " + formatVersion + "."
            );
        }
        if (generationType.isEmpty()) {
            throw new IllegalArgumentException("A session document needs a generation type.");
        }
        List<List<Integer>> safeSets = new ArrayList<>();
        for (List<Integer> set : Objects.requireNonNullElse(sets, List.<List<Integer>>of())) {
            safeSets.add(List.copyOf(Objects.requireNonNullElse(set, List.of())));
        }
        sets = List.copyOf(safeSets);
        usedScores = Set.copyOf(Objects.requireNonNullElse(usedScores, Set.of()));
        assigned = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(
            Objects.requireNonNullElse(assigned, Map.of())));
        ledger = Objects.requireNonNullElse(ledger, ContributionLedger.EMPTY);
        events = Objects.requireNonNullElse(events, ContractEventLog.EMPTY);
        if (revision < 0 || pointsSpent < 0 || pointsRemaining < 0) {
            throw new IllegalArgumentException("Session counters cannot be negative.");
        }
        if (chosenSetIndex < -1 || chosenSetIndex >= sets.size()) {
            throw new IllegalArgumentException("Chosen set index is out of range.");
        }
    }

    /** Writes the document as text. */
    public String toText() {
        StringBuilder text = new StringBuilder();
        text.append(HEADER).append(' ').append(formatVersion).append('\n');
        text.append("contract|").append(contractVersion.describe()).append('\n');
        text.append("game|").append(rules.gameId()).append('|')
            .append(rules.gameVersion()).append('|')
            .append(rules.gameName()).append('\n');
        text.append("mode|").append(generationType).append('\n');
        text.append("sets|").append(sets.size()).append('\n');
        for (List<Integer> set : sets) {
            text.append("set|").append(join(set)).append('\n');
        }
        text.append("chosen|").append(chosenSetIndex).append('\n');
        text.append("used|").append(join(new ArrayList<>(usedScores))).append('\n');
        text.append("points|").append(pointsSpent).append('|')
            .append(pointsRemaining).append('\n');
        for (Map.Entry<String, Integer> entry : assigned.entrySet()) {
            text.append("assign|").append(entry.getKey()).append('|')
                .append(entry.getValue()).append('\n');
        }
        for (Contribution contribution : ledger.contributions()) {
            text.append("ledger|").append(contribution.id()).append('|')
                .append(contribution.targetId()).append('|')
                .append(contribution.kind().name()).append('|')
                .append(contribution.sourceDecisionId()).append('|')
                .append(contribution.sourceOptionId()).append('|')
                .append(contribution.amount()).append('|')
                .append(join(new ArrayList<>(contribution.dependsOn()))).append('|')
                .append(contribution.revision()).append('\n');
        }
        for (ContractEvent event : events.events()) {
            text.append("event|").append(event.sequence()).append('|')
                .append(event.revision()).append('|')
                .append(event.kind().name()).append('|')
                .append(event.code()).append('|')
                .append(event.subjectId()).append('|')
                .append(event.message()).append('\n');
        }
        return text.toString();
    }

    /** Reads a document written by {@link #toText()}. */
    public static SessionDocument fromText(String text) {
        String body = Objects.toString(text, "");
        String[] lines = body.split("\n");
        if (lines.length == 0 || !lines[0].startsWith(HEADER + " ")) {
            throw new IllegalArgumentException("Not a GMRules session document.");
        }
        int format;
        try {
            format = Integer.parseInt(lines[0].substring(HEADER.length() + 1).trim());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Session format is not a number.", error);
        }
        ContractVersion contract = null;
        RulesRevision rules = null;
        String mode = "";
        List<List<Integer>> sets = new ArrayList<>();
        int setCount = -1;
        int chosen = -1;
        Set<Integer> used = new LinkedHashSet<>();
        Map<String, Integer> assigned = new LinkedHashMap<>();
        int pointsSpent = 0;
        int pointsRemaining = 0;
        List<Contribution> contributions = new ArrayList<>();
        List<ContractEvent> events = new ArrayList<>();
        long revision = 0;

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
                case "used" -> used.addAll(parseIntList(parts.length > 1 ? parts[1] : ""));
                case "points" -> {
                    requireParts(parts, 3, "points");
                    pointsSpent = parseInt(parts[1], "points");
                    pointsRemaining = parseInt(parts[2], "points");
                }
                case "assign" -> {
                    requireParts(parts, 3, "assign");
                    assigned.put(parts[1].trim(), parseInt(parts[2], "assign"));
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
                    revision = Math.max(revision, Long.parseLong(parts[8].trim()));
                }
                case "event" -> {
                    requireParts(parts, 7, "event");
                    events.add(new ContractEvent(
                        Long.parseLong(parts[1].trim()),
                        Long.parseLong(parts[2].trim()),
                        ContractEvent.Kind.valueOf(parts[3].trim()),
                        parts[4],
                        parts[5],
                        parts[6]
                    ));
                    revision = Math.max(revision, Long.parseLong(parts[2].trim()));
                }
                default -> throw new IllegalArgumentException(
                    "Unknown session line: " + parts[0]
                );
            }
        }
        if (rules == null) {
            throw new IllegalArgumentException("The session has no Game identity.");
        }
        if (setCount >= 0 && setCount != sets.size()) {
            throw new IllegalArgumentException(
                "The session declares " + setCount + " sets and holds " + sets.size() + "."
            );
        }
        return new SessionDocument(
            format,
            contract,
            rules,
            mode,
            sets,
            chosen,
            used,
            assigned,
            pointsSpent,
            pointsRemaining,
            revision,
            ContributionLedger.of(contributions),
            ContractEventLog.of(events)
        );
    }

    /** Builds a document from a live session's state. */
    public static SessionDocument of(
        ContractVersion contractVersion,
        RulesRevision rules,
        String generationType,
        List<List<Integer>> sets,
        int chosenSetIndex,
        Set<Integer> usedScores,
        Map<String, Integer> assigned,
        int pointsSpent,
        int pointsRemaining,
        long revision,
        ContributionLedger ledger,
        ContractEventLog events
    ) {
        return new SessionDocument(
            FORMAT_VERSION,
            contractVersion,
            rules,
            generationType,
            sets,
            chosenSetIndex,
            usedScores,
            assigned,
            pointsSpent,
            pointsRemaining,
            revision,
            ledger,
            events
        );
    }

    private static ContractVersion parseVersion(String[] parts) {
        requireParts(parts, 2, "contract");
        String[] numbers = parts[1].trim().split("\\.");
        if (numbers.length != 2) {
            throw new IllegalArgumentException("Contract version is not major.minor.");
        }
        return new ContractVersion(
            Integer.parseInt(numbers[0]),
            Integer.parseInt(numbers[1])
        );
    }

    private static void requireParts(String[] parts, int count, String kind) {
        if (parts.length < count) {
            throw new IllegalArgumentException("Session line '" + kind + "' is incomplete.");
        }
    }

    private static int parseInt(String value, String label) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Session " + label + " is not a number.", error);
        }
    }

    private static String join(List<Integer> values) {
        StringBuilder text = new StringBuilder();
        for (int value : values) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(value);
        }
        return text.toString();
    }

    private static String join(Iterable<String> values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(value);
        }
        return text.toString();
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

    /** True when this document can be opened by the running core. */
    public boolean isServable() {
        return ContractVersion.CURRENT.serves(contractVersion);
    }

    /** Human-readable refusal reason, or "" when the document can be opened. */
    public String refusalReason(com.gamemaker.gmrules.Game game) {
        if (!isServable()) {
            return "The session was written by contract " + contractVersion.describe()
                + " and this core serves " + ContractVersion.CURRENT.describe() + ".";
        }
        RulesRevision current = game.rulesRevision();
        if (!rules.matches(current)) {
            return "The session belongs to " + rules.describe()
                + " and the loaded Game is " + current.describe() + ".";
        }
        return "";
    }
}
