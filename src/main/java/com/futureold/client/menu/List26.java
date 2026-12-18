package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;

/**
 * 26.4's ContainerObjectSelectionList (AbstractSelectionList, AbstractScrollArea) for the options screens: rows of
 * widgets the full width of the screen from top to bottom, the rows rowWidth wide in the middle, the first 2 under the
 * top; the list's background (menu_list_background, inworld_ in a world) scrolled with it, the separators over its top
 * and bottom, the scroll bar (6 wide, 2 right of the rows past its own width) when the rows are higher than the list.
 * The widgets are the screen's buttons (in its buttonList: 1.7.10 draws and clicks them), placed here by the scroll
 * and clipped to the list (Button26.clipTop, Slider26.clipTop); a row draws its own texts. The wheel scrolls half a
 * default row a notch; the scroller drags.
 */
public class List26 {

    /** A row: its height, its widgets and its texts. */
    public abstract static class Row {

        public final int height;
        public final List<GuiButton> widgets = new ArrayList<>();
        int y;

        protected Row(int height) {
            this.height = height;
        }

        /** Places the widgets in the row at left, top (the row's own, not its content's), rowWidth wide. */
        protected abstract void place(List26 list, int left, int top);

        /** Draws the row's texts (under its widgets). */
        protected void draw(List26 list, int left, int top, int mouseX, int mouseY) {}
    }

    private final int rowWidth;
    private final int scrollRate;
    public final List<Row> rows = new ArrayList<>();
    public int width, top, bottom;
    private double scroll;
    private boolean scrolling;
    private int dragY;

    public List26(int rowWidth, int defaultRowHeight) {
        this.rowWidth = rowWidth;
        this.scrollRate = defaultRowHeight / 2;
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

    public int rowWidth() {
        return this.rowWidth;
    }

    /** AbstractSelectionList.scrollBarX: 2 past the scroll bar's width right of the rows. */
    public int scrollbarX() {
        return this.rowLeft() + this.rowWidth + 6 + 2;
    }

    private int contentHeight() {
        int h = 0;
        for (Row r : this.rows) {
            h += r.height;
        }
        return h + 4;
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight() - (this.bottom - this.top));
    }

    private void setScroll(double s) {
        this.scroll = Math.max(0.0D, Math.min(s, this.maxScroll()));
        this.layout();
    }

    /** The rows and their widgets at the scroll. */
    public void layout() {
        int y = this.top + 2 - (int) this.scroll;
        for (Row r : this.rows) {
            r.y = y;
            r.place(this, this.rowLeft(), y);
            for (GuiButton b : r.widgets) {
                if (b instanceof Button26) {
                    ((Button26) b).clipTop = this.top;
                    ((Button26) b).clipBottom = this.bottom;
                } else if (b instanceof Slider26) {
                    ((Slider26) b).clipTop = this.top;
                    ((Slider26) b).clipBottom = this.bottom;
                }
            }
            y += r.height;
        }
    }

    /** The widgets in the rows' order (26.4's children, for the keyboard's focus). */
    public List<GuiButton> widgets() {
        List<GuiButton> all = new ArrayList<>();
        for (Row r : this.rows) {
            all.addAll(r.widgets);
        }
        return all;
    }

    /** scrollToEntry: the row of a focused widget into view. */
    public void scrollTo(Object widget) {
        for (Row r : this.rows) {
            if (r.widgets.contains(widget)) {
                int topDelta = r.y - this.top - 2;
                if (topDelta < 0) {
                    this.setScroll(this.scroll + topDelta);
                }
                int bottomDelta = this.bottom - r.y - r.height - 2;
                if (bottomDelta < 0) {
                    this.setScroll(this.scroll - bottomDelta);
                }
                return;
            }
        }
    }

    /** extractListBackground, the rows' texts in the scissor, extractListSeparators, extractScrollbar. */
    public void draw(int mouseX, int mouseY) {
        this.layout();
        int listH = this.bottom - this.top;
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
        Menu26.clip(this.top, this.bottom);
        for (Row r : this.rows) {
            if (r.y + r.height >= this.top && r.y <= this.bottom) {
                r.draw(this, this.rowLeft(), r.y, mouseX, mouseY);
            }
        }
        Menu26.unclip();
        Menu26.blit(Menu26.headerSeparator(), 0, this.top - 2, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        Menu26.blit(Menu26.footerSeparator(), 0, this.bottom, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        if (this.maxScroll() > 0) {
            int sx = this.scrollbarX(), sh = this.scrollerHeight();
            int sy = Math.max(this.top, (int) this.scroll * (listH - sh) / this.maxScroll() + this.top);
            Menu26.scrollbar(sx, this.top, listH, sy, sh);
        }
    }

    private int scrollerHeight() {
        int h = this.bottom - this.top;
        return Math.max(32, Math.min((int) ((float) (h * h) / this.contentHeight()), Math.max(h - 8, 32)));
    }

    public boolean over(int x, int y) {
        return x >= 0 && x < this.width && y >= this.top && y < this.bottom;
    }

    /** A click on the scroll bar starts dragging it; true when taken. */
    public boolean mouseClicked(int x, int y, int button) {
        int sx = this.scrollbarX();
        if (button == 0 && this.maxScroll() > 0 && x >= sx && x <= sx + 6 && y >= this.top && y < this.bottom) {
            this.scrolling = true;
            this.dragY = y;
            return true;
        }
        return false;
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
            this.setScroll(this.scroll - Integer.signum(wheel) * this.scrollRate);
        }
    }
}
