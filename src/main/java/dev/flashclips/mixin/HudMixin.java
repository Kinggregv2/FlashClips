package dev.flashclips.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.flashclips.ScreenClips;
import net.minecraft.client.DeltaTracker;
//? if >=26.2 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
//?} else if >=26.1 {
/*import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
/*import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Puts the chat into its own GUI layer (stratum), so the screen recorder can draw
 * a copy of the frame with every layer except chat.
 */
//? if >=26.2 {
@Mixin(Hud.class)
//?} else {
/*@Mixin(Gui.class)
*///?}
public abstract class HudMixin {
    //? if >=26.4 {
    /*@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void flashclips$isolateChat(Hud hud, GuiGraphicsExtractor graphics, Operation<Void> original) {
        if (!ScreenClips.isRecording()) {
            original.call(hud, graphics);
            return;
        }
        graphics.nextStratum();
        ScreenClips.chatStratum = graphics.guiRenderState.strata.size() - 1;
        try {
            original.call(hud, graphics);
        } finally {
            graphics.nextStratum();
        }
    }
    *///?} else if >=26.2 {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
    private void flashclips$isolateChat(Hud hud, GuiGraphicsExtractor graphics, DeltaTracker delta, Operation<Void> original) {
        if (!ScreenClips.isRecording()) {
            original.call(hud, graphics, delta);
            return;
        }
        graphics.nextStratum();
        ScreenClips.chatStratum = graphics.guiRenderState.strata.size() - 1;
        try {
            original.call(hud, graphics, delta);
        } finally {
            graphics.nextStratum();
        }
    }
    //?} else if >=26.1 {
    /*@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
    private void flashclips$isolateChat(Gui gui, GuiGraphicsExtractor graphics, DeltaTracker delta, Operation<Void> original) {
        if (!ScreenClips.isRecording()) {
            original.call(gui, graphics, delta);
            return;
        }
        graphics.nextStratum();
        ScreenClips.chatStratum = graphics.guiRenderState.strata.size() - 1;
        try {
            original.call(gui, graphics, delta);
        } finally {
            graphics.nextStratum();
        }
    }
    *///?} else {
    /*@WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderChat(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void flashclips$isolateChat(Gui gui, GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        if (!ScreenClips.isRecording()) {
            original.call(gui, graphics, delta);
            return;
        }
        graphics.nextStratum();
        ScreenClips.chatStratum = graphics.guiRenderState.strata.size() - 1;
        try {
            original.call(gui, graphics, delta);
        } finally {
            graphics.nextStratum();
        }
    }
    *///?}
}
