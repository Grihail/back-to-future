package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldType;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * 26.4's world creation screen (CreateWorldScreen) over 1.7.10's GuiCreateWorld (MixinGuiCreateWorld): its state,
 * buttons, ids and actions stay; 1.7.10's "more world options" is which tab is shown. A tab bar (MenuTabBar: 24 high,
 * tabs as wide as min(400, width) - 28 shared, even, centered, over tab_header_background) with Game and World — no
 * More: game rules, data packs and experiments 1.7.10 has not; the footer's Create and Cancel (150 wide, 8 apart);
 * each tab's grid in the area between them (GridLayoutTab: centered, a sixth of the free height above). Game: World
 * Name (the box has the focus when the screen opens, its tooltip the save folder), Game Mode, Difficulty (the new
 * world's own, com.futureold.WorldDifficulty; hard and inactive in hardcore) and Allow Cheats, 210 wide; World: World
 * Type (1.7.10's drop-down list of types, client/WorldTypeMenu) and Customize, 150 wide 10 apart, Seed (308) and the
 * switches (SwitchGrid: label left, ON/OFF 44 wide right) Generate Structures and Bonus Chest. Ctrl+Tab and Ctrl+1–9
 * change the tab, Enter creates the world unless a button has the focus.
 */
public final class CreateWorld26 extends Screen26 {

    /** The difficulty button's id, which 1.7.10's screen has none of. */
    public static final int DIFFICULTY = 0x26D1F;

    private static final int TAB_BAR = 24, FOOTER = 33, CONTENT_HEIGHT = 117;
    private static final Object TABS = new Object(), NAME = new Object(), SEED = new Object();

    private final CreateWorldHost host;
    public GuiTextField name, seed;
    private Button26 create, cancel, gameMode, difficulty, commands, type, customize, structures, bonus;
    private GuiButton more;
    private int tabX, tabWidth, gameX, worldX, top;

    public CreateWorld26(GuiCreateWorld screen) {
        super(screen);
        this.host = (CreateWorldHost) screen;
    }

    private boolean worldTab() {
        return this.host.futureold$moreOptions();
    }

    /**
     * initGui's end: 1.7.10's buttons made 26.4's at their places in their tabs (the screen points its fields at
     * them), the difficulty button added, the text boxes 26.4's (text 4 in, no background of their own).
     */
    public void init(List<GuiButton> buttons, int width, int height, GuiTextField oldName, GuiTextField oldSeed) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        int tabsWidth = Math.min(400, width) - 28;
        this.tabWidth = roundToward(tabsWidth / 2, 2);
        this.tabX = roundToward((width - tabsWidth) / 2, 2);
        int area = height - FOOTER - TAB_BAR;
        this.top = TAB_BAR + (int) ((area - CONTENT_HEIGHT) * (1.0F / 6.0F));
        this.gameX = (int) ((width - 210) * 0.5F);
        this.worldX = (int) ((width - 310) * 0.5F);
        int gx = this.gameX, wx = this.worldX, y = this.top;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.getClass() != GuiButton.class) {
                continue;
            }
            Button26 n;
            switch (b.id) {
                case 0:
                    n = this.create = Button26.of(b, width / 2 - 154, height - FOOTER + 6, 150);
                    break;
                case 1:
                    n = this.cancel = Button26.of(b, width / 2 + 4, height - FOOTER + 6, 150);
                    break;
                case 2:
                    n = this.gameMode = Button26.of(b, gx, y + 41, 210);
                    break;
                case 3:
                    this.more = b;
                    continue;
                case 4:
                    n = this.structures = Button26.of(b, wx + 266, y + 73, 44);
                    break;
                case 5:
                    n = this.type = Button26.of(b, wx, y, 150);
                    break;
                case 6:
                    n = this.commands = Button26.of(b, gx, y + 97, 210);
                    break;
                case 7:
                    n = this.bonus = Button26.of(b, wx + 266, y + 97, 44);
                    break;
                case 8:
                    n = this.customize = Button26.of(b, wx + 160, y, 150);
                    break;
                default:
                    continue;
            }
            buttons.set(i, n);
        }
        this.difficulty = new Button26(DIFFICULTY, gx, y + 69, 210, 20, "");
        buttons.add(this.difficulty);
        this.name = box(gx + 1, y + 13, 208, oldName);
        this.seed = box(wx, y + 41, 308, oldSeed);
        // GameTab: setInitialFocus(nameEdit)
        this.setFocus(this.worldTab() ? null : NAME, false);
    }

    private GuiTextField box(int x, int y, int width, GuiTextField old) {
        GuiTextField box = new GuiTextField(this.font(), x + 4, y + 6, width - 8, 8);
        box.setEnableBackgroundDrawing(false);
        box.setText(old.getText());
        return box;
    }

    /** Mth.roundToward: up to a multiple. */
    private static int roundToward(int value, int factor) {
        return (value + factor - 1) / factor * factor;
    }

    /** The tab's buttons shown (after 1.7.10's func_146316_a); Customize shown in World, active when it can. */
    public void showTab() {
        if (this.gameMode == null) {
            return;
        }
        boolean world = this.worldTab();
        this.gameMode.visible = this.difficulty.visible = this.commands.visible = !world;
        this.type.visible = this.customize.visible = this.structures.visible = this.bonus.visible = world;
        if (this.more != null) {
            this.more.visible = false;
        }
        this.refresh();
    }

    /** The buttons' labels, tooltips and activity from the screen's state (after 1.7.10's func_146319_h). */
    public void refresh() {
        if (this.gameMode == null) {
            return;
        }
        boolean hardcore = this.host.futureold$hardcore();
        String mode = this.host.futureold$gameMode();
        this.gameMode.displayString = value("selectWorld.gameMode", I18n.format("selectWorld.gameMode." + mode));
        this.gameMode.tooltip = I18n.format("selectWorld.gameMode." + mode + ".info");
        EnumDifficulty d = hardcore ? EnumDifficulty.HARD : this.host.futureold$difficulty();
        this.difficulty.displayString = value("options.difficulty", I18n.format(d.getDifficultyResourceKey()));
        this.difficulty.tooltip = I18n.format(d.getDifficultyResourceKey() + ".info");
        this.difficulty.enabled = !hardcore;
        this.commands.displayString = value(
            "futureold.selectWorld.allowCommands",
            onOff(this.host.futureold$commands() && !hardcore));
        this.commands.tooltip = I18n.format("futureold.selectWorld.allowCommands.info");
        this.commands.enabled = !hardcore;
        WorldType worldType = WorldType.worldTypes[this.host.futureold$worldType()];
        this.type.displayString = value("futureold.selectWorld.mapType", I18n.format(worldType.getTranslateName()));
        this.type.tooltip = worldType.showWorldInfoNotice() ? I18n.format(worldType.func_151359_c()) : null;
        this.customize.enabled = worldType.isCustomizable();
        this.structures.displayString = onOff(this.host.futureold$structures());
        this.structures.tooltip = I18n.format("futureold.selectWorld.mapFeatures.info");
        this.bonus.displayString = onOff(this.host.futureold$bonusChest() && !hardcore);
        this.bonus.enabled = !hardcore;
        if (this.focus instanceof GuiButton && !this.can(this.focus)) {
            this.setFocus(null, false);
        }
    }

    private static String value(String key, String value) {
        return I18n.format("options.generic_value", I18n.format(key), value);
    }

    private static String onOff(boolean on) {
        return I18n.format(on ? "options.on" : "options.off");
    }

    /** The difficulty button pressed: the next difficulty. */
    public void cycleDifficulty() {
        EnumDifficulty d = this.host.futureold$difficulty();
        this.host.futureold$setDifficulty(EnumDifficulty.getDifficultyEnum((d.getDifficultyId() + 1) & 3));
        this.refresh();
    }

    /** TabNavigationBar.selectTab, with TabManager's click when it changes. */
    private void selectTab(int index, boolean sound) {
        boolean world = index == 1;
        if (world == this.worldTab()) {
            return;
        }
        if (sound) {
            this.mc.getSoundHandler()
                .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
        }
        if (this.focus != TABS && this.focus != this.create && this.focus != this.cancel) {
            this.setFocus(null, false);
        }
        this.host.futureold$showMoreOptions(world);
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(TABS);
        if (this.worldTab()) {
            order.add(this.type);
            order.add(this.customize);
            order.add(SEED);
            order.add(this.structures);
            order.add(this.bonus);
        } else {
            order.add(NAME);
            order.add(this.gameMode);
            order.add(this.difficulty);
            order.add(this.commands);
        }
        for (GuiButton b : this.buttons) {
            if (!(b instanceof Button26) && b != this.more && b.visible) {
                order.add(b); // other mods' buttons
            }
        }
        order.add(this.create);
        order.add(this.cancel);
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        if (o == TABS) {
            return new int[] { this.tabX + (this.worldTab() ? this.tabWidth : 0), 0, this.tabWidth, TAB_BAR };
        }
        if (o == NAME) {
            return new int[] { this.gameX + 1, this.top + 13, 208, 20 };
        }
        if (o == SEED) {
            return new int[] { this.worldX, this.top + 41, 308, 20 };
        }
        return super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        if (o == TABS) {
            return true;
        }
        if (o == NAME) {
            return !this.worldTab();
        }
        if (o == SEED) {
            return this.worldTab();
        }
        return super.can(o);
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (this.name != null) {
            this.name.setFocused(f == NAME);
            this.seed.setFocused(f == SEED);
        }
    }

    private static boolean over(int[] r, int x, int y) {
        return x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3];
    }

    /**
     * CreateWorldScreen.keyPressed: the tab bar's Ctrl+Tab and Ctrl+1–9 first; a text box takes what it edits (1.7.10
     * types it; its Enter creates the world); then the screen's focus keys. Escape goes back.
     */
    @Override
    public boolean key(char typed, int keyCode) {
        if (this.control()) {
            int index = -1;
            if (keyCode == Keyboard.KEY_TAB) {
                index = this.worldTab() ? 0 : 1;
            } else if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_0) {
                index = Math.min(Math.floorMod(keyCode - Keyboard.KEY_1, 10), 1);
            }
            if (index >= 0) {
                Menu26.keyboard = true;
                this.selectTab(index, true);
                return true;
            }
        }
        if ((this.focus == NAME || this.focus == SEED) && keyCode != Keyboard.KEY_ESCAPE
            && keyCode != Keyboard.KEY_TAB
            && keyCode != Keyboard.KEY_UP
            && keyCode != Keyboard.KEY_DOWN) {
            return false;
        }
        if (this.focus == TABS && (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT)) {
            Menu26.keyboard = true;
            this.selectTab(keyCode == Keyboard.KEY_RIGHT ? 1 : 0, true);
            return true;
        }
        return super.key(typed, keyCode);
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        if (button == 0 && y >= 0 && y < TAB_BAR) {
            for (int i = 0; i < 2; i++) {
                int left = this.tabX + i * this.tabWidth;
                if (x >= left && x < left + this.tabWidth) {
                    this.setFocus(TABS, false);
                    this.selectTab(i, true);
                    return true;
                }
            }
        }
        for (Object o : new Object[] { NAME, SEED }) {
            if (this.can(o) && over(this.rect(o), x, y)) {
                if (button != 0) {
                    return true;
                }
                this.setFocus(o, false);
                GuiTextField box = o == NAME ? this.name : this.seed;
                box.mouseClicked(
                    Math.max(box.xPosition, Math.min(x, box.xPosition + box.width - 1)),
                    box.yPosition,
                    0);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.host.futureold$parent());
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, TAB_BAR);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Menu26.blit(Menu26.TAB_HEADER_BACKGROUND, 0, 0, 0.0F, 0.0F, this.width, TAB_BAR, 16, 16, 1.0F);
        this.drawTabs(mouseX, mouseY);
        Menu26.blit(Menu26.FOOTER_SEPARATOR, 0, this.height - FOOTER - 2, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        if (this.worldTab()) {
            this.label(I18n.format("futureold.selectWorld.enterSeed"), this.worldX, this.top + 28);
            this.drawBox(this.seed, SEED, mouseX, mouseY, I18n.format("selectWorld.seedInfo"));
            this.label(I18n.format("futureold.selectWorld.mapFeatures"), this.worldX, this.top + 73 + 5);
            this.label(I18n.format("futureold.selectWorld.bonusItems"), this.worldX, this.top + 97 + 5);
        } else {
            this.label(I18n.format("selectWorld.enterName"), this.gameX + 1, this.top);
            this.drawBox(this.name, NAME, mouseX, mouseY, null);
            int[] r = this.rect(NAME);
            boolean hovered = over(r, mouseX, mouseY);
            if (hovered || Menu26.keyboard && this.focus == NAME) {
                this.setTooltip(
                    I18n.format("selectWorld.targetFolder", "\u00a7o" + this.host.futureold$folder() + "\u00a7r"),
                    r,
                    !hovered);
            }
        }
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** MenuTabBar: the header separator beside the tabs, the tabs (MenuTabButton). */
    private void drawTabs(int mouseX, int mouseY) {
        int right = this.tabX + 2 * this.tabWidth;
        Menu26.blit(Menu26.HEADER_SEPARATOR, 0, TAB_BAR - 2, 0.0F, 0.0F, this.tabX, 2, 32, 2, 1.0F);
        Menu26.blit(Menu26.HEADER_SEPARATOR, right, TAB_BAR - 2, 0.0F, 0.0F, this.width - right, 2, 32, 2, 1.0F);
        String[] titles = { I18n.format("createWorld.tab.game.title"), I18n.format("createWorld.tab.world.title") };
        for (int i = 0; i < 2; i++) {
            int x = this.tabX + i * this.tabWidth;
            boolean selected = (i == 1) == this.worldTab();
            boolean hovered = mouseX >= x && mouseY >= 0 && mouseX < x + this.tabWidth && mouseY < TAB_BAR;
            Cursors26.widget(hovered, true);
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
                int w = Math.min(this.font().getStringWidth(titles[i]), this.tabWidth - 4);
                int left = x + (this.tabWidth - w) / 2;
                Menu26.fill(left, TAB_BAR - 2, left + w, TAB_BAR - 1, 0xFFFFFFFF);
            }
            Menu26.scrollingText(
                this.font(),
                titles[i],
                x + 1,
                x + this.tabWidth - 1,
                selected ? 0 : 3,
                TAB_BAR,
                0xFFFFFF,
                1.0F);
        }
    }

    /** EditBox: text_field (highlighted while edited, or under the mouse), the text, the hint while empty and idle. */
    private void drawBox(GuiTextField box, Object which, int mouseX, int mouseY, String hint) {
        int[] r = this.rect(which);
        boolean highlighted = this.focus == which || !Menu26.keyboard && over(r, mouseX, mouseY);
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
        box.drawTextBox();
        if (hint != null && box.getText()
            .isEmpty() && this.focus != which) {
            Menu26.text(this.font(), hint, r[0] + 4, r[1] + 6, 0x555555, 1.0F);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
