package dev.flashclips.mixin;

import dev.flashclips.ScreenClips;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Open screens (inventory, chests...) stay in the recording, except the chat screen. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    //? if >=26.1 {
    private static final String METHOD = "extractRenderStateWithTooltipAndSubtitles";
    //?} else {
    /*private static final String METHOD = "renderWithTooltipAndSubtitles";
    *///?}

    @Inject(method = METHOD, at = @At("HEAD"))
    private void flashclips$keepHead(CallbackInfo ci) {
        if (!((Object) this instanceof ChatScreen)) ScreenClips.beginAllowed();
    }

    @Inject(method = METHOD, at = @At("RETURN"))
    private void flashclips$keepReturn(CallbackInfo ci) {
        if (!((Object) this instanceof ChatScreen)) ScreenClips.endAllowed();
    }
}
