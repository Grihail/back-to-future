package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import org.lwjgl.input.Keyboard;

/**
 * 26.4's TelemetryInfoScreen over 1.7.10's snooper settings (GuiSnooper, from the end of its initGui): a header of 81
 * with the title and the description in a block in its middle, a scroll area (AbstractTextAreaWidget: text_field
 * nine_slice, highlighted when focused, 4 inside, the scroll bar right of it) with 1.7.10's keys and values, and the
 * footer's row: 1.7.10's sending toggle on the place of 26.4's Show Data and Done. The buttons keep 1.7.10's ids, texts
 * and actions.
 */
public class Snooper26 extends Screen26 {

    private static final int HEADER = 81, FOOTER = 33, PADDING = 4, ROW = 10, SCROLL_RATE = 9;

    /** The scroll area, as an element of the focus. */
    private final Object area = new Object();
    private final String title;
    private final List<String> keys, values;
    private final List<String> description = new ArrayList<>();
    private GuiButton done;
    private int x, y, w, h;
    private double scroll;
    private boolean scrolling;
    private int dragY;

    public Snooper26(GuiScreen screen, String title, List<String> keys, List<String> values) {
        super(screen);
        this.title = title;
        this.keys = keys;
        this.values = values;
    }

    /**
     * initGui's end: 1.7.10's toggle (id 1) and Done (id 2) made 26.4's in the footer. Returns the new toggle, whose
     * text 1.7.10's actionPerformed updates.
     */
    @SuppressWarnings("unchecked")
    public GuiButton init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.x = 20;
        this.y = HEADER;
        this.w = width - 40;
        this.h = height - HEADER - FOOTER;
        this.description.clear();
        this.description.addAll(this.font().listFormattedStringToWidth(I18n.format("options.snooper.desc"), width - 16));
        GuiButton toggle = null;
        int rowY = height - 27;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.getClass() != GuiButton.class) {
                continue;
            }
            if (b.id == 1) {
                toggle = Button26.of(b, width / 2 - 154, rowY, 150);
                buttons.set(i, toggle);
            } else if (b.id == 2) {
                this.done = Button26.of(b, width / 2 + 4, rowY, 150);
                buttons.set(i, this.done);
            }
        }
        this.setScroll(this.scroll);
        this.initFocus();
        return toggle;
    }

    private int contentHeight() {
        return this.keys.size() * ROW + PADDING * 2;
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight() - this.h);
    }

    private void setScroll(double s) {
        this.scroll = Math.max(0.0D, Math.min(s, this.maxScroll()));
    }

    private int scrollerHeight() {
        return Math.max(32, Math.min((int) ((float) (this.h * this.h) / this.contentHeight()), Math.max(this.h - 8, 32)));
    }

    private boolean overArea(int mx, int my) {
        return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(this.area);
        for (GuiButton b : this.buttons) {
            if (b instanceof Button26) {
                order.add(b);
            }
        }
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        return o == this.area ? new int[] { this.x, this.y, this.w, this.h } : super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        return o == this.area || super.can(o);
    }

    /** AbstractScrollArea.keyPressed: up and down scroll the focused area while it can scroll. */
    @Override
    protected boolean keyFocused(char typed, int keyCode) {
        if (this.focus == this.area && this.maxScroll() > 0) {
            if (keyCode == Keyboard.KEY_UP) {
                this.setScroll(this.scroll - SCROLL_RATE);
                return true;
            }
            if (keyCode == Keyboard.KEY_DOWN) {
                this.setScroll(this.scroll + SCROLL_RATE);
                return true;
            }
        }
        return super.keyFocused(typed, keyCode);
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        int blockH = 9 + 4 + this.description.size() * 9;
        int ty = (HEADER - blockH) / 2;
        this.title(this.title, ty);
        ty += 9 + 4;
        for (String line : this.description) {
            Menu26.text(this.font(), line, (this.width - this.font().getStringWidth(line)) / 2, ty, 0xBABABA, 1.0F);
            ty += 9;
        }
        boolean focused = this.focus == this.area;
        Menu26.nineSlice(
            focused ? Menu26.TEXT_FIELD_HIGHLIGHTED : Menu26.TEXT_FIELD,
            200,
            20,
            1,
            this.x,
            this.y,
            this.w,
            this.h,
            1.0F);
        int innerLeft = this.x + PADDING;
        int valueWidth = this.w - PADDING * 2 - 220;
        Menu26.scissor(this.x + 1, this.y + 1, this.x + this.w - 1, this.y + this.h - 1);
        int rowY = this.y + PADDING - (int) this.scroll;
        for (int i = 0; i < this.keys.size(); i++, rowY += ROW) {
            if (rowY + ROW < this.y || rowY > this.y + this.h) {
                continue;
            }
            Menu26.text(this.font(), this.keys.get(i), innerLeft, rowY, 0xFFFFFF, 1.0F);
            if (valueWidth > 0 && i < this.values.size()) {
                Menu26.text(
                    this.font(),
                    Menu26.clip(this.font(), this.values.get(i), valueWidth),
                    innerLeft + 220,
                    rowY,
                    0xFFFFFF,
                    1.0F);
            }
        }
        Menu26.endScissor();
        if (this.maxScroll() > 0) {
            int sh = this.scrollerHeight();
            int sy = Math.max(this.y, (int) this.scroll * (this.h - sh) / this.maxScroll() + this.y);
            Menu26.scrollbar(this.x + this.w, this.y, this.h, sy, sh);
        }
    }

    /** A click in the area focuses it; on its scroll bar, starts dragging the scroller. */
    @Override
    public boolean mouseClicked(int mx, int my, int button) {
        int sx = this.x + this.w;
        if (button == 0 && this.maxScroll() > 0 && mx >= sx && mx < sx + 6 && my >= this.y && my < this.y + this.h) {
            Menu26.keyboard = false;
            this.scrolling = true;
            this.dragY = my;
            this.setFocus(this.area, false);
            return true;
        }
        if (button == 0 && this.overArea(mx, my)) {
            Menu26.keyboard = false;
            this.setFocus(this.area, false);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void mouseReleased(int button) {
        if (button == 0) {
            this.scrolling = false;
        }
    }

    /** AbstractScrollArea.mouseDragged: the scroller follows the mouse. */
    @Override
    public void mouseDragged(int mx, int my) {
        if (!this.scrolling) {
            return;
        }
        int dy = my - this.dragY;
        this.dragY = my;
        if (my < this.y) {
            this.setScroll(0.0D);
        } else if (my > this.y + this.h) {
            this.setScroll(this.maxScroll());
        } else {
            double scale = Math.max(1, this.maxScroll()) / (double) Math.max(1, this.h - this.scrollerHeight());
            this.setScroll(this.scroll + dy * scale);
        }
    }

    @Override
    public void mouseScrolled(int mx, int my, int wheel) {
        if (wheel != 0 && this.overArea(mx, my)) {
            this.setScroll(this.scroll - Integer.signum(wheel) * SCROLL_RATE);
        }
    }

    /** Escape: Done (1.7.10 saves the options and goes back). */
    @Override
    protected void onEscape() {
        if (this.done != null) {
            this.press(this.done);
        } else {
            this.mc.displayGuiScreen(null);
        }
    }
}
