package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Language;
import net.minecraft.client.resources.LanguageManager;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * 26.4's language screen (LanguageSelectScreen) over 1.7.10's GuiLanguage (MixinGuiLanguage; its buttons removed):
 * a header of 36 with the title and a search box (200 by 15, focused when the screen opens), the languages
 * (LanguageSelectionList: rows 270 wide and 18 high, the list's background and separators, the names centered) that
 * contain the search, the current one selected and scrolled to the middle; a footer of 53 with the accuracy warning,
 * Font Settings... (client/menu/Font26) and Done. Done, a double click or Enter on a row applies the selected
 * language when it is another (as 1.7.10's list did on a click) and goes back; Escape goes back without it.
 */
public final class Language26 extends Screen26 {

    /** The buttons' ids, which 1.7.10's screen has none of. */
    public static final int FONT = 0x2600, DONE = 0x2601;

    private static final int HEADER = 36, FOOTER = 53;
    private static final Object SEARCH = new Object();

    private final GuiScreen parent;
    private GuiTextField search;
    private SelectList26 list;
    private Button26 fontButton, done;
    /** The language selected, kept while the search hides it. */
    private String selectedCode;

    public Language26(GuiScreen screen, GuiScreen parent) {
        super(screen);
        this.parent = parent;
    }

    private LanguageManager languages() {
        return this.mc.getLanguageManager();
    }

    /** initGui's end: 1.7.10's buttons out, the search box, the list and the footer's buttons. */
    public void init(List<GuiButton> buttons, int width, int height) {
        for (Iterator<GuiButton> it = buttons.iterator(); it.hasNext();) {
            GuiButton b = it.next();
            if (!(b instanceof Button26) && (b.id == 100 || b.id == 6)) {
                it.remove();
            }
        }
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        boolean first = this.list == null;
        if (first) {
            this.selectedCode = this.languages()
                .getCurrentLanguage()
                .getLanguageCode();
        } else if (this.list.getSelected() != null) {
            this.selectedCode = ((Row) this.list.getSelected()).language.getLanguageCode();
        }
        String text = this.search == null ? "" : this.search.getText();
        this.search = new GuiTextField(this.font(), width / 2 - 100 + 4, 17 + (15 - 8) / 2, 192, 8);
        this.search.setEnableBackgroundDrawing(false);
        this.search.setText(text);
        this.fontButton = new Button26(FONT, width / 2 - 154, height - 28, 150, 20, I18n.format("options.font"));
        this.done = new Button26(DONE, width / 2 + 4, height - 28, 150, 20, I18n.format("gui.done"));
        buttons.add(this.fontButton);
        buttons.add(this.done);
        this.list = new SelectList26(18, 270);
        this.list.selectable = true;
        this.list.background = true;
        this.list.separators = true;
        this.list.onChoose = e -> this.apply();
        this.list.setBounds(width, HEADER, height - FOOTER);
        this.filter();
        if (this.list.getSelected() != null) {
            this.list.centerOn(this.list.getSelected());
        }
        Keyboard.enableRepeatEvents(true);
        this.setFocus(SEARCH, false);
    }

    /** filterEntries: the languages whose names contain the search, the selected one selected again. */
    private void filter() {
        if (this.list.getSelected() != null) {
            this.selectedCode = ((Row) this.list.getSelected()).language.getLanguageCode();
        }
        String filter = this.search.getText()
            .toLowerCase(Locale.ROOT);
        this.list.clear();
        for (Language language : this.languages()
            .getLanguages()) {
            if (filter.isEmpty() || language.toString()
                .toLowerCase(Locale.ROOT)
                .contains(filter)) {
                Row row = new Row(language);
                this.list.entries.add(row);
                if (language.getLanguageCode()
                    .equals(this.selectedCode)) {
                    this.list.setSelected(row);
                }
            }
        }
        this.list.setScroll(0.0D);
    }

    /** onDone: the selected language applied when it is another (GuiLanguage.List.elementClicked), then back. */
    private void apply() {
        SelectList26.Entry selected = this.list.getSelected();
        LanguageManager languages = this.languages();
        if (selected != null) {
            Language language = ((Row) selected).language;
            if (!language.getLanguageCode()
                .equals(
                    languages.getCurrentLanguage()
                        .getLanguageCode())) {
                languages.setCurrentLanguage(language);
                this.mc.gameSettings.language = language.getLanguageCode();
                this.mc.refreshResources();
                this.font()
                    .setUnicodeFlag(languages.isCurrentLocaleUnicode() || this.mc.gameSettings.forceUnicodeFont);
                this.font()
                    .setBidiFlag(languages.isCurrentLanguageBidirectional());
                this.mc.gameSettings.saveOptions();
            }
        }
        this.mc.displayGuiScreen(this.parent);
    }

    /** A press of its own button; true when it was one. */
    public boolean action(GuiButton button) {
        if (button == this.fontButton) {
            this.mc.displayGuiScreen(Font26.create(this.screen));
            return true;
        }
        if (button == this.done) {
            this.apply();
            return true;
        }
        return false;
    }

    private int[] searchRect() {
        return new int[] { this.width / 2 - 100, 17, 200, 15 };
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(SEARCH);
        order.add(this.list);
        for (GuiButton b : this.buttons) {
            if (!(b instanceof Button26) && b.visible) {
                order.add(b); // other mods' buttons
            }
        }
        order.add(this.fontButton);
        order.add(this.done);
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        if (o == SEARCH) {
            return this.searchRect();
        }
        if (o == this.list) {
            return new int[] { this.list.rowLeft(), this.list.top, this.list.rowWidth,
                this.list.bottom - this.list.top };
        }
        return super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        if (o == SEARCH) {
            return true;
        }
        if (o == this.list) {
            return !this.list.entries.isEmpty();
        }
        return super.can(o);
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (this.search != null) {
            this.search.setFocused(f == SEARCH);
            this.list.focused = f == this.list;
            if (f == this.list && this.list.getSelected() == null && !this.list.entries.isEmpty()) {
                this.list.setSelected(this.list.entries.get(0));
            }
            if (f == this.list) {
                this.list.ensureVisible(this.list.getSelected());
            }
        }
    }

    /** The search box takes what it edits (the list filtered on a change); the focused list its keys. */
    @Override
    protected boolean keyFocused(char typed, int keyCode) {
        if (this.focus == SEARCH) {
            if (keyCode == Keyboard.KEY_TAB || keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN) {
                return false;
            }
            String before = this.search.getText();
            this.search.textboxKeyTyped(typed, keyCode);
            if (!before.equals(this.search.getText())) {
                this.filter();
            }
            return true;
        }
        if (this.focus == this.list) {
            return this.list.key(keyCode);
        }
        return super.keyFocused(typed, keyCode);
    }

    private static boolean over(int[] r, int x, int y) {
        return x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        int[] r = this.searchRect();
        if (over(r, x, y)) {
            if (button == 0) {
                this.setFocus(SEARCH, false);
                this.search.mouseClicked(
                    Math.max(this.search.xPosition, Math.min(x, this.search.xPosition + this.search.width - 1)),
                    this.search.yPosition,
                    0);
            }
            return true;
        }
        if (this.list.mouseClicked(x, y, button)) {
            if (this.mc.currentScreen == this.screen) {
                this.setFocus(this.list, false);
            }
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

    @Override
    public void tick() {
        this.search.updateCursorCounter();
    }

    @Override
    public void close() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.parent);
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        this.list.draw(mouseX, mouseY);
        this.title(I18n.format("options.language.title"), 4);
        int[] r = this.searchRect();
        boolean highlighted = this.focus == SEARCH || !Menu26.keyboard && over(r, mouseX, mouseY);
        Menu26.nineSlice(
            highlighted ? Menu26.TEXT_FIELD_HIGHLIGHTED : Menu26.TEXT_FIELD,
            200,
            20,
            1,
            r[0],
            r[1],
            r[2],
            r[3],
            1.0F);
        this.search.drawTextBox();
        if (this.search.getText()
            .isEmpty() && this.focus != SEARCH) {
            Menu26.text(
                this.font(),
                "\u00a77\u00a7o" + I18n.format("gui.language.search"),
                this.search.xPosition,
                this.search.yPosition,
                0xFFFFFF,
                1.0F);
        }
        String warning = I18n.format("options.languageAccuracyWarning");
        Menu26.text(
            this.font(),
            warning,
            (this.width - this.font().getStringWidth(warning)) / 2,
            this.height - 45,
            0xBABABA,
            1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** LanguageSelectionList's row: the language's name centered (right to left where it reads so). */
    private final class Row extends SelectList26.Entry {

        final Language language;
        private final String name;

        Row(Language language) {
            this.language = language;
            this.name = language.toString();
        }

        @Override
        protected void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered) {
            Language26.this.font()
                .setBidiFlag(true);
            Menu26.text(
                Language26.this.font(),
                this.name,
                list.width / 2 - Language26.this.font()
                    .getStringWidth(this.name) / 2,
                y + 3,
                0xFFFFFF,
                1.0F);
            Language26.this.font()
                .setBidiFlag(
                    Language26.this.languages()
                        .isCurrentLanguageBidirectional());
        }
    }
}
