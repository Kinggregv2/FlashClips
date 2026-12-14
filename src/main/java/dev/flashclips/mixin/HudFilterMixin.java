package dev.flashclips.mixin;

import dev.flashclips.ScreenClips;
//? if >=26.2 {
import net.minecraft.client.gui.Hud;
//?} else {
/*import net.minecraft.client.gui.Gui;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla HUD parts that stay in the recording: hotbar, health, armor, hunger, air, mount health,
 * XP/locator bar and level, held item name, crosshair, camera overlays and the sleep fade.
 *
 * The hooks sit inside the vanilla methods, so HUD elements that other mods attach around them
 * (Fabric's HUD element registry wraps the calls) stay outside and are left out.
 */
//? if >=26.2 {
@Mixin(Hud.class)
//?} else {
/*@Mixin(Gui.class)
*///?}
public abstract class HudFilterMixin {
    //? if >=26.2 {
    private static final String P = "extract";
    private static final String BAR = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;";
    private static final String BAR_FG = BAR + "extractRenderState";
    //?} else if >=26.1 {
    /*private static final String P = "extract";
    private static final String BAR = "Lnet/minecraft/client/gui/contextualbar/ContextualBarRenderer;";
    private static final String BAR_FG = BAR + "extractRenderState";
    *///?} else {
    /*private static final String P = "render";
    private static final String BAR = "Lnet/minecraft/client/gui/contextualbar/ContextualBarRenderer;";
    private static final String BAR_FG = BAR + "render";
    *///?}

    @Inject(method = {P + "CameraOverlays", P + "Crosshair", P + "ItemHotbar", P + "SelectedItemName",
            P + "Hearts", P + "AirBubbles", P + "Food", P + "VehicleHealth", P + "SleepOverlay"},
            at = @At("HEAD"))
    private void flashclips$keepHead(CallbackInfo ci) {
        ScreenClips.beginAllowed();
    }

    @Inject(method = {P + "CameraOverlays", P + "Crosshair", P + "ItemHotbar", P + "SelectedItemName",
            P + "Hearts", P + "AirBubbles", P + "Food", P + "VehicleHealth", P + "SleepOverlay"},
            at = @At("RETURN"))
    private void flashclips$keepReturn(CallbackInfo ci) {
        ScreenClips.endAllowed();
    }

    @Inject(method = P + "Armor", at = @At("HEAD"))
    private static void flashclips$keepArmorHead(CallbackInfo ci) {
        ScreenClips.beginAllowed();
    }

    @Inject(method = P + "Armor", at = @At("RETURN"))
    private static void flashclips$keepArmorReturn(CallbackInfo ci) {
        ScreenClips.endAllowed();
    }

    // XP bar / locator bar / jump bar and the XP level number
    @Inject(method = P + "HotbarAndDecorations", at = {
            @At(value = "INVOKE", target = BAR + P + "Background"),
            @At(value = "INVOKE", target = BAR + P + "ExperienceLevel"),
            @At(value = "INVOKE", target = BAR_FG)})
    private void flashclips$keepBarHead(CallbackInfo ci) {
        ScreenClips.beginAllowed();
    }

    @Inject(method = P + "HotbarAndDecorations", at = {
            @At(value = "INVOKE", target = BAR + P + "Background", shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = BAR + P + "ExperienceLevel", shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = BAR_FG, shift = At.Shift.AFTER)})
    private void flashclips$keepBarReturn(CallbackInfo ci) {
        ScreenClips.endAllowed();
    }
}
