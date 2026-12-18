package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * 26.4's ObjectSelectionList (AbstractSelectionList, AbstractScrollArea): rows of one height, rowWidth wide in the
 * middle of the screen, the first 2 under the top; a row's content 2 inside it. The rows are drawn in the scissor
 * from top to bottom; the list's background (menu_list_background, scrolled with it) and the separators over its top
 * and bottom when asked for; the scroll bar (6 wide, 2 right of the rows past its own width) when the rows are higher
 * than the list. A selectable list outlines its selected row (white while it has the focus, grey without) and, after
 * the mouse, the row under it (grey); a click selects a row and a double click (or Enter and Space on the selected
 * row) chooses it; Up and Down move the selection and scroll to it. The wheel scrolls half a row a notch; the
 * scroller drags.
 */
public class SelectList26 {

    /** A row: draws its content (x, y, w, h: 2 inside the row). */
    public abstract static class Entry {

        protected abstract void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered);

        /** A click on the row (its content at x, y, w, h); true when taken (the row is then not selected). */
        protected boolean mouseClicked(SelectList26 list, int index, int x, int y, int w, int h, int mouseX,
            int mouseY, int button) {
            return false;
        }
    }

    public final List<Entry> entries = new ArrayList<>();
    public final int itemHeight, rowWidth;
    public int width, top, bottom;
    /** Its rows are selected (and outlined); the list background and the separators drawn. */
    public boolean selectable, background, separators;
    /** It has the keyboard's focus. */
    public boolean focused;
    /** A row chosen: a double click, or Enter or Space on the selected row. */
    public Consumer<Entry> onChoose;
    private Entry selected;
    private double scroll;
    private boolean scrolling;
    private int dragY;
    private Entry lastClicked;
    private long lastClick;

    public SelectList26(int itemHeight, int rowWidth) {
        this.itemHeight = itemHeight;
        this.rowWidth = rowWidth;
    }

    public void setBounds(int width, int top, int bottom) {
        this.width = width;
        this.top = top;
        this.bottom = bottom;
        this.setScroll(this.scroll);
    }

    public int rowLeft() {
        return this.width / 2 - this.rowWidth / 2;
    }

    public int rowTop(int index) {
        return this.top + 2 - (int) this.scroll + index * this.itemHeight;
    }

    /** AbstractSelectionList.scrollBarX: 2 past the scroll bar's width right of the rows. */
    public int scrollbarX() {
        return this.rowLeft() + this.rowWidth + 6 + 2;
    }

    private int contentHeight() {
        return this.entries.size() * this.itemHeight + 4;
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight() - (this.bottom - this.top));
    }

    public void setScroll(double s) {
        this.scroll = Math.max(0.0D, Math.min(s, this.maxScroll()));
    }

    public Entry getSelected() {
        return this.selected;
    }

    public void setSelected(Entry e) {
        this.selected = e;
    }

    /** The rows replaced: no selection, the scroll kept within them. */
    public void clear() {
        this.entries.clear();
        this.selected = null;
        this.lastClicked = null;
        this.setScroll(this.scroll);
    }

    /** centerScrollOn */
    public void centerOn(Entry e) {
        int i = this.entries.indexOf(e);
        if (i >= 0) {
            this.setScroll(i * this.itemHeight + this.itemHeight / 2 - (this.bottom - this.top) / 2);
        }
    }

    /** ensureVisible: the row into view. */
    public void ensureVisible(Entry e) {
        int i = this.entries.indexOf(e);
        if (i < 0) {
            return;
        }
        int rowTop = this.rowTop(i);
        int topDelta = rowTop - this.top - 2;
        if (topDelta < 0) {
            this.setScroll(this.scroll + topDelta);
        }
        int bottomDelta = this.bottom - rowTop - this.itemHeight - 2;
        if (bottomDelta < 0) {
            this.setScroll(this.scroll - bottomDelta);
        }
    }

    public boolean over(int x, int y) {
        return x >= 0 && x < this.width && y >= this.top && y < this.bottom;
    }

    /** getEntryAtPosition: the row under x, y, or null. */
    public Entry entryAt(int x, int y) {
        int left = this.rowLeft();
        if (!this.over(x, y) || x < left || x >= left + this.rowWidth) {
            return null;
        }
        int rel = y - this.top - 2 + (int) this.scroll;
        if (rel < 0) {
            return null;
        }
        int i = rel / this.itemHeight;
        return i < this.entries.size() ? this.entries.get(i) : null;
    }

    /** extractListBackground, the rows in the scissor (the selection under each), extractListSeparators, the bar. */
    public void draw(int mouseX, int mouseY) {
        int listH = this.bottom - this.top;
        if (this.background) {
            Menu26.blit(
                Menu26.listBackground(),
                0,
                this.top,
                this.width,
                this.bottom + (int) this.scroll,
                this.width,
                listH,
                32,
                32,
                1.0F);
        }
        Entry hovered = this.scrolling ? null : this.entryAt(mouseX, mouseY);
        int left = this.rowLeft();
        Menu26.clip(this.top, this.bottom);
        for (int i = 0; i < this.entries.size(); i++) {
            int y = this.rowTop(i);
            if (y + this.itemHeight < this.top || y > this.bottom) {
                continue;
            }
            Entry e = this.entries.get(i);
            if (this.selectable) {
                if (e == this.selected) {
                    this.selection(left, y, this.focused ? 0xFFFFFFFF : 0xFF808080);
                } else if (e == hovered && !Menu26.keyboard) {
                    this.selection(left, y, 0xFF808080);
                }
            }
            e.draw(this, i, left + 2, y + 2, this.rowWidth - 4, this.itemHeight - 4, mouseX, mouseY, e == hovered);
        }
        Menu26.unclip();
        if (this.separators) {
            Menu26.blit(Menu26.headerSeparator(), 0, this.top - 2, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
            Menu26.blit(Menu26.footerSeparator(), 0, this.bottom, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        }
        if (this.maxScroll() > 0) {
            int sh = this.scrollerHeight();
            int sy = Math.max(this.top, (int) this.scroll * (listH - sh) / this.maxScroll() + this.top);
            Menu26.scrollbar(this.scrollbarX(), this.top, listH, sy, sh);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** renderSelection: the row filled with the outline's color, black 1 inside it. */
    private void selection(int x, int y, int color) {
        Menu26.fill(x, y, x + this.rowWidth, y + this.itemHeight, color);
        Menu26.fill(x + 1, y + 1, x + this.rowWidth - 1, y + this.itemHeight - 1, 0xFF000000);
    }

    private int scrollerHeight() {
        int h = this.bottom - this.top;
        return Math.max(32, Math.min((int) ((float) (h * h) / this.contentHeight()), Math.max(h - 8, 32)));
    }

    /**
     * A click: the scroll bar starts dragging; a row takes it (its own content first), else it is selected, chosen
     * on a double click (250 ms, the same row). True when taken (the screen then focuses the list).
     */
    public boolean mouseClicked(int x, int y, int button) {
        int sx = this.scrollbarX();
        if (button == 0 && this.maxScroll() > 0 && x >= sx && x <= sx + 6 && y >= this.top && y < this.bottom) {
            this.scrolling = true;
            this.dragY = y;
            return true;
        }
        Entry e = this.entryAt(x, y);
        if (e == null) {
            return false;
        }
        int i = this.entries.indexOf(e);
        int left = this.rowLeft(), rowTop = this.rowTop(i);
        if (e.mouseClicked(this, i, left + 2, rowTop + 2, this.rowWidth - 4, this.itemHeight - 4, x, y, button)) {
            return true;
        }
        if (button == 0 && this.selectable) {
            long now = Minecraft.getSystemTime();
            boolean twice = e == this.lastClicked && now - this.lastClick < 250L;
            this.selected = e;
            this.lastClicked = e;
            this.lastClick = now;
            if (twice && this.onChoose != null) {
                this.onChoose.accept(e);
            }
        }
        return true;
    }

    public void mouseReleased(int button) {
        if (button == 0) {
            this.scrolling = false;
        }
    }

    /** AbstractScrollArea.mouseDragged: the scroller follows the mouse. */
    public void mouseDragged(int x, int y) {
        if (!this.scrolling) {
            return;
        }
        int dy = y - this.dragY;
        this.dragY = y;
        if (y < this.top) {
            this.setScroll(0.0D);
        } else if (y > this.bottom) {
            this.setScroll(this.maxScroll());
        } else {
            double max = Math.max(1, this.maxScroll());
            double scale = max / Math.max(1, this.bottom - this.top - this.scrollerHeight());
            this.setScroll(this.scroll + dy * scale);
        }
    }

    public void mouseScrolled(int x, int y, int wheel) {
        if (wheel != 0 && this.over(x, y) && this.maxScroll() > 0) {
            this.setScroll(this.scroll - Integer.signum(wheel) * this.itemHeight / 2.0D);
        }
    }

    /**
     * The focused list's keys: Up and Down move the selection (scrolling to it; without selection, scroll a row),
     * Enter and Space choose the selected row. True when taken.
     */
    public boolean key(int keyCode) {
        if (!this.focused) {
            return false;
        }
        if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN) {
            int d = keyCode == Keyboard.KEY_DOWN ? 1 : -1;
            if (!this.selectable) {
                double before = this.scroll;
                this.setScroll(this.scroll + d * this.itemHeight);
                return this.scroll != before;
            }
            int i = this.entries.indexOf(this.selected);
            int next = i < 0 ? (d > 0 ? 0 : this.entries.size() - 1) : i + d;
            if (next < 0 || next >= this.entries.size()) {
                return false;
            }
            this.selected = this.entries.get(next);
            this.ensureVisible(this.selected);
            return true;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_SPACE) {
            if (this.selectable && this.selected != null && this.onChoose != null) {
                this.onChoose.accept(this.selected);
                return true;
            }
        }
        return false;
    }
}
