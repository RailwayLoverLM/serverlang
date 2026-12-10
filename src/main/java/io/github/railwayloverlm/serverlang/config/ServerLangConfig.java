package io.github.railwayloverlm.serverlang.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.railwayloverlm.serverlang.ServerLang;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** JSON configuration stored at {@code config/serverlang.json}. */
public final class ServerLangConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file;

    /** Language used for console output, e.g. {@code zh_cn}. */
    public String language = "zh_cn";

    /** Language used when the active language has no entry for a key. */
    public String fallbackLanguage = "en_us";

    /** Whether vanilla command feedback routed to the console is localized. */
    public boolean translateVanillaCommandFeedback = true;

    /** Log a warning once per key that has no translation in the active language. */
    public boolean logMissingKeys = false;

    /** Directory (relative to the game directory) scanned for additional language files. */
    public String externalLanguageDirectory = "config/serverlang/lang";

    public static ServerLangConfig load() {
        file = FabricLoader.getInstance().getConfigDir().resolve(ServerLang.MOD_ID + ".json");
        ServerLangConfig loaded = null;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                loaded = GSON.fromJson(reader, ServerLangConfig.class);
            } catch (Exception e) {
                ServerLang.LOGGER.warn("Failed to read {}, using defaults", file, e);
            }
        }
        ServerLangConfig result = loaded != null ? loaded : new ServerLangConfig();
        result.normalize();
        result.save();
        return result;
    }

    /** Fills in fields that were missing from an older config file. */
    private void normalize() {
        if (language == null || language.isBlank()) {
            language = "zh_cn";
        }
        if (fallbackLanguage == null || fallbackLanguage.isBlank()) {
            fallbackLanguage = "en_us";
        }
        if (externalLanguageDirectory == null) {
            externalLanguageDirectory = "config/serverlang/lang";
        }
    }

    public void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            ServerLang.LOGGER.warn("Failed to write {}", file, e);
        }
    }

    public Path externalLanguagePath() {
        return FabricLoader.getInstance().getGameDir().resolve(externalLanguageDirectory);
    }
}