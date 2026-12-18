package com.futureold.client.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.ResourcePackListEntry;
import net.minecraft.client.resources.ResourcePackListEntryFound;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.futureold.mixins.early.client.AccessorResourcePackListEntry;

/**
 * 26.4's PackSelectionScreen over 1.7.10's resource packs screen (MixinGuiScreenResourcePacks), whose lists of rows
 * (available, selected: ResourcePackListEntry) stay the model and whose Open Pack Folder (2) and Done (1) stay its
 * own, made Button26 in the footer (150 each, 8 apart); Done applies 1.7.10's way, only when the selection changed,
 * and so does Escape (onClose commits). The header (4 + 9 + 4 + 9 + 4 + 15 + 4): the title, 1.7.10's folder line
 * where 26.4 asks to drop files (1.7.10 takes no dropped files), the search box (200 by 15: id, name or description;
 * focused when the screen opens). The lists (TransferableSelectionList: 200 wide, 15 either side of the middle,
 * rows 196 wide, 36 high, their title a row 13 high, bold and underlined): the pack's icon (32), its name (157 wide,
 * cut with ...) and two lines of its description in grey; over the hovered or the focused selected row the icon's
 * overlay with select, unselect, move up and move down (transferable_list sprites, highlighted under the mouse) does
 * what 1.7.10's arrows did; the selected row outlined (white while its list has the focus); Enter or Space moves it
 * to the other list, Shift with the arrows up or down moves it in its list. The pack folder is watched (Watcher: here
 * looked at once a second) and the lists reloaded a second after it changes.
 */
public final class Packs26 extends Screen26 {

    private static final int HEADER = 4 + 9 + 4 + 9 + 4 + 15 + 4, FOOTER = 33, LIST_WIDTH = 200, ROW = 36,
        TITLE_ROW = 13;
    private static final Object SEARCH = new Object();
    private static final ResourceLocation SELECT = sprite("select"), SELECT_HIGHLIGHTED = sprite("select_highlighted"),
        UNSELECT = sprite("unselect"), UNSELECT_HIGHLIGHTED = sprite("unselect_highlighted"),
        MOVE_UP = sprite("move_up"), MOVE_UP_HIGHLIGHTED = sprite("move_up_highlighted"),
        MOVE_DOWN = sprite("move_down"), MOVE_DOWN_HIGHLIGHTED = sprite("move_down_highlighted");

    private static ResourceLocation sprite(String name) {
        return Menu26.sprite("transferable_list/" + name);
    }

    /** One of the two lists: the rows of 1.7.10's list that the search leaves. */
    final class PackList {

        final boolean selectedList;
        final String title;
        final List<ResourcePackListEntry> shown = new ArrayList<>();
        ResourcePackListEntry selected;
        int x, top, bottom;
        double scroll;
        boolean dragging;
        int dragY;

        PackList(boolean selectedList, String title) {
            this.selectedList = selectedList;
            this.title = title;
        }

        List<ResourcePackListEntry> model() {
            return this.selectedList ? Packs26.this.selectedModel : Packs26.this.availableModel;
        }

        int contentHeight() {
            return TITLE_ROW + this.shown.size() * ROW + 4;
        }

        int maxScroll() {
            return Math.max(0, this.contentHeight() - (this.bottom - this.top));
        }

        boolean scrollbar() {
            return this.maxScroll() > 0;
        }

        void setScroll(double s) {
            this.scroll = Math.max(0.0D, Math.min(s, this.maxScroll()));
        }

        int rowY(int i) {
            return this.top + 2 - (int) this.scroll + TITLE_ROW + i * ROW;
        }

        int rowLeft() {
            return this.x + 2;
        }

        int rowWidth() {
            return 196 - (this.scrollbar() ? 6 : 0);
        }

        int scrollbarX() {
            return this.x + LIST_WIDTH - 6;
        }

        boolean over(int mx, int my) {
            return mx >= this.x && mx < this.x + LIST_WIDTH && my >= this.top && my < this.bottom;
        }

        /** The row under the mouse, or -1. */
        int rowAt(int mx, int my) {
            if (!this.over(mx, my) || mx < this.rowLeft() || mx >= this.rowLeft() + this.rowWidth()) {
                return -1;
            }
            for (int i = 0; i < this.shown.size(); i++) {
                int y = this.rowY(i);
                if (my >= y && my < y + ROW) {
                    return i;
                }
            }
            return -1;
        }

        /** scrollToEntry: the selected row into view. */
        void scrollTo(ResourcePackListEntry e) {
            int i = this.shown.indexOf(e);
            if (i < 0) {
                return;
            }
            int y = this.rowY(i);
            if (y < this.top) {
                this.setScroll(this.scroll - (this.top - y));
            } else if (y + ROW > this.bottom) {
                this.setScroll(this.scroll + (y + ROW - this.bottom));
            }
        }

        void select(ResourcePackListEntry e) {
            this.selected = e;
            if (e != null && Menu26.keyboard) {
                this.scrollTo(e);
            }
        }

        boolean canSelect(ResourcePackListEntry e) {
            return !this.selectedList && movable(e);
        }

        boolean canUnselect(ResourcePackListEntry e) {
            return this.selectedList && movable(e);
        }

        boolean canMoveUp(ResourcePackListEntry e) {
            List<ResourcePackListEntry> m = this.model();
            int i = m.indexOf(e);
            return this.selectedList && movable(e) && i > 0 && movable(m.get(i - 1));
        }

        boolean canMoveDown(ResourcePackListEntry e) {
            List<ResourcePackListEntry> m = this.model();
            int i = m.indexOf(e);
            return this.selectedList && movable(e) && i >= 0 && i < m.size() - 1 && movable(m.get(i + 1));
        }

        void draw(int mx, int my) {
            int h = this.bottom - this.top;
            Menu26.blit(
                Menu26.listBackground(),
                this.x,
                this.top,
                this.x + LIST_WIDTH,
                this.bottom + (int) this.scroll,
                LIST_WIDTH,
                h,
                32,
                32,
                1.0F);
            Menu26.scissor(this.x, this.top, this.x + LIST_WIDTH, this.bottom);
            int left = this.rowLeft(), width = this.rowWidth();
            String header = "\u00a7n\u00a7l" + this.title;
            int titleY = this.top + 2 - (int) this.scroll;
            Menu26.text(
                Packs26.this.font(),
                header,
                left + width / 2 - Packs26.this.font().getStringWidth(header) / 2,
                titleY + 2 + (TITLE_ROW - 4) / 2 - 4,
                0xFFFFFF,
                1.0F);
            boolean focused = Packs26.this.focus == this;
            int hovered = Menu26.keyboard ? -1 : this.rowAt(mx, my);
            for (int i = 0; i < this.shown.size(); i++) {
                int y = this.rowY(i);
                if (y + ROW < this.top || y > this.bottom) {
                    continue;
                }
                ResourcePackListEntry e = this.shown.get(i);
                if (e == this.selected) {
                    outline(left, y, width, focused ? 0xFFFFFFFF : 0xFF808080);
                } else if (i == hovered) {
                    outline(left, y, width, 0xFF808080);
                }
                this.drawRow(e, left + 2, y + 2, mx, my, i == hovered || e == this.selected && focused);
            }
            Menu26.endScissor();
            Menu26.blit(Menu26.headerSeparator(), this.x, this.top - 2, 0.0F, 0.0F, LIST_WIDTH, 2, 32, 2, 1.0F);
            Menu26.blit(Menu26.footerSeparator(), this.x, this.bottom, 0.0F, 0.0F, LIST_WIDTH, 2, 32, 2, 1.0F);
            if (this.scrollbar()) {
                int sh = Math.max(32, Math.min((int) ((float) (h * h) / this.contentHeight()), Math.max(h - 8, 32)));
                int sy = Math.max(this.top, (int) this.scroll * (h - sh) / this.maxScroll() + this.top);
                Menu26.scrollbar(this.scrollbarX(), this.top, h, sy, sh);
            }
        }

        /** PackEntry.extractContent at the content's corner. */
        private void drawRow(ResourcePackListEntry e, int cx, int cy, int mx, int my, boolean overlay) {
            AccessorResourcePackListEntry a = (AccessorResourcePackListEntry) e;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            a.futureold$bindIcon();
            GL11.glEnable(GL11.GL_BLEND);
            Menu26.quad(cx, cy, cx + 32, cy + 32, 0.0D, 0.0D, 1.0D, 1.0D);
            if (overlay && movable(e)) {
                Menu26.fill(cx, cy, cx + 32, cy + 32, 0xA0909090);
                int rx = mx - cx, ry = my - cy;
                boolean mouse = !Menu26.keyboard;
                if (this.canSelect(e)) {
                    boolean on = mouse && rx >= 0 && rx < 32 && ry >= 0 && ry < 32;
                    Menu26.sprite(on ? SELECT_HIGHLIGHTED : SELECT, cx, cy, 32, 32, 1.0F);
                } else {
                    if (this.canUnselect(e)) {
                        boolean on = mouse && rx >= 0 && rx < 16 && ry >= 0 && ry < 32;
                        Menu26.sprite(on ? UNSELECT_HIGHLIGHTED : UNSELECT, cx, cy, 32, 32, 1.0F);
                    }
                    if (this.canMoveUp(e)) {
                        boolean on = mouse && rx >= 16 && rx < 32 && ry >= 0 && ry < 16;
                        Menu26.sprite(on ? MOVE_UP_HIGHLIGHTED : MOVE_UP, cx, cy, 32, 32, 1.0F);
                    }
                    if (this.canMoveDown(e)) {
                        boolean on = mouse && rx >= 16 && rx < 32 && ry >= 16 && ry < 32;
                        Menu26.sprite(on ? MOVE_DOWN_HIGHLIGHTED : MOVE_DOWN, cx, cy, 32, 32, 1.0F);
                    }
                }
            }
            int max = 157 - (this.scrollbar() ? 6 : 0);
            String name = a.futureold$name();
            if (Packs26.this.font().getStringWidth(name) > max) {
                name = Packs26.this.font().trimStringToWidth(name, max - Packs26.this.font().getStringWidth("...")) + "...";
            }
            Menu26.text(Packs26.this.font(), name, cx + 32 + 2, cy + 1, 0xFFFFFF, 1.0F);
            @SuppressWarnings("unchecked")
            List<String> lines = Packs26.this.font()
                .listFormattedStringToWidth(a.futureold$description(), max);
            for (int i = 0; i < 2 && i < lines.size(); i++) {
                Menu26.text(Packs26.this.font(), lines.get(i), cx + 32 + 2, cy + 12 + i * 9, 0x808080, 1.0F);
            }
        }

        /** PackEntry.mouseClicked: the row selected, then what its overlay's part under the mouse does. */
        boolean click(int mx, int my) {
            int sx = this.scrollbarX();
            if (this.scrollbar() && mx >= sx && mx < sx + 6 && my >= this.top && my < this.bottom) {
                this.dragging = true;
                this.dragY = my;
                return true;
            }
            int i = this.rowAt(mx, my);
            if (i < 0) {
                return this.over(mx, my);
            }
            ResourcePackListEntry e = this.shown.get(i);
            Packs26.this.setFocus(this, false);
            this.select(e);
            if (!movable(e)) {
                return true;
            }
            int rx = mx - (this.rowLeft() + 2), ry = my - (this.rowY(i) + 2);
            if (this.canSelect(e) && rx >= 0 && rx < 32 && ry >= 0 && ry < 32) {
                Packs26.this.transfer(this, e);
            } else if (this.canUnselect(e) && rx >= 0 && rx < 16 && ry >= 0 && ry < 32) {
                Packs26.this.transfer(this, e);
            } else if (this.canMoveUp(e) && rx >= 16 && rx < 32 && ry >= 0 && ry < 16) {
                Packs26.this.move(this, e, -1);
            } else if (this.canMoveDown(e) && rx >= 16 && rx < 32 && ry >= 16 && ry < 32) {
                Packs26.this.move(this, e, 1);
            }
            return true;
        }

        void drag(int my) {
            if (!this.dragging) {
                return;
            }
            int dy = my - this.dragY;
            this.dragY = my;
            int h = this.bottom - this.top;
            int sh = Math.max(32, Math.min((int) ((float) (h * h) / this.contentHeight()), Math.max(h - 8, 32)));
            this.setScroll(this.scroll + dy * (double) Math.max(1, this.maxScroll()) / Math.max(1, h - sh));
        }
    }

    private static boolean movable(ResourcePackListEntry e) {
        return ((AccessorResourcePackListEntry) e).futureold$movable();
    }

    private static void outline(int x, int y, int w, int color) {
        Menu26.fill(x, y, x + w, y + ROW, color);
        Menu26.fill(x + 1, y + 1, x + w - 1, y + ROW - 1, 0xFF000000);
    }

    private final GuiScreenResourcePacks packs;
    final List<ResourcePackListEntry> availableModel, selectedModel;
    private final List<ResourcePackRepository.Entry> initial;
    private final PackList available, selectedList;
    private GuiTextField search;
    private GuiButton folder, done;
    private String watched;
    private int watchTicks, ticksToReload;

    @SuppressWarnings("unchecked")
    public Packs26(GuiScreenResourcePacks screen, List<?> available, List<?> selected) {
        super(screen);
        this.packs = screen;
        this.availableModel = (List<ResourcePackListEntry>) available;
        this.selectedModel = (List<ResourcePackListEntry>) selected;
        this.initial = this.chosen();
        this.available = new PackList(false, I18n.format("pack.available.title"));
        this.selectedList = new PackList(true, I18n.format("pack.selected.title"));
        this.watched = this.folderState();
    }

    /** The selected packs as 1.7.10's Done would apply them. */
    private List<ResourcePackRepository.Entry> chosen() {
        List<ResourcePackRepository.Entry> list = new ArrayList<>();
        for (ResourcePackListEntry e : this.selectedModel) {
            if (e instanceof ResourcePackListEntryFound) {
                list.add(((ResourcePackListEntryFound) e).func_148318_i());
            }
        }
        return list;
    }

    /** PackSelectionModel.commit only applies a change. */
    public boolean changed() {
        return !this.chosen()
            .equals(this.initial);
    }

    public void init(List<GuiButton> buttons, int width, int height, GuiButton folder, GuiButton done) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.folder = folder;
        this.done = done;
        String text = this.search == null ? "" : this.search.getText();
        this.search = new GuiTextField(this.font(), width / 2 - 100 + 4, 30 + 3, 200 - 8, 8);
        this.search.setEnableBackgroundDrawing(false);
        this.search.setText(text);
        Keyboard.enableRepeatEvents(true);
        this.available.x = width / 2 - 15 - LIST_WIDTH;
        this.selectedList.x = width / 2 + 15;
        for (PackList l : new PackList[] { this.available, this.selectedList }) {
            l.top = HEADER;
            l.bottom = height - FOOTER;
        }
        this.filter();
        // setInitialFocus(search)
        this.setFocus(SEARCH, false);
    }

    /** updateFilteredEntries: the rows whose name or description has the search. */
    private void filter() {
        String value = this.search.getText()
            .trim()
            .toLowerCase(Locale.ROOT);
        for (PackList l : new PackList[] { this.available, this.selectedList }) {
            l.shown.clear();
            for (ResourcePackListEntry e : l.model()) {
                AccessorResourcePackListEntry a = (AccessorResourcePackListEntry) e;
                if (value.isEmpty() || a.futureold$name()
                    .toLowerCase(Locale.ROOT)
                    .contains(value)
                    || a.futureold$description()
                        .toLowerCase(Locale.ROOT)
                        .contains(value)) {
                    l.shown.add(e);
                }
            }
            if (!l.shown.contains(l.selected)) {
                l.selected = null;
            }
            l.setScroll(l.scroll);
        }
    }

    /** select / unselect: to the top of the other list, which takes the focus with it selected. */
    void transfer(PackList from, ResourcePackListEntry e) {
        PackList to = from == this.available ? this.selectedList : this.available;
        from.model()
            .remove(e);
        to.model()
            .add(0, e);
        this.filter();
        if (to.shown.contains(e)) {
            this.setFocus(to, false);
            to.select(e);
            to.scrollTo(e);
        }
    }

    void move(PackList list, ResourcePackListEntry e, int by) {
        List<ResourcePackListEntry> m = list.model();
        int i = m.indexOf(e);
        m.remove(i);
        m.add(i + by, e);
        this.filter();
        list.select(e);
        list.scrollTo(e);
    }

    // ------------------------------------------------------------------ the pack folder (PackSelectionScreen.Watcher)

    private String folderState() {
        File dir = this.mc.getResourcePackRepository()
            .getDirResourcepacks();
        File[] files = dir.listFiles();
        if (files == null) {
            return "";
        }
        Arrays.sort(files);
        StringBuilder s = new StringBuilder();
        for (File f : files) {
            s.append(f.getName())
                .append(':')
                .append(f.lastModified())
                .append('/');
        }
        return s.toString();
    }

    @Override
    public void tick() {
        this.search.updateCursorCounter();
        if (++this.watchTicks >= 20) {
            this.watchTicks = 0;
            String now = this.folderState();
            if (!now.equals(this.watched)) {
                this.watched = now;
                this.ticksToReload = 20;
            }
        }
        if (this.ticksToReload > 0 && --this.ticksToReload == 0) {
            this.reload();
        }
    }

    /** reload: 1.7.10's lists again, the selection's order kept for the packs still there. */
    private void reload() {
        ResourcePackRepository repo = this.mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        List<?> all = repo.getRepositoryEntriesAll();
        List<ResourcePackListEntry> selected = new ArrayList<>();
        List<Object> kept = new ArrayList<>();
        for (ResourcePackListEntry e : this.selectedModel) {
            if (!(e instanceof ResourcePackListEntryFound)) {
                selected.add(e);
                continue;
            }
            ResourcePackRepository.Entry entry = ((ResourcePackListEntryFound) e).func_148318_i();
            int i = all.indexOf(entry);
            if (i >= 0) {
                kept.add(all.get(i));
                selected.add(new ResourcePackListEntryFound(this.packs, (ResourcePackRepository.Entry) all.get(i)));
            }
        }
        List<ResourcePackListEntry> available = new ArrayList<>();
        for (Object o : all) {
            if (!kept.contains(o)) {
                available.add(new ResourcePackListEntryFound(this.packs, (ResourcePackRepository.Entry) o));
            }
        }
        this.selectedModel.clear();
        this.selectedModel.addAll(selected);
        this.availableModel.clear();
        this.availableModel.addAll(available);
        this.available.selected = this.selectedList.selected = null;
        this.filter();
    }

    // ------------------------------------------------------------------ focus and input

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(SEARCH);
        order.add(this.available);
        order.add(this.selectedList);
        order.add(this.folder);
        order.add(this.done);
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        if (o == SEARCH) {
            return new int[] { this.width / 2 - 100, 30, 200, 15 };
        }
        if (o instanceof PackList) {
            PackList l = (PackList) o;
            return new int[] { l.x, l.top, LIST_WIDTH, l.bottom - l.top };
        }
        return super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        if (o == SEARCH) {
            return true;
        }
        if (o instanceof PackList) {
            return !((PackList) o).shown.isEmpty();
        }
        return super.can(o);
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (this.search != null) {
            this.search.setFocused(f == SEARCH);
        }
        // ObjectSelectionList.nextFocusPath: a list focused from the keyboard selects its first row
        if (f instanceof PackList && Menu26.keyboard) {
            PackList l = (PackList) f;
            if (l.selected == null && !l.shown.isEmpty()) {
                l.select(l.shown.get(0));
            }
        }
    }

    @Override
    public boolean key(char typed, int keyCode) {
        if (this.focus == SEARCH && keyCode != Keyboard.KEY_ESCAPE
            && keyCode != Keyboard.KEY_TAB
            && keyCode != Keyboard.KEY_UP
            && keyCode != Keyboard.KEY_DOWN) {
            String before = this.search.getText();
            this.search.textboxKeyTyped(typed, keyCode);
            if (!before.equals(this.search.getText())) {
                this.filter();
            }
            return true;
        }
        if (this.focus instanceof PackList) {
            PackList l = (PackList) this.focus;
            ResourcePackListEntry e = l.selected;
            if (e != null && (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER
                || keyCode == Keyboard.KEY_SPACE)) {
                Menu26.keyboard = true;
                if (l.canSelect(e) || l.canUnselect(e)) {
                    this.transfer(l, e);
                }
                return true;
            }
            if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN) {
                Menu26.keyboard = true;
                int by = keyCode == Keyboard.KEY_UP ? -1 : 1;
                if (e != null && this.shift()) {
                    if (by < 0 ? l.canMoveUp(e) : l.canMoveDown(e)) {
                        this.move(l, e, by);
                    }
                    return true;
                }
                int i = e == null ? (by > 0 ? 0 : l.shown.size() - 1) : l.shown.indexOf(e) + by;
                if (i >= 0 && i < l.shown.size()) {
                    l.select(l.shown.get(i));
                    return true;
                }
            }
        }
        return super.key(typed, keyCode);
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        int[] r = this.rect(SEARCH);
        if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) {
            this.setFocus(SEARCH, false);
            this.search.mouseClicked(
                Math.max(this.search.xPosition, Math.min(x, this.search.xPosition + this.search.width - 1)),
                this.search.yPosition,
                0);
            return true;
        }
        if (button == 0) {
            for (PackList l : new PackList[] { this.available, this.selectedList }) {
                if (l.over(x, y)) {
                    if (l.click(x, y) && !l.dragging) {
                        this.setFocus(l, false);
                    }
                    return true;
                }
            }
        }
        if (this.focus == SEARCH || this.focus instanceof PackList) {
            this.setFocus(null, false);
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void mouseReleased(int button) {
        if (button == 0) {
            this.available.dragging = this.selectedList.dragging = false;
        }
    }

    @Override
    public void mouseDragged(int x, int y) {
        this.available.drag(y);
        this.selectedList.drag(y);
    }

    @Override
    public void mouseScrolled(int x, int y, int wheel) {
        for (PackList l : new PackList[] { this.available, this.selectedList }) {
            if (wheel != 0 && l.over(x, y)) {
                l.setScroll(l.scroll - Integer.signum(wheel) * (ROW / 2));
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        this.title(I18n.format("resourcePack.title"), 4);
        String info = I18n.format("resourcePack.folderInfo");
        Menu26.text(this.font(), info, (this.width - this.font().getStringWidth(info)) / 2, 17, 0xAAAAAA, 1.0F);
        this.drawSearch(mouseX, mouseY);
        this.available.draw(mouseX, mouseY);
        this.selectedList.draw(mouseX, mouseY);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** EditBox (15 high): text_field, highlighted while focused or hovered, the text 4 in, the hint while empty. */
    private void drawSearch(int mouseX, int mouseY) {
        int[] r = this.rect(SEARCH);
        boolean hovered = mouseX >= r[0] && mouseY >= r[1] && mouseX < r[0] + r[2] && mouseY < r[1] + r[3];
        boolean highlighted = this.focus == SEARCH || !Menu26.keyboard && hovered;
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
            Menu26.text(this.font(), I18n.format("gui.packSelection.search"), r[0] + 4, r[1] + 3, 0xAAAAAA, 1.0F);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** onClose commits: Done (1.7.10's, with its events). */
    @Override
    protected void onEscape() {
        this.press(this.done);
    }

    @Override
    public void close() {
        Keyboard.enableRepeatEvents(false);
    }
}
