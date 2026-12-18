package com.futureold.client.menu;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.4's cursors (GuiGraphicsExtractor.requestCursor, Window.selectCursor): what the screen drew this frame asks for
 * a cursor (AbstractWidget.handleCursor: a pointing hand over an active widget, not-allowed over an inactive one), and
 * at the frame's end the window shows it, or the default one when nothing asked. The system cursors are SDL's, which
 * lwjgl3ify's window has (as its Mouse.setNativeCursor: SDLMouse, on its main thread through MainThreadExec); without
 * lwjgl3ify (LWJGL 2 has no system cursors) the cursor stays the default one.
 */
public final class Cursors26 {

    /** SDL_SystemCursor: SDL_SYSTEM_CURSOR_DEFAULT, NOT_ALLOWED, POINTER (CursorTypes.ARROW, NOT_ALLOWED, POINTING_HAND). */
    public static final int DEFAULT = 0, NOT_ALLOWED = 10, POINTER = 11;

    private static int requested = DEFAULT, current = DEFAULT;
    private static final long[] CURSORS = new long[16];
    private static Method create, set, onMain;
    private static boolean failed;

    /** handleCursor: a widget under the mouse asks for the pointing hand when active, else not-allowed. */
    public static void widget(boolean hovered, boolean active) {
        if (hovered) {
            requested = active ? POINTER : NOT_ALLOWED;
        }
    }

    public static void request(int cursor) {
        requested = cursor;
    }

    /** The frame's end: the cursor asked for, or the default one. */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        int cursor = requested;
        requested = DEFAULT;
        if (cursor != current && !failed) {
            current = cursor;
            select(cursor);
        }
    }

    private static void select(int cursor) {
        try {
            if (create == null) {
                Class<?> mouse = Class.forName("org.lwjgl.sdl.SDLMouse");
                create = mouse.getMethod("SDL_CreateSystemCursor", int.class);
                set = mouse.getMethod("SDL_SetCursor", long.class);
                onMain = Class.forName("me.eigenraven.lwjgl3ify.client.MainThreadExec")
                    .getMethod("runOnMainThread", BooleanSupplier.class);
            }
            if (CURSORS[cursor] == 0L) {
                CURSORS[cursor] = (Long) create.invoke(null, cursor);
            }
            long handle = CURSORS[cursor];
            if (handle == 0L) {
                return;
            }
            onMain.invoke(null, (BooleanSupplier) () -> {
                try {
                    return (Boolean) set.invoke(null, handle);
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            });
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            failed = true;
        }
    }
}
