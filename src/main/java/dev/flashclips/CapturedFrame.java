package dev.flashclips;

import org.lwjgl.system.MemoryUtil;

/**
 * One frame read back from the GPU: tightly packed RGBA, bottom row first (as the GPU stores it).
 * outWidth/outHeight is the size it should be encoded at. Owns native memory until {@link #close()}.
 */
public final class CapturedFrame implements AutoCloseable {
    public final int width, height, outWidth, outHeight;
    public final long pixels;
    public final long size;
    private boolean closed;

    CapturedFrame(int width, int height, int outWidth, int outHeight, long pixels, long size) {
        this.width = width;
        this.height = height;
        this.outWidth = outWidth;
        this.outHeight = outHeight;
        this.pixels = pixels;
        this.size = size;
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        MemoryUtil.nmemFree(pixels);
    }
}
