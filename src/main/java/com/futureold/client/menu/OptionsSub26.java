package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

/**
 * 26.4's OptionsSubScreen: HeaderAndFooterLayout 33 and 33, the title in the header, an OptionsList (List26: rows 310
 * wide and 25 high, two 150-wide widgets 160 apart from the middle less 155, or one 310 wide) in between, Done (200)
 * in the footer; Done and Escape save the options (removed) and go back to the screen before. Over a 1.7.10 screen
 * (its buttonList, which may hold buttons already) the buttons other mods add to it (InitGuiEvent.Post, or later) are
 * taken into the list as they appear, when the screen asks for that (adoptsOthers): at the end, two in a row (150
 * wide or less) or one in the middle, unchanged but for their place.
 */
public abstract class OptionsSub26 extends GuiScreen26.Content {

    protected static final int HEADER = 33, FOOTER = 33;

    protected final GuiScreen parent;
    private final String titleKey;
    protected List26 list;
    protected final List<GuiButton> footer = new ArrayList<>();
    /** Other mods' buttons taken into the list. */
    private final Set<GuiButton> adopted = Collections.newSetFromMap(new IdentityHashMap<>());
    private int nextId = 0x2600;

    protected OptionsSub26(GuiScreen screen, GuiScreen parent, String titleKey) {
        super(screen);
        this.parent = parent;
        this.titleKey = titleKey;
    }

    @Override
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.footer.clear();
        this.adopted.clear();
        this.list = this.newList();
        this.list.setBounds(width, HEADER, height - FOOTER);
        this.addOptions();
        this.addFooter();
        this.list.layout();
        this.initFocus();
    }

    /** OptionsList: rows 310 wide, 25 high. */
    protected List26 newList() {
        return new List26(310, 25);
    }

    protected abstract void addOptions();

    protected void addFooter() {
        Button26 done = new Button26(200, this.width / 2 - 100, this.height - FOOTER + 6, 200, 20, I18n.format("gui.done"));
        this.footer.add(done);
        this.buttons.add(done);
    }

    protected int id() {
        return this.nextId++;
    }

    /** OptionsList.addBig: one row of one widget 310 wide. */
    protected void addBig(GuiButton w) {
        w.width = 310;
        List26.Row row = new List26.Row(25) {

            @Override
            protected void place(List26 list, int left, int top) {
                for (GuiButton b : this.widgets) {
                    b.xPosition = list.width / 2 - 155;
                    b.yPosition = top + 2;
                }
            }
        };
        row.widgets.add(w);
        this.buttons.add(w);
        this.list.rows.add(row);
    }

    /** OptionsList.addSmall: one row of one or two 150-wide widgets. */
    protected void addSmall(GuiButton a, GuiButton b) {
        this.list.rows.add(smallRow(a, b));
        this.buttons.add(a);
        if (b != null) {
            this.buttons.add(b);
        }
    }

    private static List26.Row smallRow(GuiButton a, GuiButton b) {
        List26.Row row = new List26.Row(25) {

            @Override
            protected void place(List26 list, int left, int top) {
                int x = list.width / 2 - 155;
                for (GuiButton w : this.widgets) {
                    w.xPosition = x;
                    w.yPosition = top + 2;
                    x += 160;
                }
            }
        };
        row.widgets.add(a);
        if (b != null) {
            row.widgets.add(b);
        }
        return row;
    }

    /** One wider widget in the middle of its row. */
    private static List26.Row wideRow(GuiButton w) {
        List26.Row row = new List26.Row(Math.max(25, w.height + 5)) {

            @Override
            protected void place(List26 list, int left, int top) {
                for (GuiButton b : this.widgets) {
                    b.xPosition = list.width / 2 - b.width / 2;
                    b.yPosition = top + 2;
                }
            }
        };
        row.widgets.add(w);
        return row;
    }

    /** Whether other mods' buttons in the screen's list go into the list (adopt). */
    protected boolean adoptsOthers() {
        return false;
    }

    /**
     * Other mods' buttons in the screen's list (not in the rows nor the footer, visible, not taken before) into new
     * rows at the end: those 150 wide or less two in a row, a wider one alone in the middle.
     */
    private void adopt() {
        if (!this.adoptsOthers()) {
            return;
        }
        List<GuiButton> ours = this.list.widgets();
        List<GuiButton> fresh = new ArrayList<>();
        for (GuiButton b : this.buttons) {
            if (b.visible && !this.adopted.contains(b) && !ours.contains(b) && !this.footer.contains(b)) {
                fresh.add(b);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        GuiButton pending = null;
        for (GuiButton b : fresh) {
            this.adopted.add(b);
            if (b.width > 150) {
                if (pending != null) {
                    this.list.rows.add(smallRow(pending, null));
                    pending = null;
                }
                this.list.rows.add(wideRow(b));
            } else if (pending == null) {
                pending = b;
            } else {
                this.list.rows.add(smallRow(pending, b));
                pending = null;
            }
        }
        if (pending != null) {
            this.list.rows.add(smallRow(pending, null));
        }
        this.list.layout();
    }

    /** A button of 26.4 (150 wide), its place set by the list. */
    protected Button26 button(String label) {
        return new Button26(this.id(), 0, 0, 150, 20, label);
    }

    /** OptionInstance's CycleButton of a 1.7.10 switch: its label 1.7.10's ("name: value"). */
    protected Button26 option(GameSettings.Options option) {
        return new Button26(option.returnEnumOrdinal(), 0, 0, 150, 20, this.mc.gameSettings.getKeyBinding(option));
    }

    /** OptionInstance's slider of a 1.7.10 slider. */
    protected Slider26 slider(GameSettings.Options option) {
        return new Slider26(new GuiOptionSlider(option.returnEnumOrdinal(), 0, 0, option), option, 0, 0, 150);
    }

    /** A press of a 1.7.10 switch made by option: the next value. */
    protected boolean toggle(GuiButton b) {
        for (GameSettings.Options o : GameSettings.Options.values()) {
            if (!o.getEnumFloat() && o.returnEnumOrdinal() == b.id && b instanceof Button26) {
                this.mc.gameSettings.setOptionValue(o, 1);
                b.displayString = this.mc.gameSettings.getKeyBinding(o);
                return true;
            }
        }
        return false;
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>(this.list.widgets());
        order.addAll(this.footer);
        return order;
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (f != null && this.list != null) {
            this.list.scrollTo(f);
        }
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        this.adopt();
        this.list.draw(mouseX, mouseY);
        this.title(I18n.format(this.titleKey), 12);
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        if (this.list.mouseClicked(x, y, button)) {
            Menu26.keyboard = false;
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void mouseReleased(int button) {
        this.list.mouseReleased(button);
    }

    @Override
    public void mouseDragged(int x, int y) {
        this.list.mouseDragged(x, y);
    }

    @Override
    public void mouseScrolled(int x, int y, int wheel) {
        this.list.mouseScrolled(x, y, wheel);
    }

    /** A button of this screen's own (in its rows or footer), not another mod's. */
    public boolean owns(GuiButton b) {
        return this.footer.contains(b) || !this.adopted.contains(b) && this.list.widgets().contains(b);
    }

    @Override
    public void action(GuiButton button) {
        if (button.id == 200 && this.footer.contains(button)) {
            this.onEscape();
        }
    }

    /** onClose, after removed: the options saved, back. */
    @Override
    protected void onEscape() {
        this.mc.gameSettings.saveOptions();
        this.mc.displayGuiScreen(this.parent);
    }
}
