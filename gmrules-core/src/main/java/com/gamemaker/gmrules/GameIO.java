/*
 FILE CONTRACT (Non-Null):
 - Do not introduce null fields or null checks in this file.
 - All instance fields are initialized (at declaration or in constructor) and remain non-null.
 - Represent "empty" with empty/sentinel objects (e.g., "", empty lists, EMPTY instances), not null.
 - If a value may be absent at an external boundary, normalize it immediately to a non-null value.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules;

import java.io.*;
import java.nio.file.*;
import java.util.Objects;

/**
 * Serializes and loads a Game object.
 *
 * <p>This class has one purpose: write a Game to a file and read it back. It does
 * no cleanup, no migration, and no compatibility check.</p>
 */
public class GameIO {

    // *** MEMBERS ***
    private static final String GAMES_DIRECTORY = "games";
    private static final String FILE_EXTENSION = ".gmrf";
    private static final long DEFAULT_MAX_STREAM_BYTES = 512L * 1024 * 1024;
    private static final long DEFAULT_MAX_REFS = 2_000_000L;
    private static final long DEFAULT_MAX_DEPTH = 200;
    private static final long DEFAULT_MAX_ARRAY_LENGTH = 5_000_000L;
    private static final String LIMIT_BYTES_PROPERTY = "gmrules.serial.maxBytes";
    private static final String LIMIT_REFS_PROPERTY = "gmrules.serial.maxRefs";
    private static final String LIMIT_DEPTH_PROPERTY = "gmrules.serial.maxDepth";
    private static final String LIMIT_ARRAY_PROPERTY = "gmrules.serial.maxArray";
    private static final String[] ALLOWED_CLASS_PREFIXES = {
        "com.gamemaker.gmrules.",
        "java.lang.",
        "java.util.",
        "java.time.",
        "java.math.",
        "java.io."
    };

    // *** CONSTRUCTORS ***
    public GameIO() {
        try {
            createGamesDirectory();
        } catch (IOException e) {
            System.err.println("Failed to create games directory: " + e.getMessage());
        }
    }

    // *** METHODS ***
    /**
     * Writes a Game object to file.
     * Filename generated from Game.name: spaces->underscores, apostrophes removed.
     * Returns false if the file already exists (use writeGameSilent to overwrite).
     */
    public boolean writeGame(Game game) throws IOException {
        String filename = generateFilename(game.getName());
        Path mainFile = Paths.get(GAMES_DIRECTORY, filename);

        if (Files.exists(mainFile)) {
            return false;
        }

        Path tempFile = Paths.get(GAMES_DIRECTORY, filename + ".tmp");
        game.updateLastModified();

        try (ObjectOutputStream oos = new ObjectOutputStream(
                new FileOutputStream(tempFile.toFile()))) {
            oos.writeObject(game);
        }

        Files.move(tempFile, mainFile, StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    /**
     * Writes a Game object to file and overwrites any existing file.
     * Used for background autosaves.
     */
    public boolean writeGameSilent(Game game) throws IOException {
        String filename = generateFilename(game.getName());
        Path mainFile = Paths.get(GAMES_DIRECTORY, filename);
        Path tempFile = Paths.get(GAMES_DIRECTORY, filename + ".tmp");

        game.updateLastModified();

        try (ObjectOutputStream oos = new ObjectOutputStream(
                new FileOutputStream(tempFile.toFile()))) {
            oos.writeObject(game);
        }

        Files.move(tempFile, mainFile, StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    private String generateFilename(String gameName) {
        return gameName
            .replaceAll("'", "")
            .replaceAll(" ", "_") + FILE_EXTENSION;
    }

    private void createGamesDirectory() throws IOException {
        Path gamesPath = Paths.get(GAMES_DIRECTORY);
        if (!Files.exists(gamesPath)) {
            Files.createDirectories(gamesPath);
        }
    }

    /** Reads a Game object from a file. */
    public Game readGame(Path path) throws IOException, ClassNotFoundException {
        Path safePath = Objects.requireNonNullElseGet(path, () -> Paths.get(""));
        if (!Files.exists(safePath)) {
            throw new FileNotFoundException("Game file not found: " + safePath);
        }
        try (ObjectInputStream ois = new ObjectInputStream(
                new FileInputStream(safePath.toFile()))) {
            ois.setObjectInputFilter(buildInputFilter());
            Object obj = ois.readObject();
            if (!(obj instanceof Game)) {
                throw new IOException("File does not contain a Game object: " + safePath.getFileName());
            }
            return (Game) obj;
        }
    }

    public Game loadGame(Path path) throws IOException, ClassNotFoundException {
        return readGame(path);
    }

    private ObjectInputFilter buildInputFilter() {
        long maxBytes = resolveLongLimit(LIMIT_BYTES_PROPERTY, DEFAULT_MAX_STREAM_BYTES);
        long maxRefs = resolveLongLimit(LIMIT_REFS_PROPERTY, DEFAULT_MAX_REFS);
        long maxDepth = resolveLongLimit(LIMIT_DEPTH_PROPERTY, DEFAULT_MAX_DEPTH);
        long maxArray = resolveLongLimit(LIMIT_ARRAY_PROPERTY, DEFAULT_MAX_ARRAY_LENGTH);

        return info -> {
            if (info.streamBytes() > 0 && info.streamBytes() > maxBytes) {
                return ObjectInputFilter.Status.REJECTED;
            }
            if (info.references() > 0 && info.references() > maxRefs) {
                return ObjectInputFilter.Status.REJECTED;
            }
            if (info.depth() > 0 && info.depth() > maxDepth) {
                return ObjectInputFilter.Status.REJECTED;
            }
            if (info.arrayLength() >= 0 && info.arrayLength() > maxArray) {
                return ObjectInputFilter.Status.REJECTED;
            }

            Class<?> serialClass = info.serialClass();
            if (serialClass == null) {
                return ObjectInputFilter.Status.UNDECIDED;
            }
            while (serialClass.isArray()) {
                serialClass = serialClass.getComponentType();
            }
            if (serialClass.isPrimitive()) {
                return ObjectInputFilter.Status.ALLOWED;
            }
            String className = serialClass.getName();
            for (String prefix : ALLOWED_CLASS_PREFIXES) {
                if (className.startsWith(prefix)) {
                    return ObjectInputFilter.Status.ALLOWED;
                }
            }
            return ObjectInputFilter.Status.REJECTED;
        };
    }

    private long resolveLongLimit(String propertyName, long defaultValue) {
        String raw = System.getProperty(propertyName);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }
}
