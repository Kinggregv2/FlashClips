package dev.flashclips.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
//? if >=26.3 {
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//?} else {
/*import com.mojang.blaze3d.buffers.GpuBufferSlice;
*///?}
//? if >=26.4 {
/*import com.mojang.blaze3d.pipeline.RenderPipeline;
*///?} else if >=26.3 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else {
/*import com.mojang.blaze3d.pipeline.RenderPipeline;
*///?}
//? if <26.2 {
/*import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
*///?}
import dev.flashclips.ScreenClips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
//? if >=26.1 {
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
//?} else {
/*import net.minecraft.client.gui.render.state.GuiElementRenderState;
*///?}
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;
import java.util.List;
import java.util.function.Supplier;

/**
 * Draws the GUI a second time into the screen recorder's capture target, skipping the draw
 * calls that belong to excluded layers (chat, titles, scoreboard, mod overlays...; see ScreenClips).
 * What you see on screen is unchanged.
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow @Final private List<?> draws;
    @Shadow private RenderPipeline previousPipeline;

    @Unique private boolean flashclips$lastExcluded;
    @Unique private final BitSet flashclips$excludedDraws = new BitSet();
    @Unique private boolean flashclips$capturing;

    @Inject(method = "prepare", at = @At("HEAD"))
    private void flashclips$prepareHead(CallbackInfo ci) {
        this.flashclips$lastExcluded = false;
        this.flashclips$excludedDraws.clear();
    }

    @Inject(method = "addElementToMesh", at = @At("HEAD"))
    private void flashclips$splitExcluded(GuiElementRenderState element, CallbackInfo ci) {
        boolean excluded = ScreenClips.traversingExcluded;
        if (excluded != this.flashclips$lastExcluded) {
            // Force a fresh draw call so excluded elements never share a draw with kept ones.
            this.previousPipeline = null;
            this.flashclips$lastExcluded = excluded;
        }
    }

    @Inject(method = "addElementToMesh", at = @At("RETURN"))
    private void flashclips$markExcluded(GuiElementRenderState element, CallbackInfo ci) {
        if (ScreenClips.traversingExcluded && !this.draws.isEmpty()) {
            this.flashclips$excludedDraws.set(this.draws.size() - 1);
        }
    }

    @Inject(method = "draw", at = @At("HEAD"))
    private void flashclips$drawHead(CallbackInfo ci) {
        //? if >=26.2 {
        this.flashclips$capturing = ScreenClips.beginFrame(Minecraft.getInstance().gameRenderer.mainRenderTarget());
        //?} else {
        /*this.flashclips$capturing = ScreenClips.beginFrame(Minecraft.getInstance().getMainRenderTarget());
        *///?}
    }

    //? if >=26.3 {
    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;II)V"))
    //?} else if >=26.2 {
    /*@WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;II)V"))
    *///?}
    //? if >=26.2 {
    private void flashclips$alsoDrawToCapture(GuiRenderer self, Supplier<String> label, RenderTarget target,
                                              GpuBufferSlice transform, int from, int to, Operation<Void> original) {
        original.call(self, label, target, transform, from, to);
        flashclips$drawToCapture(from, to, (capture, a, b) -> original.call(self, label, capture, transform, a, b));
    }
    //?} else {
    /*@WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$IndexType;II)V"))
    private void flashclips$alsoDrawToCapture(GuiRenderer self, Supplier<String> label, RenderTarget target,
                                              GpuBufferSlice fog, GpuBufferSlice transform, GpuBuffer indices,
                                              VertexFormat.IndexType indexType, int from, int to,
                                              Operation<Void> original) {
        original.call(self, label, target, fog, transform, indices, indexType, from, to);
        flashclips$drawToCapture(from, to,
                (capture, a, b) -> original.call(self, label, capture, fog, transform, indices, indexType, a, b));
    }
    *///?}

    @Unique
    private interface RangeDraw {
        void draw(RenderTarget target, int from, int to);
    }

    /** Draws the range again into the capture target, leaving out the excluded draw calls. */
    @Unique
    private void flashclips$drawToCapture(int from, int to, RangeDraw draw) {
        if (!this.flashclips$capturing) return;
        RenderTarget capture = ScreenClips.captureTarget();
        if (capture == null) return;

        BitSet excluded = this.flashclips$excludedDraws;
        int start = from;
        while (start < to) {
            start = excluded.nextClearBit(start);
            if (start >= to) break;
            int end = Math.min(to, excluded.nextSetBit(start) < 0 ? to : excluded.nextSetBit(start));
            draw.draw(capture, start, end);
            start = end;
        }
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void flashclips$drawReturn(CallbackInfo ci) {
        if (this.flashclips$capturing) {
            this.flashclips$capturing = false;
            ScreenClips.endFrame();
        }
    }
}
