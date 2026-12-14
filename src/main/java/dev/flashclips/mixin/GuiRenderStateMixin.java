package dev.flashclips.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.flashclips.ScreenClips;
//? if >=26.1 {
import net.minecraft.client.renderer.state.gui.GuiRenderState;
//?} else {
/*import net.minecraft.client.gui.render.state.GuiRenderState;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Consumer;

@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
    /** Flags while an excluded layer is being walked, so GuiRendererMixin knows which draw calls to skip. */
    //? if >=26.1 {
    @WrapOperation(method = "traverse(Ljava/util/function/Consumer;Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;traverse(Lnet/minecraft/client/renderer/state/gui/GuiRenderState$Node;Ljava/util/function/Consumer;)V"))
    //?} else {
    /*@WrapOperation(method = "traverse(Ljava/util/function/Consumer;Lnet/minecraft/client/gui/render/state/GuiRenderState$TraverseRange;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/state/GuiRenderState;traverse(Lnet/minecraft/client/gui/render/state/GuiRenderState$Node;Ljava/util/function/Consumer;)V"))
    *///?}
    private void flashclips$markExcluded(GuiRenderState self, GuiRenderState.Node node,
                                         Consumer<GuiRenderState.Node> consumer, Operation<Void> original) {
        if (ScreenClips.excludedLayers.isEmpty() || !ScreenClips.excludedLayers.contains(node)) {
            original.call(self, node, consumer);
            return;
        }
        ScreenClips.traversingExcluded = true;
        try {
            original.call(self, node, consumer);
        } finally {
            ScreenClips.traversingExcluded = false;
        }
    }

    @Inject(method = "nextStratum", at = @At("TAIL"))
    private void flashclips$nextStratum(CallbackInfo ci) {
        if (ScreenClips.isExcluding()) {
            List<GuiRenderState.Node> strata = ((GuiRenderState) (Object) this).strata;
            ScreenClips.excludedLayers.add(strata.get(strata.size() - 1));
        }
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void flashclips$reset(CallbackInfo ci) {
        GuiRenderState self = (GuiRenderState) (Object) this;
        ScreenClips.onGuiReset(self::nextStratum);
    }
}
