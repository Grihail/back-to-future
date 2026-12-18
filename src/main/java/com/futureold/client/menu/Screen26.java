package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;

/**
 * What 26.4's screens share, over a 1.7.10 screen whose buttons (and their ids and actions) stay 1.7.10's, made
 * Button26 at 26.4's places by the screen's own Screen26: the keyboard's focus between the screen's elements (Tab and
 * the arrows through Navigation26, in the order of 26.4's children(); Enter and Space press a focused button; Escape
 * closes), a focused element's own keys first (a slider, a text box, a list), the focus taken by a clicked button, the
 * first element focused when the screen opens after keyboard input (Screen.setInitialFocus), and the buttons'
 * tooltips (WidgetTooltipHolder: over the mouse, or under the focused button from the keyboard) after the buttons.
 */
public abstract class Screen26 {

    protected final Minecraft mc = Minecraft.getMinecraft();
    protected final GuiScreen screen;
    protected List<GuiButton> buttons = new ArrayList<>();
    protected int width, height;
    /** The focused element: a button, the screen's own element, or null. */
    protected Object focus;
    /** A tooltip the screen's own elements set while drawing (text, rect or null, and whether by keyboard). */
    private String pendingTooltip;
    private int[] pendingRect;
    private boolean pendingKeyboard;

    protected Screen26(GuiScreen screen) {
        this.screen = screen;
    }

    protected FontRenderer font() {
        return this.mc.fontRenderer;
    }

    /** The elements that can take the focus, in 26.4's order. */
    protected abstract List<Object> order();

    /** Draws what is under the buttons (the background, texts, the screen's own elements). */
    public abstract void draw(int mouseX, int mouseY);

    /** Escape: the screen before (onClose). */
    protected abstract void onEscape();

    protected int[] rect(Object o) {
        GuiButton b = (GuiButton) o;
        return new int[] { b.xPosition, b.yPosition, b.width, b.height };
    }

    protected boolean can(Object o) {
        GuiButton b = (GuiButton) o;
        return b.visible && b.enabled;
    }

    /** The focused element's own keys; true when taken. */
    protected boolean keyFocused(char typed, int keyCode) {
        if (this.focus instanceof Slider26) {
            return ((Slider26) this.focus).key(keyCode);
        }
        return false;
    }

    /** The focus moved (by the keyboard when byKeyboard, by an arrow when byArrow). */
    protected void setFocus(Object f, boolean byArrow) {
        this.focus = f;
        for (GuiButton b : this.buttons) {
            if (b instanceof Button26) {
                ((Button26) b).focused = b == f;
            }
            if (b instanceof Slider26) {
                ((Slider26) b).setFocused(b == f, byArrow);
            }
        }
    }

    /** Screen.setInitialFocus: the first element, when the keyboard came last. */
    protected void initFocus() {
        this.setFocus(null, false);
        if (Menu26.keyboard) {
            List<Object> order = this.order();
            int i = Navigation26.tab(this.can(order), -1, false);
            if (i >= 0) {
                this.setFocus(order.get(i), false);
            }
        }
    }

    protected boolean shift() {
        return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
    }

    protected boolean control() {
        return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
    }

    protected static int direction(int keyCode) {
        return keyCode == Keyboard.KEY_UP ? Navigation26.UP
            : keyCode == Keyboard.KEY_DOWN ? Navigation26.DOWN
                : keyCode == Keyboard.KEY_LEFT ? Navigation26.LEFT
                    : keyCode == Keyboard.KEY_RIGHT ? Navigation26.RIGHT : -1;
    }

    /**
     * keyPressed: Escape closes; the focused element's keys; Enter and Space press a focused button; Tab and the
     * arrows move the focus. Returns true when the key was taken (1.7.10's keyTyped then does nothing).
     */
    public boolean key(char typed, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.onEscape();
            return true;
        }
        if (this.keyFocused(typed, keyCode)) {
            return true;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_SPACE) {
            if (this.focus instanceof GuiButton) {
                GuiButton b = (GuiButton) this.focus;
                if (b.enabled && b.visible) {
                    this.press(b);
                }
                return true;
            }
            return false;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            Menu26.keyboard = true;
            this.tab(this.shift());
            return true;
        }
        int dir = direction(keyCode);
        if (dir < 0) {
            return false;
        }
        Menu26.keyboard = true;
        this.arrow(dir);
        return true;
    }

    protected void tab(boolean back) {
        List<Object> order = this.order();
        int next = Navigation26.tab(this.can(order), order.indexOf(this.focus), back);
        this.setFocus(next < 0 ? null : order.get(next), false);
    }

    protected void arrow(int dir) {
        List<Object> order = this.order();
        List<int[]> rects = new ArrayList<>();
        for (Object o : order) {
            rects.add(this.rect(o));
        }
        int next = Navigation26.arrow(rects, this.can(order), order.indexOf(this.focus), dir, this.width, this.height);
        if (next >= 0) {
            this.setFocus(order.get(next), true);
        }
    }

    protected boolean[] can(List<Object> order) {
        boolean[] can = new boolean[order.size()];
        for (int i = 0; i < can.length; i++) {
            can[i] = this.can(order.get(i));
        }
        return can;
    }

    /**
     * A click: the mouse came last; a button under it takes the focus (1.7.10 presses it). Returns true when the
     * screen's own element took the click (1.7.10's buttons then do not see it).
     */
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        if (button == 0) {
            for (GuiButton b : this.buttons) {
                if ((b instanceof Button26 || b instanceof Slider26) && b.enabled
                    && b.visible
                    && x >= b.xPosition
                    && y >= b.yPosition
                    && x < b.xPosition + b.width
                    && y < b.yPosition + b.height) {
                    this.setFocus(b, false);
                    return false;
                }
            }
        }
        return false;
    }

    public void mouseReleased(int button) {}

    public void mouseDragged(int x, int y) {}

    public void mouseScrolled(int x, int y, int wheel) {}

    public void tick() {}

    /** removed */
    public void close() {}

    protected void press(GuiButton b) {
        ((Screen26Host) this.screen).futureold$press(b);
    }

    /** A tooltip of the screen's own element for this frame (rect null: beside the mouse). */
    protected void setTooltip(String text, int[] rect, boolean byKeyboard) {
        this.pendingTooltip = text;
        this.pendingRect = rect;
        this.pendingKeyboard = byKeyboard;
    }

    /** After the buttons: the tooltip of the button under the mouse or focused from the keyboard, or the pending one. */
    public void drawAfter(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        String text = this.pendingTooltip;
        int[] rect = this.pendingRect;
        boolean byKeyboard = this.pendingKeyboard;
        for (GuiButton b : this.buttons) {
            if (!(b instanceof Button26) || !b.visible || ((Button26) b).tooltip == null) {
                continue;
            }
            Button26 n = (Button26) b;
            boolean hovered = n.isMouseOver(mouseX, mouseY);
            if (hovered || Menu26.keyboard && n.focused) {
                text = n.tooltip;
                rect = this.rect(n);
                byKeyboard = !hovered;
            }
        }
        if (text != null) {
            Menu26.tooltip(this.font(), text, mouseX, mouseY, this.width, this.height, rect, byKeyboard);
        }
        this.pendingTooltip = null;
    }

    /** A white label at x, y (StringWidget). */
    protected void label(String s, int x, int y) {
        Menu26.text(this.font(), s, x, y, 0xFFFFFF, 1.0F);
    }

    /** A title centered across the screen at y. */
    protected void title(String s, int y) {
        Menu26.text(this.font(), s, (this.width - this.font().getStringWidth(s)) / 2, y, 0xFFFFFF, 1.0F);
    }
}
