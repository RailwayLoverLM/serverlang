package io.github.railwayloverlm.serverlang.lang;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.github.railwayloverlm.serverlang.ServerLang;
import io.github.railwayloverlm.serverlang.api.TranslationProvider;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Layered translation store.
 *
 * <p>Lookup order for a key: translations registered through the public API, then files dropped
 * into the external language directory, then the bundles shipped inside the jar. When none of them
 * knows the key the configured fallback language is tried, then registered {@link
 * TranslationProvider}s.
 */
public final class LanguageStore {
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<LinkedHashMap<String, String>>() {}.getType();
    private static final String RESOURCE_ROOT = "/assets/" + ServerLang.MOD_ID + "/lang/";
    private static final List<String> BUILTIN_FALLBACK = List.of("en_us", "zh_cn", "zh_tw");

    private static final LanguageStore INSTANCE = new LanguageStore();

    private final Map<String, Map<String, String>> bundled = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> external = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> registered = new ConcurrentHashMap<>();
    private final List<TranslationProvider> providers = new CopyOnWriteArrayList<>();
    private final Set<String> missingKeys = ConcurrentHashMap.newKeySet();

    private volatile List<String> languages = List.of();

    private LanguageStore() {}

    public static LanguageStore get() {
        return INSTANCE;
    }

    /** Reloads bundled and external language files. API registrations are preserved. */
    public synchronized void reload() {
        bundled.clear();
        external.clear();

        for (String code : readIndex()) {
            Map<String, String> entries = readResource(code);
            if (entries != null) {
                bundled.put(code, entries);
            }
        }

        loadExternal();

        Set<String> all = new TreeSet<>(bundled.keySet());
        all.addAll(external.keySet());
        all.addAll(registered.keySet());
        languages = Collections.unmodifiableList(new ArrayList<>(all));
        ServerLang.LOGGER.info("ServerLang loaded {} language(s): {}", languages.size(), languages);
    }

    private List<String> readIndex() {
        try (InputStream in = LanguageStore.class.getResourceAsStream(RESOURCE_ROOT + "index.json")) {
            if (in == null) {
                return BUILTIN_FALLBACK;
            }
            List<String> codes = GSON.fromJson(
                    new InputStreamReader(in, StandardCharsets.UTF_8),
                    new TypeToken<List<String>>() {}.getType());
            return codes == null || codes.isEmpty() ? BUILTIN_FALLBACK : codes;
        } catch (Exception e) {
            ServerLang.LOGGER.warn("Failed to read bundled language index, using built-in list", e);
            return BUILTIN_FALLBACK;
        }
    }

    private Map<String, String> readResource(String code) {
        try (InputStream in = LanguageStore.class.getResourceAsStream(RESOURCE_ROOT + code + ".json")) {
            if (in == null) {
                return null;
            }
            Map<String, String> map = GSON.fromJson(
                    new InputStreamReader(in, StandardCharsets.UTF_8), MAP_TYPE);
            return map == null ? null : new ConcurrentHashMap<>(map);
        } catch (Exception e) {
            ServerLang.LOGGER.warn("Failed to read bundled language {}", code, e);
            return null;
        }
    }

    private void loadExternal() {
        Path dir = ServerLang.config().externalLanguagePath();
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                String code = name.substring(0, name.length() - ".json".length());
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    Map<String, String> map = GSON.fromJson(reader, MAP_TYPE);
                    if (map != null) {
                        external.put(code, new ConcurrentHashMap<>(map));
                    }
                } catch (Exception e) {
                    ServerLang.LOGGER.warn("Failed to read external language file {}", path, e);
                }
            }
        } catch (Exception e) {
            ServerLang.LOGGER.warn("Failed to scan external language directory {}", dir, e);
        }
    }

    public List<String> languages() {
        return languages;
    }

    public boolean isKnownLanguage(String language) {
        if (language == null) {
            return false;
        }
        for (String code : languages) {
            if (code.equalsIgnoreCase(language)) {
                return true;
            }
        }
        return false;
    }

    /** Canonical spelling of a language code, or the lower-cased input when it is unknown. */
    public String canonical(String language) {
        if (language == null) {
            return ServerLang.config().language;
        }
        for (String code : languages) {
            if (code.equalsIgnoreCase(language)) {
                return code;
            }
        }
        return language.toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the raw pattern for {@code key} in {@code language}, or {@code null} when nothing
     * knows the key. The returned string is not formatted; see {@link MessageResolver#format}.
     */
    public String pattern(String language, String key) {
        String found = lookup(language, key);
        if (found != null) {
            return found;
        }
        String fallback = ServerLang.config().fallbackLanguage;
        if (fallback != null && !fallback.equals(language)) {
            found = lookup(fallback, key);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private String lookup(String language, String key) {
        if (language == null || key == null) {
            return null;
        }
        String fromApi = get(registered, language, key);
        if (fromApi != null) {
            return fromApi;
        }
        String fromExternal = get(external, language, key);
        if (fromExternal != null) {
            return fromExternal;
        }
        return get(bundled, language, key);
    }

    private static String get(Map<String, Map<String, String>> source, String language, String key) {
        Map<String, String> entries = source.get(language);
        if (entries == null) {
            return null;
        }
        return entries.get(key);
    }

    /** Consulted after the static tables missed; providers return already formatted text. */
    public String providerTranslate(String key, String language, Object[] args) {
        for (TranslationProvider provider : providers) {
            try {
                String value = provider.translate(key, language, args);
                if (value != null) {
                    return value;
                }
            } catch (Exception e) {
                ServerLang.LOGGER.warn("Translation provider threw on key {}", key, e);
            }
        }
        return null;
    }

    public void noteMissing(String key) {
        if (key != null) {
            missingKeys.add(key);
        }
    }

    public Set<String> missingKeys() {
        return Collections.unmodifiableSet(missingKeys);
    }

    public void clearMissingKeys() {
        missingKeys.clear();
    }

    public void register(String language, String key, String value) {
        if (language == null || key == null || value == null) {
            throw new IllegalArgumentException("language, key and value must not be null");
        }
        String code = canonical(language);
        registered.computeIfAbsent(code, k -> new ConcurrentHashMap<>()).put(key, value);
        if (!languages.contains(code)) {
            Set<String> all = new TreeSet<>(languages);
            all.add(code);
            languages = Collections.unmodifiableList(new ArrayList<>(all));
        }
    }

    public void registerAll(String language, Map<String, String> values) {
        if (values == null) {
            return;
        }
        values.forEach((key, value) -> register(language, key, value));
    }

    public void registerProvider(TranslationProvider provider) {
        if (provider != null) {
            providers.add(provider);
        }
    }

    /** Number of entries currently known for a language, counting all three layers. */
    public int size(String language) {
        return collect(language).size();
    }

    private Map<String, String> collect(String language) {
        Map<String, String> merged = new LinkedHashMap<>();
        Map<String, String> b = bundled.get(language);
        if (b != null) {
            merged.putAll(b);
        }
        Map<String, String> e = external.get(language);
        if (e != null) {
            merged.putAll(e);
        }
        Map<String, String> r = registered.get(language);
        if (r != null) {
            merged.putAll(r);
        }
        return merged;
    }
}