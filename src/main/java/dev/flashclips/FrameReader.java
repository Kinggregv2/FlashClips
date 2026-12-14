package dev.flashclips;

import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.3 {
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
//?} else {
/*import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.textures.GpuTexture;
*///?}
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;

/**
 * Reads frames back from the GPU without stalling: each frame is copied into one of a few buffers, and is
 * picked up a frame or two later once the copy has finished. Render thread only.
 */
final class FrameReader implements AutoCloseable {
    private static final int MAX_IN_FLIGHT = 4;

    private final int width, height;
    private final long bytes;
    private final ArrayDeque<GpuBuffer> free = new ArrayDeque<>();
    private final ArrayDeque<InFlight> inFlight = new ArrayDeque<>();
    private int created;

    private static final class InFlight {
        final GpuBuffer buffer;
        final long ms;
        final int outW, outH;
        volatile boolean done;

        InFlight(GpuBuffer buffer, long ms, int outW, int outH) {
            this.buffer = buffer;
            this.ms = ms;
            this.outW = outW;
            this.outH = outH;
        }
    }

    FrameReader(int width, int height) {
        this.width = width;
        this.height = height;
        this.bytes = (long) width * height * 4;
    }

    boolean matches(int w, int h) {
        return w == width && h == height;
    }

    int pendingCount() {
        return inFlight.size();
    }

    /** Starts copying the texture (RGBA8, width x height). Returns false if all buffers are busy. */
    boolean start(GpuTexture texture, long ms, int outW, int outH) {
        //? if >=26.2 {
        int pixelBytes = texture.getFormat().blockSize();
        //?} else {
        /*int pixelBytes = texture.getFormat().pixelSize();
        *///?}
        if (pixelBytes != 4) {
            throw new IllegalStateException("Unsupported screen format " + texture.getFormat());
        }
        GpuBuffer buf = free.poll();
        if (buf == null) {
            if (created >= MAX_IN_FLIGHT) return false;
            buf = RenderSystem.getDevice().createBuffer(() -> "clips_readback",
                    GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, bytes);
            created++;
        }
        InFlight f = new InFlight(buf, ms, outW, outH);
        inFlight.add(f);
        //? if >=26.4 {
        /*RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buf, 0, 0);
        RenderSystem.queueFencedTask(() -> f.done = true);
        *///?} else {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buf, 0, () -> f.done = true, 0);
        //?}
        return true;
    }

    /** Hands every finished frame, in order, to the consumer. */
    void collect(java.util.function.BiConsumer<CapturedFrame, Long> out) {
        InFlight f;
        while ((f = inFlight.peek()) != null && f.done) {
            inFlight.poll();
            long mem = MemoryUtil.nmemAlloc(bytes);
            if (mem == 0) throw new OutOfMemoryError("screen frame");
            //? if >=26.2 {
            try (GpuBufferSlice.MappedView view = f.buffer.map(true, false)) {
            //?} else {
            /*try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(f.buffer, true, false)) {
            *///?}
                ByteBuffer data = view.data();
                MemoryUtil.memCopy(MemoryUtil.memAddress(data), mem, bytes);
            } catch (Throwable t) {
                MemoryUtil.nmemFree(mem);
                throw t;
            }
            free.add(f.buffer);
            out.accept(new CapturedFrame(width, height, f.outW, f.outH, mem, bytes), f.ms);
        }
    }

    @Override
    public void close() {
        for (InFlight f : inFlight) f.buffer.close();
        for (GpuBuffer b : free) b.close();
        inFlight.clear();
        free.clear();
    }
}
