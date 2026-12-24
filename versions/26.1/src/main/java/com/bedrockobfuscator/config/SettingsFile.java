package com.bedrockobfuscator.config;

import com.bedrockobfuscator.Reference;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Reads and writes the settings file without ever losing what a player set. */
final class SettingsFile {

    private static final Logger LOGGER = LoggerFactory.getLogger(Reference.MOD_ID);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SettingsFile() {
    }

    /**
     * The saved settings, or null when there are none. A file that makes no
     * sense is kept under another name, because the next save would replace it.
     */
    static JsonObject read(Path path) {
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            JsonElement el = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (el.isJsonObject()) {
                return el.getAsJsonObject();
            }
            LOGGER.warn("{} holds no settings", path);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("could not read {}: {}", path, e.toString());
        }
        Path aside = path.resolveSibling(path.getFileName() + ".broken-" + System.currentTimeMillis());
        try {
            Files.move(path, aside);
            LOGGER.warn("starting with the default settings, the old file is kept as {}", aside.getFileName());
        } catch (IOException e) {
            LOGGER.warn("could not set {} aside", path, e);
        }
        return null;
    }

    /** Writes next to the file and moves it over, so a crash halfway through leaves the old one. */
    static void write(Path path, JsonObject settings) {
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temp, GSON.toJson(settings), StandardCharsets.UTF_8);
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("could not save the settings to {}", path, e);
        }
    }
}
