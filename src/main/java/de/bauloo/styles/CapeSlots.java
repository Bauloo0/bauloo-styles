package de.bauloo.styles;

import net.minecraft.util.Identifier;

import java.util.function.Supplier;

/**
 * Which animated capes are in memory: the worn one and the one being tried on in the menu, never more.
 * A cape is only loaded for trying on when the mouse rests on it for a moment, so moving over all the
 * cards does not load every one of them. Render thread only.
 */
final class CapeSlots {

    private static final long REST_MS = 150;
    private static final long KEEP_TRIED_MS = 3000;

    private static String wornKey;
    private static AnimatedCape worn;
    private static String triedKey;
    private static AnimatedCape tried;
    private static long triedAt;
    private static String wantKey;
    private static long wantSince;

    private CapeSlots() {
    }

    /** The texture of the worn cape, or null while it loads. */
    static Identifier worn(String key, Supplier<AnimatedCape> make) {
        if (!key.equals(wornKey)) {
            dropWorn();
            if (key.equals(triedKey)) {
                // just picked in the menu: it is loaded already
                worn = tried;
                tried = null;
                triedKey = null;
            } else {
                worn = make.get();
            }
            wornKey = key;
        }
        return worn.current();
    }

    /** The texture of a cape under the mouse, or null while it waits or loads. */
    static Identifier tried(String key, Supplier<AnimatedCape> make) {
        if (key.equals(wornKey)) {
            return worn.current();
        }
        long now = System.currentTimeMillis();
        if (!key.equals(wantKey)) {
            wantKey = key;
            wantSince = now;
        }
        if (!key.equals(triedKey)) {
            if (now - wantSince < REST_MS) {
                return null;
            }
            dropTried();
            tried = make.get();
            triedKey = key;
        }
        triedAt = now;
        return tried.current();
    }

    /** Frees what is not needed any more; saved = the cape chosen in the menu. */
    static void tidy(String saved) {
        if (wornKey != null && !wornKey.equals(saved)) {
            dropWorn();
        }
        if (tried != null && System.currentTimeMillis() - triedAt > KEEP_TRIED_MS) {
            dropTried();
            wantKey = null;
        }
    }

    private static void dropWorn() {
        if (worn != null) {
            worn.release();
        }
        worn = null;
        wornKey = null;
    }

    private static void dropTried() {
        if (tried != null) {
            tried.release();
        }
        tried = null;
        triedKey = null;
    }
}
