package io.github.railwayloverlm.serverlang.lang;

import io.github.railwayloverlm.serverlang.ServerLang;
import net.minecraft.text.LiteralTextContent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextContent;
import net.minecraft.text.TranslatableTextContent;

import java.util.Optional;

/**
 * Turns a {@link Text} component tree into a plain string in the requested language.
 *
 * <p>Translatable contents are resolved against {@link LanguageStore}; everything else is rendered
 * literally. Vanilla's own server-side resolution is only used when nothing at all is known about a
 * key, so a missing translation degrades to the original text instead of a raw key.
 */
public final class MessageResolver {
    private static final int MAX_DEPTH = 32;

    private MessageResolver() {}

    public static String resolve(Text text) {
        return resolve(text, ServerLang.config().language);
    }

    public static String resolve(Text text, String language) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        append(text, language, out, 0);
        return out.toString();
    }

    private static void append(Text text, String language, StringBuilder out, int depth) {
        if (text == null) {
            return;
        }
        if (depth > MAX_DEPTH) {
            out.append(text.getString());
            return;
        }

        TextContent content = text.getContent();
        if (content instanceof TranslatableTextContent translatable) {
            out.append(resolveTranslatable(translatable, language));
        } else if (content instanceof LiteralTextContent literal) {
            out.append(literal.string());
        } else {
            content.visit(
                    (style, string) -> {
                        out.append(string);
                        return Optional.empty();
                    },
                    Style.EMPTY);
        }

        for (Text sibling : text.getSiblings()) {
            append(sibling, language, out, depth + 1);
        }
    }

    private static String resolveTranslatable(TranslatableTextContent content, String language) {
        String key = content.getKey();
        Object[] args = content.getArgs();

        String pattern = LanguageStore.get().pattern(language, key);
        if (pattern == null) {
            pattern = LanguageStore.get().providerTranslate(key, language, args);
        }
        if (pattern != null) {
            return format(pattern, args, language);
        }

        // Nothing knows this key: keep vanilla behaviour instead of inventing text.
        LanguageStore.get().noteMissing(key);
        if (ServerLang.config().logMissingKeys) {
            ServerLang.LOGGER.info("No translation for key '{}' in {} (keeping original text)", key, language);
        }
        String fallback = content.getFallback();
        if (fallback != null) {
            return format(fallback, args, language);
        }
        return format(key, new Object[0], language);
    }

    /**
     * Formats a translation pattern. Only {@code %s}, {@code %N$s} and {@code %%} are used by
     * Minecraft's language files, so the formatter stays deliberately small instead of relying on
     * {@link String#format} (which would break on mismatched argument types).
     */
    public static String format(String pattern, Object[] args, String language) {
        if (pattern == null) {
            return "";
        }
        if (args == null || args.length == 0) {
            return pattern.replace("%%", "%");
        }
        StringBuilder out = new StringBuilder(pattern.length() + 32);
        int next = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c != '%' || i + 1 >= pattern.length()) {
                out.append(c);
                continue;
            }
            char spec = pattern.charAt(i + 1);
            if (spec == '%') {
                out.append('%');
                i++;
                continue;
            }
            if (spec == 's') {
                out.append(next < args.length ? stringify(args[next], language) : "%s");
                next++;
                i++;
                continue;
            }
            // %N$s — positional argument
            int digitsEnd = i + 1;
            while (digitsEnd < pattern.length() && Character.isDigit(pattern.charAt(digitsEnd))) {
                digitsEnd++;
            }
            if (digitsEnd > i + 1
                    && digitsEnd + 1 < pattern.length()
                    && pattern.charAt(digitsEnd) == '$'
                    && pattern.charAt(digitsEnd + 1) == 's') {
                int index = Integer.parseInt(pattern.substring(i + 1, digitsEnd)) - 1;
                out.append(index >= 0 && index < args.length ? stringify(args[index], language) : "");
                i = digitsEnd + 1;
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    private static String stringify(Object arg, String language) {
        if (arg instanceof Text text) {
            return resolve(text, language);
        }
        return String.valueOf(arg);
    }
}