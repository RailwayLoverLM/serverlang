package io.github.railwayloverlm.serverlang.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.github.railwayloverlm.serverlang.ServerLang;
import io.github.railwayloverlm.serverlang.lang.LanguageStore;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code /serverlang} — inspect and switch the console language. */
public final class ServerLangCommand {
    private static final SuggestionProvider<ServerCommandSource> LANGUAGE_SUGGESTIONS =
            (context, builder) -> CommandSource.suggestMatching(LanguageStore.get().languages(), builder);

    private ServerLangCommand() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("serverlang")
                .requires(source -> source.hasPermissionLevel(2))
                .executes(ServerLangCommand::status)
                .then(CommandManager.literal("status").executes(ServerLangCommand::status))
                .then(CommandManager.literal("list").executes(ServerLangCommand::list))
                .then(CommandManager.literal("missing").executes(ServerLangCommand::missing))
                .then(CommandManager.literal("reload").executes(ServerLangCommand::reload))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("language", StringArgumentType.word())
                                .suggests(LANGUAGE_SUGGESTIONS)
                                .executes(ServerLangCommand::set)));
        dispatcher.register(root);
    }

    private static void reply(ServerCommandSource source, String key, Object... args) {
        source.sendFeedback(() -> Text.translatable(key, args), false);
    }

    private static int status(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        LanguageStore store = LanguageStore.get();
        String language = ServerLang.config().language;
        reply(
                source,
                "serverlang.command.status",
                language,
                store.size(language),
                ServerLang.config().fallbackLanguage,
                store.languages().size());
        return 1;
    }

    private static int list(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        List<String> languages = LanguageStore.get().languages();
        reply(source, "serverlang.command.list", String.join(", ", languages));
        return 1;
    }

    private static int set(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        String requested = StringArgumentType.getString(context, "language");
        LanguageStore store = LanguageStore.get();
        if (!store.isKnownLanguage(requested)) {
            source.sendError(Text.translatable("serverlang.command.unknown_language", requested));
            return 0;
        }
        String canonical = store.canonical(requested);
        ServerLang.config().language = canonical;
        ServerLang.config().save();
        reply(source, "serverlang.command.set", canonical, store.size(canonical));
        return 1;
    }

    private static int reload(CommandContext<ServerCommandSource> context) {
        LanguageStore.get().reload();
        reply(source(context), "serverlang.command.reload", LanguageStore.get().languages().size());
        return 1;
    }

    private static int missing(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        Set<String> missing = LanguageStore.get().missingKeys();
        if (missing.isEmpty()) {
            reply(source, "serverlang.command.missing.none");
            return 1;
        }
        List<String> sorted = new ArrayList<>(missing);
        sorted.sort(String::compareTo);
        String sample = String.join(", ", sorted.subList(0, Math.min(10, sorted.size())));
        reply(source, "serverlang.command.missing.some", sorted.size(), sample);
        return 1;
    }

    private static ServerCommandSource source(CommandContext<ServerCommandSource> context) {
        return context.getSource();
    }
}