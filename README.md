# ServerLang

[中文说明](README.zh-CN.md)

Server-side console localization for Minecraft **1.20.1 (Fabric)**.

Tell the server console to speak Chinese — or any other language — with one command. Vanilla command feedback, argument errors and the bundled console messages are printed in the selected language; anything without a translation keeps its original English text. Other mods can plug their own keys in through a small public API.

## Documentation

| Document | What it covers | When to read it |
| --- | --- | --- |
| [docs/STATUS.md](docs/STATUS.md) | Every chain split into artifact → transport → consumer, with a status per link and the list of things only a real client can verify | Before a test session, after changing a feature, or when you need to know how far a chain actually got |

## What it does

- Captures everything routed through the server command output chain (`MinecraftServer#sendMessage(Text)`), which is where `/help`, `/tp`, `/give`, `/execute`, argument errors and command errors all end up.
- Renders translatable components with a translation table layered as **API registrations → `config/serverlang/lang/*.json` → bundled language files**, then the fallback language, then the original text.
- Keeps the log line format untouched: the same logger and the same layout, only the text changes.
- Ships `en_us`, `zh_cn` and `zh_tw` with **580 vanilla command keys** (`commands.*`, `command.*`, `argument.*`, `parsing.*`, `chat.type.*`), i.e. effectively the complete vanilla command feedback set for 1.20.1.

## What it does not do

- It does not translate arbitrary log lines that a mod or library writes straight to `System.out`, `System.err` or SLF4J. Those calls never pass a translation key through the command output chain.
- It does not translate crash reports, exception stack traces or Netty/Fabric Loader output. Debug output stays as it is on purpose.
- It does not change what players see. `environment: "server"` means the mod is only loaded on a dedicated server; player clients keep their own language setting.

## Install

1. Minecraft 1.20.1, Fabric Loader 0.15+.
2. Drop `serverlang-<version>+mc1.20.1.jar` and Fabric API into `mods/`.
3. Start the server. The console switches to Chinese on first launch (`config/serverlang.json` → `"language": "zh_cn"`).

## Commands

All commands require permission level 2 (operator).

| Command | Description |
| --- | --- |
| `/serverlang` or `/serverlang status` | Show the active language, entry count and fallback |
| `/serverlang list` | List every available language |
| `/serverlang set <language>` | Switch the console language and save it to the config |
| `/serverlang reload` | Re-read bundled and external language files |
| `/serverlang missing` | Keys the console asked for but nothing could translate |

Example session:

```
> /serverlang set zh_cn
控制台语言已切换为 zh_cn（586 条）。
> /give Steve minecraft:diamond 3
已将3个钻石给予Steve
> /tp Notch 0 100 0
已将Notch传送至0.0, 100.0, 0.0
```

## Configuration

`config/serverlang.json` is created on first start:

```json
{
  "language": "zh_cn",
  "fallbackLanguage": "en_us",
  "translateVanillaCommandFeedback": true,
  "logMissingKeys": false,
  "externalLanguageDirectory": "config/serverlang/lang"
}
```

`translateVanillaCommandFeedback: false` disables the console rewrite entirely (useful when comparing with a vanilla run). `logMissingKeys: true` logs one line per key that fell back to English.

## Adding a language

Two ways, both hot-reloadable with `/serverlang reload`:

1. Drop `config/serverlang/lang/<code>.json` — a plain `{"key": "text"}` map. It overrides bundled entries for that language and adds a new language code to `/serverlang list`.
2. Bundle it in a fork of this repo: add `src/main/resources/assets/serverlang/lang/<code>.json` and list the code in `index.json`.

Placeholders follow Minecraft's own rules: `%s`, `%1$s`, `%2$s` and `%%`. A key missing in the selected language falls back to `fallbackLanguage`, then to the original English text.

## API for other mods

```java
import io.github.railwayloverlm.serverlang.api.ServerLangApi;

public void onInitialize() {
    ServerLangApi.register("mymod.command.done", "en_us", "Done: %s");
    ServerLangApi.register("mymod.command.done", "zh_cn", "完成：%s");
}
```

After that, any `Text.translatable("mymod.command.done", value)` that reaches the server console is printed in the console language — no call site has to change. Messages without a registered translation keep their original text, so a partial translation never breaks anything.

Other helpers:

```java
ServerLangApi.translate("mymod.command.done", "3 blocks");  // -> "完成：3 blocks" or null
ServerLangApi.resolve(text);                                // render a whole component tree
ServerLangApi.send(commandOutput, "mymod.command.done", 3); // send already localized
ServerLangApi.registerProvider(provider);                   // dynamic translations
ServerLangApi.languages();                                  // every selectable language
```

Mods that print through their own logger can still opt in by calling `ServerLangApi.send(...)` instead of `LOGGER.info(...)`.

## Version support

| Minecraft | Status |
| --- | --- |
| 1.20.1 | Primary target, built by CI on every push |
| 1.20.2 – 1.20.6 | Same source tree expected to compile, needs a rebuild against the matching mappings |
| 1.21+ | Not supported; the text component API was refactored, a separate branch is needed |

The mod is server-only (`environment: "server"`), so it never loads on a client.

## Build

```bash
./gradlew build
# output: build/libs/serverlang-<version>+mc1.20.1.jar
```

Requires JDK 17. GitHub Actions builds every push ([build.yml](.github/workflows/build.yml)).

## Credits and licensing

Code is MIT licensed. The bundled language files derive from Minecraft's official translations and are included for interoperability with the game they belong to; they are not covered by the MIT grant. See [NOTICE.md](NOTICE.md).

## Changelog

### Unreleased

- Added the seven `command.*` keys (`command.unknown.command`, `command.context.here`, `command.unknown.argument`, …) to all three language files: syntax errors such as `/tp` or `/gamerule foo` used to print the raw key on the console. The bundled set is now 580 vanilla keys per language.
- Ran a dedicated-server smoke test (Fabric Loader 0.15.11, Minecraft 1.20.1, fabric-api 0.92.2): command feedback, argument errors, `list`, `gamerule`, the external language file, the broken-file fallback and the `translateVanillaCommandFeedback` switch were all checked against real console output.
- Added `docs/STATUS.md`: per-chain status (artifact → transport → consumer) with evidence for each link, the client-only test checklist in P0/P1/P2, and an empty test record table.
- README gained a documentation index table; every future feature change has to update both the changelog and the status columns in `docs/STATUS.md`.

### 0.1.0 — first release

- Console rewrite mixin on `MinecraftServer#sendMessage(Text)`, keeping the vanilla logger and log layout.
- Layered language store: API registrations, external `config/serverlang/lang/*.json`, bundled resources, fallback language.
- `/serverlang` with `status`, `list`, `set`, `reload`, `missing`.
- JSON config with language, fallback, switch and missing-key logging options.
- Bundled `en_us`, `zh_cn`, `zh_tw`: 573 vanilla command keys each (`commands.*`, `argument.*`, `parsing.*`, `chat.type.*`) plus the mod's own command messages.
- Public API: `ServerLangApi.register`, `registerAll`, `registerProvider`, `translate`, `resolve`, `send`, `languages`.
- GitHub Actions build workflow.