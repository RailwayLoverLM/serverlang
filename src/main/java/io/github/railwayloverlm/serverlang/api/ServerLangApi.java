package io.github.railwayloverlm.serverlang.api;

import io.github.railwayloverlm.serverlang.ServerLang;
import io.github.railwayloverlm.serverlang.lang.LanguageStore;
import io.github.railwayloverlm.serverlang.lang.MessageResolver;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Map;

/**
 * Stable entry point for other mods.
 *
 * <p>Typical integration is a single call during mod initialization:
 *
 * <pre>{@code
 * ServerLangApi.register("mymod.command.done", "en_us", "Done: %s");
 * ServerLangApi.register("mymod.command.done", "zh_cn", "完成：%s");
 * }</pre>
 *
 * <p>After that, any {@code Text.translatable("mymod.command.done", value)} that reaches the server
 * console is printed in the console language. No call site has to change, and a message without a
 * translation keeps its original text.
 */
public final class ServerLangApi {
    /** API contract version; bumped when a source-incompatible change happens. */
    public static final String API_VERSION = "0.1";

    private ServerLangApi() {}

    /** Registers one translation. Later registrations win over bundled and external files. */
    public static void register(String key, String language, String pattern) {
        LanguageStore.get().register(language, key, pattern);
    }

    /** Registers a whole language table at once. */
    public static void registerAll(String language, Map<String, String> entries) {
        LanguageStore.get().registerAll(language, entries);
    }

    /** Adds a dynamic provider consulted when no static entry exists. */
    public static void registerProvider(TranslationProvider provider) {
        LanguageStore.get().registerProvider(provider);
    }

    /** Language the console currently uses. */
    public static String currentLanguage() {
        return ServerLang.config().language;
    }

    /** Every language code the server can switch to. */
    public static List<String> languages() {
        return LanguageStore.get().languages();
    }

    public static boolean hasTranslation(String language, String key) {
        return LanguageStore.get().pattern(language, key) != null;
    }

    /** Renders a key in the console language, or {@code null} when nothing knows it. */
    public static String translate(String key, Object... args) {
        return translate(currentLanguage(), key, args);
    }

    /** Renders a key in a specific language, or {@code null} when nothing knows it. */
    public static String translate(String language, String key, Object... args) {
        String pattern = LanguageStore.get().pattern(language, key);
        if (pattern == null) {
            return null;
        }
        return MessageResolver.format(pattern, args, language);
    }

    /** Renders an arbitrary component tree in the console language. */
    public static String resolve(Text text) {
        return MessageResolver.resolve(text);
    }

    /**
     * Sends a message to a command output (the console, a command block, a player) already rendered
     * in the console language, falling back to the original text when nothing knows the key.
     */
    public static void send(CommandOutput output, String key, Object... args) {
        if (output == null) {
            return;
        }
        String rendered = translate(key, args);
        output.sendMessage(rendered != null ? Text.literal(rendered) : Text.translatable(key, args));
    }

    /** Sends an already built component, rendered in the console language. */
    public static void send(CommandOutput output, Text text) {
        if (output == null || text == null) {
            return;
        }
        output.sendMessage(Text.literal(resolve(text)));
    }
}