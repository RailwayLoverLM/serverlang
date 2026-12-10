package io.github.railwayloverlm.serverlang;

import io.github.railwayloverlm.serverlang.command.ServerLangCommand;
import io.github.railwayloverlm.serverlang.config.ServerLangConfig;
import io.github.railwayloverlm.serverlang.lang.LanguageStore;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entry point of ServerLang.
 *
 * <p>ServerLang localizes what the dedicated server console prints. Vanilla command feedback is
 * captured at {@code MinecraftServer#sendMessage(Text)} and rendered through a translation table
 * that is bundled with the mod, extendable by other mods through {@link
 * io.github.railwayloverlm.serverlang.api.ServerLangApi}.
 */
public final class ServerLang implements ModInitializer {
    public static final String MOD_ID = "serverlang";
    public static final Logger LOGGER = LoggerFactory.getLogger("ServerLang");

    private static ServerLangConfig config = new ServerLangConfig();

    @Override
    public void onInitialize() {
        config = ServerLangConfig.load();
        LanguageStore.get().reload();
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> ServerLangCommand.register(dispatcher));
        LOGGER.info(
                "ServerLang loaded: console language = {} (fallback = {}, {} available)",
                config.language,
                config.fallbackLanguage,
                LanguageStore.get().languages().size());
    }

    /** The live configuration instance. Never {@code null} after mod initialization. */
    public static ServerLangConfig config() {
        return config;
    }
}