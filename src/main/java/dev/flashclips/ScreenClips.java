package dev.flashclips;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.3 {
import com.mojang.renderpearl.api.GpuFormat;
//?}
import net.minecraft.client.Minecraft;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;

/**
 * Rolling screen recording for montage clips.
 *
 * Render thread: every frame (capped at screenFps) the world image is copied into a capture target, the GUI is
 * drawn into it again without the excluded HUD layers (see GuiRendererMixin), and the result is read back
 * asynchronously (FrameReader). Frames go to ScreenEncoder, which keeps the
 * last few seconds as compressed H.264 in memory.
 *
 * Main thread: a totem pop or kill schedules a save covering [event - before, event + after].
 * Events close together are merged into one video.
 */
public final class ScreenClips {
    // HUD filtering state (render thread), see GuiFrameMixin, HudFilterMixin and GuiRenderStateMixin
    /** GUI layers (strata) that are left out of the recording. */
    public static final java.util.Set<Object> excludedLayers =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** True while the GUI renderer walks an excluded layer. */
    public static boolean traversingExcluded = false;
    private static Runnable lastResetNextLayer;
    private static Runnable nextLayer;
    private static int excludeDepth;
    private static int allowDepth;
    private static boolean excluding;

    private static TextureTarget captureTarget;
    private static FrameReader queue;
    private static long nextFrameNanos;
    private static boolean disabledAfterError;

    private static Pending pending;

    private static final class Pending {
        long startMs;
        long endMs;
        final LinkedHashSet<String> labels = new LinkedHashSet<>();
        final java.util.List<ScreenEncoder.ClipEvent> events = new java.util.ArrayList<>();
        final LocalDateTime time = LocalDateTime.now();
    }

    private ScreenClips() {}

    public static void init() {
        // nothing to set up eagerly; the encoder starts with the first captured frame
    }

    public static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    /** Whether frames should be captured right now. */
    public static boolean isRecording() {
        if (disabledAfterError || ScreenEncoder.failed || !FlashClips.CONFIG.screenBufferEnabled) return false;
        Minecraft mc = Minecraft.getInstance();
        return FlashClips.isInWorld() && mc.level != null && mc.player != null
                && !FlashbackCompat.isInReplay() && !FlashbackCompat.isExporting();
    }

    // ---------------------------------------------------------------- events (main thread)

    public static void onEvent(String label) {
        if (!isRecording()) return;
        ClipConfig cfg = FlashClips.CONFIG;
        long now = nowMs();
        long before = (long) (cfg.screenSecondsBefore * 1000);
        long after = (long) (cfg.screenSecondsAfter * 1000);
        long max = (long) (cfg.screenMaxClipSeconds * 1000);

        if (pending != null && now - before <= pending.endMs) {
            pending.endMs = Math.max(pending.endMs, Math.min(now + after, pending.startMs + max));
            pending.labels.add(label);
            pending.events.add(new ScreenEncoder.ClipEvent(label, now));
            return;
        }
        pending = new Pending();
        pending.startMs = now - before;
        pending.endMs = now + after;
        pending.labels.add(label);
        pending.events.add(new ScreenEncoder.ClipEvent(label, now));
    }

    /** Clip key: save the last screenKeySeconds right away. */
    public static void saveNow(String label) {
        if (!isRecording()) return;
        ClipConfig cfg = FlashClips.CONFIG;
        long now = nowMs();
        long length = (long) (Math.max(1, cfg.screenKeySeconds) * 1000);
        ScreenEncoder.requestSave(now - length, now, label, LocalDateTime.now(),
                java.util.List.of(new ScreenEncoder.ClipEvent(label, now)));
    }

    public static void tick() {
        if (pending != null && nowMs() >= pending.endMs) {
            Pending p = pending;
            pending = null;
            ScreenEncoder.requestSave(p.startMs, p.endMs, String.join("+", p.labels), p.time, p.events);
        }
    }

    // ---------------------------------------------------------------- HUD filtering (render thread)
    //
    // While the GUI of a frame is built, everything is left out of the recording by default (chat, titles,
    // action bar, scoreboard, boss bars, effects, tab list, toasts, F3, subtitles, and anything other mods
    // or servers draw on the HUD). Only the vanilla hotbar, health, armor, hunger, air, mount health,
    // XP/locator bar, held item name, crosshair, camera overlays (pumpkin, vignette, portal...) and open
    // screens other than chat are kept. Every switch starts a new GUI layer, and excluded layers are
    // skipped when the GUI is drawn again into the capture target.

    /** The GUI render state was reset for a new frame. */
    public static void onGuiReset(Runnable nextLayerOfThisState) {
        excludedLayers.clear();
        traversingExcluded = false;
        lastResetNextLayer = nextLayerOfThisState;
        nextLayer = null;
        excludeDepth = 0;
        allowDepth = 0;
        excluding = false;
    }

    /** Start of the GUI of a frame (right after the render state reset). */
    public static void beginGuiFrame() {
        if (lastResetNextLayer == null || !isRecording()) return;
        nextLayer = lastResetNextLayer;
        excludeDepth = 1;
        refresh();
    }

    /** End of the GUI of a frame. */
    public static void endGuiFrame() {
        if (nextLayer == null) return;
        excludeDepth = 0;
        allowDepth = 0;
        refresh();
        nextLayer = null;
    }

    /** Start of something that is kept in the recording (hotbar, health, crosshair, a screen...). */
    public static void beginAllowed() {
        if (nextLayer == null) return;
        allowDepth++;
        refresh();
    }

    public static void endAllowed() {
        if (nextLayer == null || allowDepth == 0) return;
        allowDepth--;
        refresh();
    }

    /** Whether what is drawn right now is left out of the recording. */
    public static boolean isExcluding() {
        return excluding;
    }

    private static void refresh() {
        boolean now = excludeDepth > 0 && allowDepth == 0;
        if (now == excluding) return;
        excluding = now;
        nextLayer.run(); // the new layer is marked excluded (or not) by GuiRenderStateMixin
    }

    // ---------------------------------------------------------------- capture (render thread)

    /** Called before the GUI is drawn. Returns true if this frame is captured. */
    public static boolean beginFrame(RenderTarget main) {
        if (!isRecording() || main == null) {
            releaseIfIdle();
            return false;
        }
        long now = System.nanoTime();
        long interval = 1_000_000_000L / Math.max(1, FlashClips.CONFIG.screenFps);
        if (now < nextFrameNanos) return false;
        nextFrameNanos = Math.max(nextFrameNanos + interval, now - interval);

        try {
            int w = main.width, h = main.height;
            if (captureTarget == null) {
                //? if >=26.3 {
                GpuFormat depth = main.getDepthTexture() != null ? main.getDepthTexture().getFormat() : null;
                captureTarget = new TextureTarget("clips_capture", w, h, main.getColorTexture().getFormat(), depth);
                //?} else if >=26.2 {
                /*captureTarget = new TextureTarget("clips_capture", w, h, main.getDepthTexture() != null,
                        main.getColorTexture().getFormat());
                *///?} else {
                /*captureTarget = new TextureTarget("clips_capture", w, h, main.getDepthTexture() != null);
                *///?}
            } else if (captureTarget.width != w || captureTarget.height != h) {
                captureTarget.resize(w, h);
            }
            //? if >=26.3 {
            captureTarget.copyColorFrom(main);
            //?} else {
            /*RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(),
                    captureTarget.getColorTexture(), 0, 0, 0, 0, 0, w, h);
            *///?}
            if (captureTarget.getDepthTexture() != null) {
                RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(captureTarget.getDepthTexture(), 1.0);
            }
            return true;
        } catch (Throwable t) {
            FlashClips.LOGGER.error("Screen recorder failed to prepare a frame; disabling it", t);
            disabledAfterError = true;
            return false;
        }
    }

    public static RenderTarget captureTarget() {
        return captureTarget;
    }

    /** Called after the GUI is drawn: start reading the captured frame back, and hand finished frames to the encoder. */
    public static void endFrame() {
        try {
            int srcW = captureTarget.width, srcH = captureTarget.height;
            int outW, outH;
            int wantH = FlashClips.CONFIG.screenHeight;
            if (wantH > 0 && wantH < srcH) {
                outH = wantH;
                outW = (int) Math.round(srcW * (double) wantH / srcH);
            } else {
                outW = srcW;
                outH = srcH;
            }
            outW = Math.max(2, outW & ~1);
            outH = Math.max(2, outH & ~1);

            if (queue == null || !queue.matches(srcW, srcH)) {
                if (queue != null) {
                    drain();
                    queue.close();
                }
                queue = new FrameReader(srcW, srcH);
            }

            drain();
            queue.start(captureTarget.getColorTexture(), nowMs(), outW, outH); // skipped if the GPU is behind
        } catch (Throwable t) {
            FlashClips.LOGGER.error("Screen recorder failed to capture a frame; disabling it", t);
            disabledAfterError = true;
        }
    }

    private static void drain() {
        queue.collect(ScreenEncoder::submit);
    }

    private static void releaseIfIdle() {
        if (queue != null && !Minecraft.getInstance().isSameThread()) return;
        if (queue != null) {
            try {
                drain();
                if (queue.pendingCount() == 0) {
                    queue.close();
                    queue = null;
                }
            } catch (Throwable t) {
                queue = null;
            }
        }
        if (queue == null && captureTarget != null) {
            captureTarget.destroyBuffers();
            captureTarget = null;
        }
    }
}
