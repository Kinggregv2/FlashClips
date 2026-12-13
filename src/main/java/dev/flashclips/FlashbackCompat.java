package dev.flashclips;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Flashback is optional. When it is installed, nothing is recorded while a replay is open or exporting. */
final class FlashbackCompat {
    private static final MethodHandle IN_REPLAY, EXPORTING;

    static {
        MethodHandle replay = null, exporting = null;
        if (FabricLoader.getInstance().isModLoaded("flashback")) {
            try {
                Class<?> fb = Class.forName("com.moulberry.flashback.Flashback");
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                replay = l.findStatic(fb, "isInReplay", MethodType.methodType(boolean.class));
                exporting = l.findStatic(fb, "isExporting", MethodType.methodType(boolean.class));
            } catch (Throwable t) {
                FlashClips.LOGGER.warn("Couldn't hook into Flashback; replays may get recorded", t);
            }
        }
        IN_REPLAY = replay;
        EXPORTING = exporting;
    }

    private FlashbackCompat() {}

    static boolean isInReplay() {
        return call(IN_REPLAY);
    }

    static boolean isExporting() {
        return call(EXPORTING);
    }

    private static boolean call(MethodHandle h) {
        if (h == null) return false;
        try {
            return (boolean) h.invokeExact();
        } catch (Throwable t) {
            return false;
        }
    }
}
