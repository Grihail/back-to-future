package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityList;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatFileWriter;
import net.minecraft.stats.StatList;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * 26.4's statistics screen (StatsScreen) over 1.7.10's GuiStats (MixinGuiStats: its request for the statistics, their
 * arrival and Done, id 0, stay 1.7.10's). A tab bar (MenuTabBar: 24 high, three tabs as wide as min(400, width) - 28
 * shared, even, centered, over tab_header_background): General, Items and Mobs; the footer's Done (200); each tab's
 * list (rows 280 wide, no background or separators of its own) between them. Until the statistics come, General is
 * the only active tab and the area shows LoadingDotsWidget; then General lists the general statistics by name
 * (selectable), Items the items with a statistic (ItemStatisticsList: a header of sorting buttons, one column of each
 * statistic 1.7.10 keeps — mined, broken, crafted, used), Mobs the mobs killed or killed by (selectable); a tab with
 * nothing to show is inactive (gui.stats.none_found). Ctrl+Tab and Ctrl+1–3 change the tab.
 */
public final class Stats26 extends Screen26 {

    private static final int TAB_BAR = 24, FOOTER = 33, TAB_COUNT = 3, ROW_WIDTH = 280;
    private static final Object TABS = new Object();
    private static final String[] DOTS = { "O o o", "o O o", "o o O", "o O o" };
    private static final String[] TAB_KEYS = { "stat.generalButton", "stat.itemsButton", "stat.mobsButton" };
    private static final RenderItem ITEMS = new RenderItem();
    /** The item list's columns: block_mined, item_broken, item_crafted, item_used. */
    private static final ResourceLocation[] COLUMN_ICONS = { Menu26.STAT_BLOCK_MINED, Menu26.STAT_ITEM_BROKEN,
        Menu26.STAT_ITEM_CRAFTED, Menu26.STAT_ITEM_USED };
    private static final String[] COLUMN_KEYS = { "stat.mined", "stat.depleted", "stat.crafted", "stat.used" };

    private final GuiScreen parent;
    private final StatFileWriter writer;
    private Button26 done;
    private int tabX, tabWidth, tab;
    private boolean loaded;
    private SelectList26 general, items, mobs;
    /** The item rows in their id order (an unsorted list). */
    private final List<ItemRow> itemRows = new ArrayList<>();
    private int sortColumn = -1, sortOrder;

    public Stats26(GuiScreen screen, GuiScreen parent, StatFileWriter writer) {
        super(screen);
        this.parent = parent;
        this.writer = writer;
    }

    /** initGui's end: the tabs' places, Done (id 0, 1.7.10's action), the lists' bounds once they are made. */
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        int tabsWidth = Math.min(400, width) - 28;
        this.tabWidth = roundToward(tabsWidth / TAB_COUNT, 2);
        this.tabX = roundToward((width - tabsWidth) / 2, 2);
        this.done = new Button26(0, width / 2 - 100, height - 27, 200, 20, I18n.format("gui.done"));
        buttons.add(this.done);
        if (this.loaded) {
            this.layoutLists();
        }
        this.initFocus();
    }

    /** Mth.roundToward: up to a multiple. */
    private static int roundToward(int value, int factor) {
        return (value + factor - 1) / factor * factor;
    }

    /** onStatsUpdated (1.7.10's func_146509_g): the lists made once, the tabs with nothing inactive. */
    public void loaded() {
        if (!this.loaded) {
            this.loaded = true;
            this.build();
        }
        this.layoutLists();
        if (!this.active(this.tab)) {
            this.tab = 0;
        }
    }

    private void layoutLists() {
        for (SelectList26 l : new SelectList26[] { this.general, this.items, this.mobs }) {
            l.setBounds(this.width, TAB_BAR, this.height - FOOTER);
        }
    }

    private boolean positive(StatBase stat) {
        return stat != null && this.writer.writeStat(stat) > 0;
    }

    private void build() {
        this.general = new SelectList26(14, ROW_WIDTH);
        this.general.selectable = true;
        List<StatBase> stats = new ArrayList<>(StatList.generalStats);
        stats.sort(
            Comparator.comparing(
                s -> s.func_150951_e()
                    .getUnformattedText()));
        for (StatBase s : stats) {
            this.general.entries.add(new GeneralRow(s));
        }

        this.items = new SelectList26(22, ROW_WIDTH);
        Set<Item> set = new LinkedHashSet<>();
        for (int id = 0; id < StatList.objectBreakStats.length; id++) {
            Item item = Item.getItemById(id);
            if (item != null && (this.positive(StatList.objectBreakStats[id])
                || this.positive(StatList.objectCraftStats[id])
                || this.positive(StatList.objectUseStats[id]))) {
                set.add(item);
            }
        }
        for (int id = 0; id < StatList.mineBlockStatArray.length; id++) {
            if (this.positive(StatList.mineBlockStatArray[id])) {
                Item item = Item.getItemFromBlock(Block.getBlockById(id));
                if (item != null) {
                    set.add(item);
                }
            }
        }
        List<Item> sorted = new ArrayList<>(set);
        sorted.sort(Comparator.comparingInt(Item::getIdFromItem));
        for (Item item : sorted) {
            this.itemRows.add(new ItemRow(item));
        }
        if (!this.itemRows.isEmpty()) {
            this.items.entries.add(new HeaderRow());
            this.items.entries.addAll(this.itemRows);
        }

        this.mobs = new SelectList26(36, ROW_WIDTH);
        this.mobs.selectable = true;
        for (EntityList.EntityEggInfo info : EntityList.entityEggs.values()) {
            if (this.positive(info.field_151512_d) || this.positive(info.field_151513_e)) {
                this.mobs.entries.add(new MobRow(info));
            }
        }
    }

    private SelectList26 list(int tab) {
        return tab == 0 ? this.general : tab == 1 ? this.items : this.mobs;
    }

    /** The shown tab's list, none until the statistics come. */
    private SelectList26 current() {
        return this.loaded ? this.list(this.tab) : null;
    }

    /** A tab with nothing to show is inactive; General never is. */
    private boolean active(int tab) {
        return tab == 0 || this.loaded && !this.list(tab).entries.isEmpty();
    }

    /** TabNavigationBar.selectTab, with TabManager's click when it changes. */
    private void selectTab(int index, boolean sound) {
        if (index == this.tab || !this.active(index)) {
            return;
        }
        if (sound) {
            this.click();
        }
        if (this.focus instanceof SelectList26) {
            this.setFocus(null, false);
        }
        this.tab = index;
    }

    private void click() {
        this.mc.getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
    }

    /** The next active tab from the shown one in a direction, wrapping when asked; -1 when none. */
    private int nextTab(int dir, boolean wrap) {
        for (int i = 1; i < TAB_COUNT; i++) {
            int j = this.tab + dir * i;
            if (wrap) {
                j = Math.floorMod(j, TAB_COUNT);
            } else if (j < 0 || j >= TAB_COUNT) {
                return -1;
            }
            if (this.active(j)) {
                return j;
            }
        }
        return -1;
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(TABS);
        SelectList26 list = this.current();
        if (list != null) {
            order.add(list);
        }
        for (GuiButton b : this.buttons) {
            if (!(b instanceof Button26) && b.visible) {
                order.add(b); // other mods' buttons
            }
        }
        order.add(this.done);
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        if (o == TABS) {
            return new int[] { this.tabX + this.tab * this.tabWidth, 0, this.tabWidth, TAB_BAR };
        }
        if (o instanceof SelectList26) {
            SelectList26 l = (SelectList26) o;
            return new int[] { l.rowLeft(), l.top, l.rowWidth, l.bottom - l.top };
        }
        return super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        if (o == TABS) {
            return true;
        }
        if (o instanceof SelectList26) {
            return !((SelectList26) o).entries.isEmpty();
        }
        return super.can(o);
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (this.loaded) {
            for (int i = 0; i < TAB_COUNT; i++) {
                SelectList26 l = this.list(i);
                l.focused = l == f;
                if (l == f && l.selectable && l.getSelected() == null && Menu26.keyboard && !l.entries.isEmpty()) {
                    l.setSelected(l.entries.get(0));
                    l.ensureVisible(l.getSelected());
                }
            }
        }
    }

    @Override
    protected boolean keyFocused(char typed, int keyCode) {
        if (this.focus instanceof SelectList26) {
            return ((SelectList26) this.focus).key(keyCode);
        }
        return super.keyFocused(typed, keyCode);
    }

    /** The tab bar's Ctrl+Tab and Ctrl+1–3 first, the arrows on the focused tabs, then the screen's focus keys. */
    @Override
    public boolean key(char typed, int keyCode) {
        if (this.control()) {
            int index = -1;
            if (keyCode == Keyboard.KEY_TAB) {
                index = this.nextTab(this.shift() ? -1 : 1, true);
            } else if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_0) {
                index = Math.min(Math.floorMod(keyCode - Keyboard.KEY_1, 10), TAB_COUNT - 1);
                if (!this.active(index)) {
                    index = -1;
                }
            }
            if (keyCode == Keyboard.KEY_TAB || index >= 0) {
                Menu26.keyboard = true;
                if (index >= 0) {
                    this.selectTab(index, true);
                }
                return true;
            }
        }
        if (this.focus == TABS && (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT)) {
            Menu26.keyboard = true;
            int index = this.nextTab(keyCode == Keyboard.KEY_RIGHT ? 1 : -1, false);
            if (index >= 0) {
                this.selectTab(index, true);
            }
            return true;
        }
        return super.key(typed, keyCode);
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        if (button == 0 && y >= 0 && y < TAB_BAR) {
            for (int i = 0; i < TAB_COUNT; i++) {
                int left = this.tabX + i * this.tabWidth;
                if (x >= left && x < left + this.tabWidth) {
                    if (this.active(i)) {
                        this.setFocus(TABS, false);
                        this.selectTab(i, true);
                    }
                    return true;
                }
            }
        }
        SelectList26 list = this.current();
        if (list != null && list.mouseClicked(x, y, button)) {
            this.setFocus(list, false);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void mouseReleased(int button) {
        SelectList26 list = this.current();
        if (list != null) {
            list.mouseReleased(button);
        }
    }

    @Override
    public void mouseDragged(int x, int y) {
        SelectList26 list = this.current();
        if (list != null) {
            list.mouseDragged(x, y);
        }
    }

    @Override
    public void mouseScrolled(int x, int y, int wheel) {
        SelectList26 list = this.current();
        if (list != null) {
            list.mouseScrolled(x, y, wheel);
        }
    }

    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.parent);
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, TAB_BAR);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Menu26.blit(Menu26.TAB_HEADER_BACKGROUND, 0, 0, 0.0F, 0.0F, this.width, TAB_BAR, 16, 16, 1.0F);
        this.drawTabs(mouseX, mouseY);
        Menu26.blit(Menu26.FOOTER_SEPARATOR, 0, this.height - FOOTER, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        SelectList26 list = this.current();
        if (list != null) {
            list.draw(mouseX, mouseY);
        } else {
            // LoadingDotsWidget (28 high, 30 under it) centered in the tab's area
            int top = TAB_BAR + (this.height - FOOTER - TAB_BAR - 58) / 2;
            String text = I18n.format("multiplayer.downloadingStats");
            String dots = DOTS[(int) (net.minecraft.client.Minecraft.getSystemTime() / 300L % DOTS.length)];
            Menu26.text(this.font(), text, (this.width - this.font().getStringWidth(text)) / 2, top + 2, 0xFFFFFF, 1.0F);
            Menu26.text(this.font(), dots, (this.width - this.font().getStringWidth(dots)) / 2, top + 17, 0x808080, 1.0F);
        }
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** MenuTabBar: the header separator beside the tabs, the tabs (TabButton; inactive ones grey). */
    private void drawTabs(int mouseX, int mouseY) {
        int right = this.tabX + TAB_COUNT * this.tabWidth;
        Menu26.blit(Menu26.HEADER_SEPARATOR, 0, TAB_BAR - 2, 0.0F, 0.0F, this.tabX, 2, 32, 2, 1.0F);
        Menu26.blit(Menu26.HEADER_SEPARATOR, right, TAB_BAR - 2, 0.0F, 0.0F, this.width - right, 2, 32, 2, 1.0F);
        for (int i = 0; i < TAB_COUNT; i++) {
            String title = I18n.format(TAB_KEYS[i]);
            int x = this.tabX + i * this.tabWidth;
            boolean active = this.active(i);
            boolean selected = i == this.tab;
            boolean hovered = mouseX >= x && mouseY >= 0 && mouseX < x + this.tabWidth && mouseY < TAB_BAR;
            Cursors26.widget(hovered, active);
            boolean highlighted = Menu26.keyboard ? this.focus == TABS && selected : hovered;
            Menu26.nineSlice(
                selected ? highlighted ? Menu26.TAB_SELECTED_HIGHLIGHTED : Menu26.TAB_SELECTED
                    : highlighted ? Menu26.TAB_HIGHLIGHTED : Menu26.TAB,
                130,
                24,
                2,
                2,
                2,
                0,
                x,
                0,
                this.tabWidth,
                TAB_BAR,
                1.0F,
                false);
            if (selected) {
                Menu26.blit(Menu26.MENU_BACKGROUND, x + 2, 2, 0.0F, 0.0F, this.tabWidth - 4, TAB_BAR - 2, 32, 32, 1.0F);
                int w = Math.min(this.font().getStringWidth(title), this.tabWidth - 4);
                int left = x + (this.tabWidth - w) / 2;
                Menu26.fill(left, TAB_BAR - 2, left + w, TAB_BAR - 1, active ? 0xFFFFFFFF : 0xFFA0A0A0);
            }
            Menu26.scrollingText(
                this.font(),
                title,
                x + 1,
                x + this.tabWidth - 1,
                selected ? 0 : 3,
                TAB_BAR,
                active ? 0xFFFFFF : 0xA0A0A0,
                1.0F);
            if (hovered && !active) {
                this.setTooltip(I18n.format("gui.stats.none_found"), null, false);
            }
        }
    }

    /** Right-aligned text ending at x. */
    private void right(String s, int x, int y, int rgb) {
        Menu26.text(this.font(), s, x - this.font().getStringWidth(s), y, rgb, 1.0F);
    }

    private static boolean in(int x, int y, int left, int top, int w, int h) {
        return x >= left && y >= top && x < left + w && y < top + h;
    }

    /** GeneralStatisticsList's row: the name, the value at the right. */
    private final class GeneralRow extends SelectList26.Entry {

        private final StatBase stat;
        private final String name;

        GeneralRow(StatBase stat) {
            this.stat = stat;
            this.name = stat.func_150951_e()
                .getUnformattedText();
        }

        @Override
        protected void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered) {
            int color = index % 2 == 0 ? 0xFFFFFF : 0xBABABA;
            int ty = y + h / 2 - 4;
            Menu26.text(Stats26.this.font(), this.name, x + 2, ty, color, 1.0F);
            Stats26.this.right(this.stat.func_75968_a(Stats26.this.writer.writeStat(this.stat)), x + w - 4, ty, color);
        }
    }

    /** ItemStatisticsList's columns: 75 + 40 per column right of the content. */
    private static int columnX(int column) {
        return 75 + 40 * column;
    }

    /** An item's statistic of a column (mined: its block's), null when it has none. */
    private static StatBase stat(Item item, int column) {
        if (column == 0) {
            Block block = Block.getBlockFromItem(item);
            return block == null || block == Blocks.air ? null : StatList.mineBlockStatArray[Block.getIdFromBlock(block)];
        }
        int id = Item.getIdFromItem(item);
        StatBase[] stats = column == 1 ? StatList.objectBreakStats
            : column == 2 ? StatList.objectCraftStats : StatList.objectUseStats;
        return id >= 0 && id < stats.length ? stats[id] : null;
    }

    /** ItemRowComparator: by the column's value (-1 for no block in the mined one), then by id, times the order. */
    private int compare(ItemRow a, ItemRow b) {
        int k1 = this.key(a.item), k2 = this.key(b.item);
        return k1 == k2 ? this.sortOrder * Integer.compare(Item.getIdFromItem(a.item), Item.getIdFromItem(b.item))
            : this.sortOrder * Integer.compare(k1, k2);
    }

    private int key(Item item) {
        if (this.sortColumn == 0) {
            Block block = Block.getBlockFromItem(item);
            if (block == null || block == Blocks.air) {
                return -1;
            }
        }
        StatBase stat = stat(item, this.sortColumn);
        return stat == null ? 0 : this.writer.writeStat(stat);
    }

    /** sortByColumn: a new column descending, then ascending, then unsorted (the id order). */
    private void sortBy(int column) {
        if (column != this.sortColumn) {
            this.sortColumn = column;
            this.sortOrder = -1;
        } else if (this.sortOrder == -1) {
            this.sortOrder = 1;
        } else {
            this.sortColumn = -1;
            this.sortOrder = 0;
        }
        List<ItemRow> rows = new ArrayList<>(this.itemRows);
        if (this.sortColumn >= 0) {
            rows.sort(this::compare);
        }
        List<SelectList26.Entry> entries = this.items.entries;
        entries.subList(1, entries.size())
            .clear();
        entries.addAll(rows);
    }

    /** The item list's header: a button of each column (its icon, the sort arrow beside the sorted one). */
    private final class HeaderRow extends SelectList26.Entry {

        @Override
        protected void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered) {
            for (int c = 0; c < COLUMN_ICONS.length; c++) {
                int bx = x + columnX(c) - 18, by = y + 1;
                Menu26.sprite(Menu26.STAT_HEADER, bx, by, 18, 18, 1.0F);
                Menu26.sprite(COLUMN_ICONS[c], bx, by, 18, 18, 1.0F);
                if (Stats26.this.sortColumn == c) {
                    Menu26.sprite(
                        Stats26.this.sortOrder == 1 ? Menu26.STAT_SORT_UP : Menu26.STAT_SORT_DOWN,
                        x + columnX(c) - 36,
                        by,
                        18,
                        18,
                        1.0F);
                }
                boolean over = list.over(mouseX, mouseY) && in(mouseX, mouseY, bx, by, 18, 18);
                Cursors26.widget(over, true);
                if (over) {
                    Stats26.this.setTooltip(I18n.format(COLUMN_KEYS[c]), new int[] { bx, by, 18, 18 }, false);
                }
            }
        }

        @Override
        protected boolean mouseClicked(SelectList26 list, int index, int x, int y, int w, int h, int mouseX,
            int mouseY, int button) {
            if (button == 0) {
                for (int c = 0; c < COLUMN_ICONS.length; c++) {
                    if (in(mouseX, mouseY, x + columnX(c) - 18, y + 1, 18, 18)) {
                        Stats26.this.click();
                        Stats26.this.sortBy(c);
                        return true;
                    }
                }
            }
            return true;
        }
    }

    /** ItemStatisticsList's row: the item in its slot (its name over it), a value per column. */
    private final class ItemRow extends SelectList26.Entry {

        private final Item item;
        private final ItemStack stack;

        ItemRow(Item item) {
            this.item = item;
            this.stack = new ItemStack(item, 1, 0);
        }

        @Override
        protected void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered) {
            Menu26.sprite(Menu26.SLOT, x, y, 18, 18, 1.0F);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            ITEMS.renderItemIntoGUI(
                Stats26.this.font(),
                Stats26.this.mc.getTextureManager(),
                this.stack,
                x + 1,
                y + 1);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            int color = (index - 1) % 2 == 0 ? 0xFFFFFF : 0xBABABA;
            int ty = y + h / 2 - 4;
            for (int c = 0; c < COLUMN_ICONS.length; c++) {
                StatBase stat = stat(this.item, c);
                String s = stat == null ? I18n.format("stats.none")
                    : stat.func_75968_a(Stats26.this.writer.writeStat(stat));
                Stats26.this.right(s, x + columnX(c), ty, color);
            }
            if (hovered && in(mouseX, mouseY, x, y, 18, 18)) {
                Stats26.this.setTooltip(this.stack.getDisplayName(), null, false);
            }
        }
    }

    /** MobsStatisticsList's row: the mob's name, how often it was killed and killed the player. */
    private final class MobRow extends SelectList26.Entry {

        private final EntityList.EntityEggInfo info;
        private final String name;

        MobRow(EntityList.EntityEggInfo info) {
            this.info = info;
            this.name = I18n.format("entity." + EntityList.getStringFromID(info.spawnedID) + ".name");
        }

        @Override
        protected void draw(SelectList26 list, int index, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean hovered) {
            int kills = Stats26.this.writer.writeStat(this.info.field_151512_d);
            int killedBy = Stats26.this.writer.writeStat(this.info.field_151513_e);
            String k = kills > 0 ? I18n.format("stat.entityKills", kills, this.name)
                : I18n.format("stat.entityKills.none", this.name);
            String d = killedBy > 0 ? I18n.format("stat.entityKilledBy", this.name, killedBy)
                : I18n.format("stat.entityKilledBy.none", this.name);
            Menu26.text(Stats26.this.font(), this.name, x + 2, y + 1, 0xFFFFFF, 1.0F);
            Menu26.text(Stats26.this.font(), k, x + 12, y + 11, kills > 0 ? 0xBABABA : 0x808080, 1.0F);
            Menu26.text(Stats26.this.font(), d, x + 12, y + 20, killedBy > 0 ? 0xBABABA : 0x808080, 1.0F);
        }
    }
}
