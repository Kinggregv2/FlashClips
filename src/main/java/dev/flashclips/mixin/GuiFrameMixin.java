package dev.flashclips.mixin;

import dev.flashclips.ScreenClips;
//? if >=26.2 {
import net.minecraft.client.gui.Gui;
//?} else {
/*import net.minecraft.client.renderer.GameRenderer;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks the span in which the GUI of a frame is built. Inside it, everything is left out of the
 * recording unless HudFilterMixin or ScreenMixin says it is kept.
 */
//? if >=26.2 {
@Mixin(Gui.class)
//?} else {
/*@Mixin(GameRenderer.class)
*///?}
public abstract class GuiFrameMixin {
    //? if >=26.2 {
    private static final String METHOD = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V";
    private static final String STATE = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;";
    //?} else if >=26.1 {
    /*private static final String METHOD = "extractGui";
    private static final String STATE = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;";
    *///?} else {
    /*private static final String METHOD = "render(Lnet/minecraft/client/DeltaTracker;Z)V";
    private static final String STATE = "Lnet/minecraft/client/gui/render/state/GuiRenderState;";
    *///?}

    @Inject(method = METHOD, at = @At(value = "INVOKE", target = STATE + "reset()V", shift = At.Shift.AFTER))
    private void flashclips$beginGui(CallbackInfo ci) {
        ScreenClips.beginGuiFrame();
    }

    @Inject(method = METHOD, at = @At("RETURN"))
    private void flashclips$endGui(CallbackInfo ci) {
        ScreenClips.endGuiFrame();
    }
}
