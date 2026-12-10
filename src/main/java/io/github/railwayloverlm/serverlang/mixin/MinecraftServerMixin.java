package io.github.railwayloverlm.serverlang.mixin;

import io.github.railwayloverlm.serverlang.ServerLang;
import io.github.railwayloverlm.serverlang.config.ServerLangConfig;
import io.github.railwayloverlm.serverlang.lang.MessageResolver;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Localizes everything the console prints through the command output chain.
 *
 * <p>Vanilla implements {@code MinecraftServer#sendMessage(Text)} as {@code
 * LOGGER.info(text.getString())}, and the console command source routes every feedback and error
 * message through it. Rendering the component ourselves first keeps the log line format identical
 * (same logger, same layout) while replacing the text.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Shadow @Final private static Logger LOGGER;

    @Inject(method = "sendMessage(Lnet/minecraft/text/Text;)V", at = @At("HEAD"), cancellable = true)
    private void serverlang$localizeConsoleOutput(Text message, CallbackInfo ci) {
        ServerLangConfig config = ServerLang.config();
        if (config == null || !config.translateVanillaCommandFeedback || message == null) {
            return;
        }
        String resolved;
        try {
            resolved = MessageResolver.resolve(message, config.language);
        } catch (Throwable throwable) {
            // Never break command execution because a translation failed.
            ServerLang.LOGGER.warn("Failed to localize console output, keeping original text", throwable);
            return;
        }
        if (resolved.isEmpty()) {
            return;
        }
        LOGGER.info(resolved);
        ci.cancel();
    }
}