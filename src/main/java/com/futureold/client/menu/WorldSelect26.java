package com.futureold.client.menu;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.SaveFormatComparator;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * 26.4's world list (SelectWorldScreen, WorldSelectionList and its WorldListEntry, AbstractSelectionList,
 * AbstractScrollArea, EditBox) over 1.7.10's GuiSelectWorld (MixinGuiSelectWorld, input through
 * MixinGuiScreenWorldSelect): its saves, buttons and actions stay 1.7.10's (Rename is 26.4's Edit), at 26.4's places.
 * The header has the title and a search box (name or folder, as 26.4 filters; it has the focus when the screen opens);
 * the list (rows 270 wide, 36 high) shows each world's icon (icon.png 64 by 64, WorldIcons; else unknown_server), its
 * name, folder and last played time, game mode, commands and version; the hovered row's icon gets the play arrow, and a
 * click on it, a double click on the row, or Enter or Space on the focused list opens the world. Selection outlines
 * white while the list has the focus, else grey; Tab and the arrows move the focus between the search box, the list
 * (arrows walk its rows, past its ends leave it and clear the selection, as 26.4) and the buttons; the wheel and the
 * scrollbar scroll it 18 a notch. Without any world, it opens Create New World, as 26.4. The background is the
 * panorama, blurred (MenuBlur), under menu_background; the list has menu_list_background and the separators. Not
 * 26.4: no cursor shapes (1.7.10's LWJGL has none of GLFW's), the version shown is 1.7.10's (its level.dat keeps none).
 */
public final class WorldSelect26 {

    private static final int ROW_WIDTH = 270, ITEM_HEIGHT = 36, HEADER = 49, FOOTER = 60;
    private static final int MAX_TEXT_WIDTH = ROW_WIDTH - (2 + 32 + 3) - 2;
    private static final int SCROLL_RATE = ITEM_HEIGHT / 2;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT);
    private static final Object SEARCH = new Object(), LIST = new Object();

    private final GuiSelectWorld screen;
    private final WorldSelectHost host;
    private final Minecraft mc = Minecraft.getMinecraft();
    private List<SaveFormatComparator> saves = new ArrayList<>();
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final List<ResourceLocation> icons = new ArrayList<>();
    private List<GuiButton> buttons;
    private GuiTextField search;
    private String filter = "";
    private Entry selected;
    /** The screen's focused element: SEARCH, LIST, a Button26, or null. */
    private Object focus;
    private double scroll;
    private boolean scrolling;
    private int dragY;
    private boolean openCreate;
    private long lastClick = Long.MIN_VALUE / 2;
    private int lastClickButton = -1;
    private int width, height, top, bottom, rowLeft;

    public WorldSelect26(GuiSelectWorld screen) {
        this.screen = screen;
        this.host = (WorldSelectHost) screen;
    }

    /** 1.7.10's row: a save, its index in the screen's list, and its texts made as 26.4's entry makes them. */
    private final class Entry {

        final SaveFormatComparator save;
        final int index;
        final String id, name, idAndDate;
        final List<Object[]> info = new ArrayList<>();
        final String infoText;
        ResourceLocation icon;
        boolean iconLoaded;

        Entry(SaveFormatComparator save, int index) {
            this.save = save;
            this.index = index;
            this.id = save.getFileName();
            String n = save.getDisplayName();
            // LevelSummary.getLevelName: the folder when the name is empty
            this.name = n == null || n.isEmpty() ? this.id : n;
            String d = this.id;
            if (save.getLastTimePlayed() > 0L) {
                d += " (" + DATE_FORMAT
                    .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(save.getLastTimePlayed()), ZoneId.systemDefault()))
                    + ")";
            }
            this.idAndDate = d;
            // LevelSummary.createInfo
            if (save.requiresConversion()) {
                this.info.add(new Object[] { I18n.format("selectWorld.conversion"), 0xFF5555 });
            } else {
                if (save.isHardcoreModeEnabled()) {
                    this.info.add(new Object[] { I18n.format("futureold.gameMode.hardcore"), 0xFF0000 });
                } else {
                    this.info.add(
                        new Object[] { I18n.format(
                            "gameMode." + save.getEnumGameType()
                                .getName()),
                            0x808080 });
                }
                if (save.getCheatsEnabled()) {
                    this.info.add(new Object[] { ", " + I18n.format("selectWorld.commands"), 0x808080 });
                }
                this.info.add(new Object[] { ", " + I18n.format("selectWorld.version") + " 1.7.10", 0x808080 });
            }
            StringBuilder s = new StringBuilder();
            for (Object[] part : this.info) {
                s.append((String) part[0]);
            }
            this.infoText = s.toString();
        }

        ResourceLocation icon() {
            if (!this.iconLoaded) {
                this.iconLoaded = true;
                this.icon = WorldIcons.load(this.id);
                if (this.icon != null) {
                    icons.add(this.icon);
                }
            }
            return this.icon != null ? this.icon : Menu26.UNKNOWN_SERVER;
        }
    }

    /**
     * initGui's end: the saves the screen read, its buttons (1.7.10's, made 26.4's at 26.4's places) and the search
     * box; the filter and the selected world stay from before (back from another screen, or a resize).
     */
    @SuppressWarnings("unchecked")
    public void init(List<GuiButton> buttons, List<?> saves, int width, int height) {
        this.buttons = buttons;
        this.saves = saves == null ? new ArrayList<>() : (List<SaveFormatComparator>) saves;
        this.width = width;
        this.height = height;
        this.top = HEADER;
        this.bottom = height - FOOTER;
        this.rowLeft = width / 2 - ROW_WIDTH / 2;
        int left = width / 2 - 154;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.getClass() != GuiButton.class) {
                continue;
            }
            Button26 n;
            switch (b.id) {
                case 1: // Play Selected World
                    n = Button26.of(b, left, height - 52, 150);
                    break;
                case 3: // Create New World
                    n = Button26.of(b, left + 158, height - 52, 150);
                    break;
                case 6: // Rename, in 26.4's Edit place
                    n = Button26.of(b, left, height - 28, 71);
                    break;
                case 2: // Delete
                    n = Button26.of(b, left + 79, height - 28, 71);
                    break;
                case 7: // Re-Create
                    n = Button26.of(b, left + 158, height - 28, 71);
                    break;
                case 0: // Back
                    n = Button26.of(b, left + 237, height - 28, 71);
                    n.displayString = I18n.format("gui.back");
                    break;
                default:
                    continue;
            }
            buttons.set(i, n);
        }
        String text = this.search == null ? "" : this.search.getText();
        this.search = new GuiTextField(this.mc.fontRenderer, width / 2 - 100 + 4, 21 + 6, 200 - 8, 8);
        this.search.setEnableBackgroundDrawing(false);
        this.search.setMaxStringLength(32);
        this.search.setText(text);
        // a held key repeats in the search box, as 26.4's
        Keyboard.enableRepeatEvents(true);
        // setInitialFocus(searchBox)
        this.focus = SEARCH;
        this.search.setFocused(true);
        this.scrolling = false;
        this.openCreate = this.saves.isEmpty();
        String keep = this.selected == null ? null : this.selected.id;
        this.selected = null;
        this.releaseIcons();
        this.all.clear();
        for (int i = 0; i < this.saves.size(); i++) {
            this.all.add(new Entry(this.saves.get(i), i));
        }
        this.fill(text, keep);
    }

    /** fillLevels: the saves the filter accepts, the selected world kept if it still is there. */
    private void fill(String filter, String keepId) {
        this.filter = filter;
        this.entries.clear();
        String f = filter.toLowerCase(Locale.ROOT);
        Entry select = null;
        for (Entry e : this.all) {
            if (e.name.toLowerCase(Locale.ROOT)
                .contains(f)
                || e.id.toLowerCase(Locale.ROOT)
                    .contains(f)) {
                this.entries.add(e);
                if (e.id.equals(keepId)) {
                    select = e;
                }
            }
        }
        this.setSelected(select);
        this.setScroll(this.scroll);
    }

    /** setSelected: the screen's index and its buttons (updateButtonStatus), scrolled to when keyboard or clipped. */
    private void setSelected(Entry e) {
        this.selected = e;
        this.host.futureold$setSelected(e == null ? -1 : e.index);
        for (GuiButton b : this.buttons) {
            if (b.id == 1 || b.id == 2 || b.id == 6 || b.id == 7) {
                b.enabled = e != null;
            }
        }
        if (e != null) {
            int y = this.rowTop(e);
            if (Menu26.keyboard || y + 2 < this.top || y + ITEM_HEIGHT - 2 > this.bottom) {
                this.scrollTo(e);
            }
        }
    }

    private int rowTop(Entry e) {
        return this.top + 2 - (int) this.scroll + this.entries.indexOf(e) * ITEM_HEIGHT;
    }

    private void scrollTo(Entry e) {
        int y = this.rowTop(e);
        int topDelta = y - this.top - 2;
        if (topDelta < 0) {
            this.setScroll(this.scroll + topDelta);
        }
        int bottomDelta = this.bottom - y - ITEM_HEIGHT - 2;
        if (bottomDelta < 0) {
            this.setScroll(this.scroll - bottomDelta);
        }
    }

    private int contentHeight() {
        return this.entries.size() * ITEM_HEIGHT + 4;
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight() - (this.bottom - this.top));
    }

    private void setScroll(double s) {
        this.scroll = Math.max(0.0D, Math.min(s, this.maxScroll()));
    }

    private int scrollbarX() {
        return this.rowLeft + ROW_WIDTH + 6 + 2;
    }

    private int scrollerHeight() {
        int h = this.bottom - this.top;
        return Math.max(32, Math.min((int) ((float) (h * h) / this.contentHeight()), Math.max(h - 8, 32)));
    }

    private boolean overList(int x, int y) {
        return x >= 0 && x < this.width && y >= this.top && y < this.bottom;
    }

    private Entry entryAt(int x, int y) {
        if (!this.overList(x, y) || x < this.rowLeft || x >= this.rowLeft + ROW_WIDTH) {
            return null;
        }
        for (Entry e : this.entries) {
            int ey = this.rowTop(e);
            if (y >= ey && y < ey + ITEM_HEIGHT) {
                return e;
            }
        }
        return null;
    }

    private boolean overScrollbar(int x, int y) {
        int sx = this.scrollbarX();
        return x >= sx && x <= sx + 6 && y >= this.top && y < this.bottom;
    }

    /** onEntryInteract: the world opened, with the button's click. */
    private void join(Entry e) {
        this.mc.getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
        this.screen.func_146615_e(e.index);
    }

    // ---- drawing ----

    public void draw(int mouseX, int mouseY) {
        if (this.openCreate) {
            // WorldSelectionList.handleNewLevels: no worlds at all, Create New World instead (Cancel goes back past it)
            this.openCreate = false;
            this.mc.displayGuiScreen(new GuiCreateWorld(this.host.futureold$parent()));
            return;
        }
        Menu26.trackMouse(mouseX, mouseY);
        FontRenderer font = this.mc.fontRenderer;
        this.drawBackground();
        // the title and the search box (the header)
        String title = I18n.format("selectWorld.title");
        Menu26.text(font, title, (this.width - font.getStringWidth(title)) / 2, 8, 0xFFFFFF, 1.0F);
        this.drawSearch(mouseX, mouseY);
        this.drawList(mouseX, mouseY);
        for (GuiButton b : this.buttons) {
            if (b instanceof Button26) {
                ((Button26) b).focused = b == this.focus;
            }
        }
    }

    /** Screen.extractBackground: the panorama, its blur and menu_background over it (in a world, 1.7.10's). */
    private void drawBackground() {
        if (this.mc.theWorld != null) {
            this.screen.drawDefaultBackground();
            return;
        }
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Panorama26.render(this.width, this.height);
        MenuBlur.blur();
        Menu26.blit(Menu26.MENU_BACKGROUND, 0, 0, 0.0F, 0.0F, this.width, this.height, 32, 32, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /** EditBox: text_field, highlighted while focused or hovered, the text 4 in and the hint while empty and idle. */
    private void drawSearch(int mouseX, int mouseY) {
        int x = this.width / 2 - 100, y = 21;
        boolean hovered = mouseX >= x && mouseY >= y && mouseX < x + 200 && mouseY < y + 20;
        boolean highlighted = this.focus == SEARCH || !Menu26.keyboard && hovered;
        Menu26.nineSlice(
            highlighted ? Menu26.TEXT_FIELD_HIGHLIGHTED : Menu26.TEXT_FIELD,
            200,
            20,
            1,
            x,
            y,
            200,
            20,
            1.0F);
        this.search.drawTextBox();
        if (this.search.getText()
            .isEmpty() && this.focus != SEARCH) {
            Menu26.text(
                this.mc.fontRenderer,
                "\u00a7o" + I18n.format("gui.selectWorld.search"),
                x + 4,
                y + 6,
                0xAAAAAA,
                1.0F);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawList(int mouseX, int mouseY) {
        FontRenderer font = this.mc.fontRenderer;
        int listH = this.bottom - this.top;
        // extractListBackground
        Menu26.blit(
            Menu26.MENU_LIST_BACKGROUND,
            0,
            this.top,
            this.width,
            this.bottom + (int) this.scroll,
            this.width,
            listH,
            32,
            32,
            1.0F);
        Entry hovered = this.entryAt(mouseX, mouseY);
        String tooltip = null;
        Menu26.scissor(0, this.top, this.width, this.bottom);
        for (Entry e : this.entries) {
            int y = this.rowTop(e);
            if (y + ITEM_HEIGHT < this.top || y > this.bottom) {
                continue;
            }
            int x = this.rowLeft;
            if (this.selected == e) {
                this.selection(x, y, this.focus == LIST ? 0xFFFFFFFF : 0xFF808080);
            } else if (hovered == e && !Menu26.keyboard) {
                this.selection(x, y, 0xFF808080);
            }
            int cx = x + 2, cy = y + 2, tx = cx + 35;
            String t;
            if ((t = this.line(font, e.name, null, tx, cy + 1, 0xFFFFFF, mouseX, mouseY)) != null) {
                tooltip = t;
            }
            if ((t = this.line(font, e.idAndDate, null, tx, cy + 12, 0x808080, mouseX, mouseY)) != null) {
                tooltip = t;
            }
            if ((t = this.line(font, e.infoText, e.info, tx, cy + 21, 0x808080, mouseX, mouseY)) != null) {
                tooltip = t;
            }
            Menu26.sprite(e.icon(), cx, cy, 32, 32, 1.0F);
            if (hovered == e) {
                Menu26.fill(cx, cy, cx + 32, cy + 32, 0xA0909090);
                int rx = mouseX - cx, ry = mouseY - cy;
                boolean overIcon = rx >= 0 && rx < 32 && ry >= 0 && ry < 32;
                Menu26.sprite(overIcon ? Menu26.JOIN_HIGHLIGHTED : Menu26.JOIN, cx, cy, 32, 32, 1.0F);
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        // extractListSeparators
        Menu26.blit(Menu26.HEADER_SEPARATOR, 0, this.top - 2, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        Menu26.blit(Menu26.FOOTER_SEPARATOR, 0, this.bottom, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        // extractScrollbar
        if (this.maxScroll() > 0) {
            int sx = this.scrollbarX(), sh = this.scrollerHeight();
            int sy = Math.max(this.top, (int) this.scroll * (listH - sh) / this.maxScroll() + this.top);
            Menu26.nineSlice(Menu26.SCROLLER_BACKGROUND, 6, 32, 1, sx, this.top, 6, listH, 1.0F);
            Menu26.nineSlice(Menu26.SCROLLER, 6, 32, 1, sx, sy, 6, sh, 1.0F);
        }
        this.pendingTooltip = tooltip;
    }

    private String pendingTooltip;

    /** After the buttons: a clipped text's tooltip under the mouse. */
    public void drawTooltips(int mouseX, int mouseY) {
        if (this.pendingTooltip != null) {
            Menu26.tooltip(this.mc.fontRenderer, this.pendingTooltip, mouseX, mouseY, this.width, this.height);
            this.pendingTooltip = null;
        }
    }

    /** extractSelection: the outline and black inside it. */
    private void selection(int x, int y, int outline) {
        Menu26.fill(x, y, x + ROW_WIDTH, y + ITEM_HEIGHT, outline);
        Menu26.fill(x + 1, y + 1, x + ROW_WIDTH - 1, y + ITEM_HEIGHT - 1, 0xFF000000);
    }

    /**
     * StringWidget with its max width: clipped with "..." when too wide, and then its whole text is its tooltip while
     * the mouse is on it (inside the list). Returns that tooltip, or null.
     */
    private String line(FontRenderer font, String text, List<Object[]> parts, int x, int y, int rgb, int mouseX,
        int mouseY) {
        int w = font.getStringWidth(text);
        boolean clipped = w > MAX_TEXT_WIDTH;
        if (parts == null || clipped) {
            Menu26.text(font, clipped ? Menu26.clip(font, text, MAX_TEXT_WIDTH) : text, x, y, rgb, 1.0F);
        } else {
            int px = x;
            for (Object[] part : parts) {
                String s = (String) part[0];
                Menu26.text(font, s, px, y, (Integer) part[1], 1.0F);
                px += font.getStringWidth(s);
            }
        }
        if (clipped && !Menu26.keyboard
            && this.overList(mouseX, mouseY)
            && mouseX >= x
            && mouseX < x + MAX_TEXT_WIDTH
            && mouseY >= y
            && mouseY < y + 9) {
            return text;
        }
        return null;
    }

    // ---- input ----

    public void tick() {
        this.search.updateCursorCounter();
    }

    private void setFocus(Object f) {
        this.focus = f;
        this.search.setFocused(f == SEARCH);
    }

    /**
     * ContainerEventHandler.mouseClicked over the search box and the list (the buttons stay 1.7.10's; one clicked
     * takes the focus). Returns true when the click was taken here.
     */
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        long now = Minecraft.getSystemTime();
        boolean doubleClick = now - this.lastClick < 250L && this.lastClickButton == button;
        this.lastClick = now;
        this.lastClickButton = button;
        int sx = this.width / 2 - 100;
        if (x >= sx && x < sx + 200 && y >= 21 && y < 41) {
            if (button != 0) {
                return false;
            }
            this.setFocus(SEARCH);
            this.search.mouseClicked(
                Math.max(this.search.xPosition, Math.min(x, this.search.xPosition + this.search.width - 1)),
                this.search.yPosition,
                0);
            return true;
        }
        if (this.overList(x, y)) {
            if (button == 0 && this.maxScroll() > 0 && this.overScrollbar(x, y)) {
                this.scrolling = true;
                this.dragY = y;
                this.setFocus(LIST);
                return true;
            }
            Entry e = this.entryAt(x, y);
            if (e != null && button == 0) {
                this.setFocus(LIST);
                this.setSelected(e);
                int rx = x - (this.rowLeft + 2), ry = y - (this.rowTop(e) + 2);
                if (doubleClick || rx >= 0 && rx < 32 && ry >= 0 && ry < 32) {
                    this.join(e);
                }
                return true;
            }
            return false;
        }
        if (button == 0) {
            for (GuiButton b : this.buttons) {
                if (b instanceof Button26 && b.enabled && b.visible && ((Button26) b).isMouseOver(x, y)) {
                    this.setFocus(b);
                    break;
                }
            }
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

    /** mouseScrolled over the list: 18 a notch. */
    public void mouseScrolled(int x, int y, int wheel) {
        if (wheel != 0 && this.overList(x, y) && this.maxScroll() > 0) {
            this.setScroll(this.scroll - Integer.signum(wheel) * SCROLL_RATE);
        }
    }

    /**
     * keyPressed and charTyped: Escape back to the screen before; the search box takes what it edits; Tab and the
     * arrows move the focus; Enter and Space open the selected world from the list or press a focused button.
     */
    public void key(char typed, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(this.host.futureold$parent());
            return;
        }
        if (this.focus == SEARCH && keyCode != Keyboard.KEY_TAB
            && keyCode != Keyboard.KEY_UP
            && keyCode != Keyboard.KEY_DOWN) {
            if (this.search.textboxKeyTyped(typed, keyCode)) {
                String text = this.search.getText();
                if (!text.equals(this.filter)) {
                    this.fill(text, this.selected == null ? null : this.selected.id);
                }
                return;
            }
        }
        boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_SPACE) {
            if (this.focus == LIST && this.selected != null) {
                this.join(this.selected);
            } else if (this.focus instanceof Button26) {
                GuiButton b = (GuiButton) this.focus;
                if (b.enabled && b.visible) {
                    this.host.futureold$press(b);
                }
            }
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            Menu26.keyboard = true;
            if (this.focus == LIST && this.selected == null && !this.entries.isEmpty()) {
                // the list keeps the focus without a row (an arrow across it cleared it): Tab goes into its rows
                this.setSelected(this.entries.get(shift ? this.entries.size() - 1 : 0));
                return;
            }
            List<Object> order = this.order();
            int next = Navigation26.tab(this.can(order), order.indexOf(this.focus), shift);
            this.focusTo(next < 0 ? null : order.get(next), !shift);
            return;
        }
        int dir = keyCode == Keyboard.KEY_UP ? Navigation26.UP
            : keyCode == Keyboard.KEY_DOWN ? Navigation26.DOWN
                : keyCode == Keyboard.KEY_LEFT ? Navigation26.LEFT
                    : keyCode == Keyboard.KEY_RIGHT ? Navigation26.RIGHT : -1;
        if (dir < 0) {
            return;
        }
        Menu26.keyboard = true;
        if (this.focus == LIST && !this.entries.isEmpty()) {
            // ObjectSelectionList.nextFocusPath: without a row, the selected or the first (the last going up); else
            // the next row up or down, and past the end, or across, out of the list without a selection
            if (this.selected == null) {
                this.setSelected(this.entries.get(dir == Navigation26.UP ? this.entries.size() - 1 : 0));
                return;
            }
            int i = this.entries.indexOf(this.selected);
            int delta = dir == Navigation26.UP ? -1 : dir == Navigation26.DOWN ? 1 : 0;
            if (delta != 0 && i + delta >= 0 && i + delta < this.entries.size()) {
                this.setSelected(this.entries.get(i + delta));
                return;
            }
            this.setSelected(null);
        }
        // what can take the focus after the list let go (Play and the others are inactive without a selection)
        List<Object> order = this.order();
        int next = Navigation26
            .arrow(this.rects(order), this.can(order), order.indexOf(this.focus), dir, this.width, this.height);
        if (next >= 0) {
            this.focusTo(order.get(next), dir != Navigation26.UP);
        }
    }

    /** The screen's elements in its order (SelectWorldScreen's: the search box, the list, the footer's buttons). */
    private List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(SEARCH);
        order.add(LIST);
        for (GuiButton b : this.buttons) {
            if (b instanceof Button26) {
                order.add(b);
            }
        }
        return order;
    }

    private List<int[]> rects(List<Object> order) {
        List<int[]> rects = new ArrayList<>();
        for (Object o : order) {
            if (o == SEARCH) {
                rects.add(new int[] { this.width / 2 - 100, 21, 200, 20 });
            } else if (o == LIST) {
                rects.add(new int[] { 0, this.top, this.width, this.bottom - this.top });
            } else {
                GuiButton b = (GuiButton) o;
                rects.add(new int[] { b.xPosition, b.yPosition, b.width, b.height });
            }
        }
        return rects;
    }

    /** nextFocusPath of each: the search box always, the list with rows, a button visible and active. */
    private boolean[] can(List<Object> order) {
        boolean[] can = new boolean[order.size()];
        for (int i = 0; i < can.length; i++) {
            Object o = order.get(i);
            can[i] = o == SEARCH || (o == LIST ? !this.entries.isEmpty()
                : ((GuiButton) o).visible && ((GuiButton) o).enabled);
        }
        return can;
    }

    /**
     * The focus moved to an element; into the list, its selected row (scrolled to) or the first (the last, going up).
     */
    private void focusTo(Object f, boolean down) {
        this.setFocus(f);
        if (f == LIST && !this.entries.isEmpty()) {
            this.setSelected(this.selected != null ? this.selected : this.entries.get(down ? 0 : this.entries.size() - 1));
        }
    }

    /** removed: the icons' textures go, and the keys stop repeating. */
    public void close() {
        Keyboard.enableRepeatEvents(false);
        this.releaseIcons();
    }

    private void releaseIcons() {
        for (ResourceLocation icon : this.icons) {
            WorldIcons.release(icon);
        }
        this.icons.clear();
        for (Entry e : this.all) {
            e.iconLoaded = false;
            e.icon = null;
        }
    }
}
