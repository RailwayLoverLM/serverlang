package io.github.railwayloverlm.serverlang.api;

/**
 * Dynamic translation hook for mods that build their text at runtime.
 *
 * <p>Static tables cover almost every case — a mod can simply register its keys through {@link
 * ServerLangApi#register} and keep using {@code Text.translatable(...)}. A provider is only needed
 * when the text depends on state that is unknown when the key is registered.
 */
public interface TranslationProvider {
    /**
     * @param key translation key requested by the message being printed
     * @param language language code the console is currently using
     * @param args arguments supplied to {@link net.minecraft.text.TranslatableTextContent}
     * @return an already formatted string, or {@code null} to defer to the next provider
     */
    String translate(String key, String language, Object[] args);
}