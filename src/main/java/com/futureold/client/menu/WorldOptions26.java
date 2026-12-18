package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.HoverEvent;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.futureold.ModConfig;
import com.futureold.WorldDifficulty;
import com.futureold.client.LanServer;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.4's WorldOptionsScreen, opened by World Options... of the pause menu (1.7.10's Open to LAN, button 7:
 * WorldOptions26.Events): the title, then a column (8 apart, 8 around each part) of General — the world's default game
 * mode and the owner's own (308 wide), Allow Commands and the difficulty with its lock (26.4's DifficultyButtons) —
 * and, with an integrated server, Multiplayer — LAN on or off and its port, the guests' command access and the forced
 * game mode; Apply Changes (with the changes, and a valid port while LAN is wanted; a lock asks first, Popup26) and
 * Cancel. No Game Rules or Restrictions: 1.7.10 has neither. The host's changes go to its server (client/LanServer
 * on the server's thread); on another server only the difficulty is shown, unchangeable (the client does not know if
 * it is an operator). The default game mode has no spectator: the mod's spectator is no game type of the world.
 */
public final class WorldOptions26 extends OptionsSub26 {

    private static final ResourceLocation LOCKED = Menu26.sprite("locked_button"),
        LOCKED_HIGHLIGHTED = Menu26.sprite("locked_button_highlighted"),
        LOCKED_DISABLED = Menu26.sprite("locked_button_disabled"), UNLOCKED = Menu26.sprite("unlocked_button"),
        UNLOCKED_HIGHLIGHTED = Menu26.sprite("unlocked_button_highlighted"),
        UNLOCKED_DISABLED = Menu26.sprite("unlocked_button_disabled");
    private static final String[] MODES = { "survival", "creative", "adventure", "spectator" };
    /** The port box among the focusable elements. */
    private static final Object PORT = new Object();

    /** LockIconButton: its sprite is the whole button. */
    static final class LockButton extends Button26 {

        boolean locked;

        LockButton(int id) {
            super(id, 0, 0, 20, 20, "");
        }

        @Override
        protected void drawClipped(Minecraft mc, int mouseX, int mouseY) {
            this.field_146123_n = this.isMouseOver(mouseX, mouseY);
            ResourceLocation sprite = !this.enabled ? this.locked ? LOCKED_DISABLED : UNLOCKED_DISABLED
                : this.isHighlighted(mouseX, mouseY) ? this.locked ? LOCKED_HIGHLIGHTED : UNLOCKED_HIGHLIGHTED
                    : this.locked ? LOCKED : UNLOCKED;
            Menu26.sprite(sprite, this.xPosition, this.yPosition, 20, 20, this.alpha);
        }
    }

    /** The pause menu's Open to LAN is World Options... (26.4's PauseScreen), for any world. */
    public static final class Events {

        public static void register() {
            MinecraftForge.EVENT_BUS.register(new Events());
        }

        @SubscribeEvent
        public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
            if (!(event.gui instanceof GuiIngameMenu) || !ModConfig.modernInterface) {
                return;
            }
            for (Object o : event.buttonList) {
                GuiButton b = (GuiButton) o;
                if (b.id == 7) {
                    b.displayString = I18n.format("options.worldOptions.button");
                    b.enabled = Minecraft.getMinecraft().theWorld != null;
                }
            }
        }

        @SubscribeEvent
        public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
            if (event.gui instanceof GuiIngameMenu && event.button.id == 7 && ModConfig.modernInterface) {
                event.setCanceled(true);
                Minecraft.getMinecraft()
                    .displayGuiScreen(create(event.gui));
            }
        }
    }

    private final IntegratedServer server;
    private final boolean host, hardcore;
    private EnumDifficulty initialDifficulty, wantedDifficulty;
    private boolean initialLocked, wantedLocked, levelLocked;
    private int initialDefault, wantedDefault, initialPersonal, wantedPersonal;
    private boolean initialAllow, wantedAllow;
    private boolean initialLan, wantedLan, initialGuest, wantedGuest, initialForce, wantedForce;
    private int port, initialPort;
    private boolean portValid = true;
    private String portTooltip, guestTooltip, forceTooltip;
    private boolean initialized;

    private Button26 defaultMode, personalMode, allowCommands, difficulty, lan, guest, force, apply, cancel;
    private LockButton lock;
    private GuiTextField portBox;
    private List26.Row portRow;

    private WorldOptions26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "options.worldOptions.title");
        IntegratedServer s = this.mc.getIntegratedServer();
        this.server = this.mc.isIntegratedServerRunning() ? s : null;
        this.hardcore = this.mc.theWorld.getWorldInfo()
            .isHardcoreModeEnabled();
        this.wantedDifficulty = this.initialDifficulty = this.mc.theWorld.difficultySetting;
        this.levelLocked = this.server != null && WorldDifficulty.locked(LanServer.info(this.server));
        this.wantedLocked = this.initialLocked = this.levelLocked || this.hardcore;
        this.host = this.server != null && this.mc.thePlayer != null
            && this.mc.thePlayer.getCommandSenderName()
                .equalsIgnoreCase(this.server.getServerOwner());
        this.port = LanServer.availablePort();
        if (this.server != null) {
            this.wantedDefault = this.initialDefault = LanServer.mode(LanServer.defaultGameType(this.server));
            this.wantedPersonal = this.initialPersonal = LanServer.personalGameMode(this.server);
            this.wantedAllow = this.initialAllow = LanServer.info(this.server)
                .areCommandsAllowed();
            this.wantedLan = this.initialLan = LanServer.published(this.server);
            if (this.initialLan) {
                this.port = this.initialPort = LanServer.port(this.server);
            }
            this.wantedGuest = this.initialGuest = LanServer.guestCommandAccess(this.server);
            this.wantedForce = this.initialForce = LanServer.forceGameMode(this.server);
        }
    }

    public static GuiScreen create(GuiScreen parent) {
        return new GuiScreen26(s -> new WorldOptions26(s, parent));
    }

    @Override
    protected List26 newList() {
        // ScrollableLayout: the column (324 wide with its padding) scrolls 10 a notch
        return new List26(324, 20);
    }

    private int x0() {
        return this.list.width / 2 - 154;
    }

    private int x1() {
        return this.list.width / 2 + 4;
    }

    private Button26 make(int width) {
        Button26 b = new Button26(this.id(), 0, 0, width, 20, "");
        this.buttons.add(b);
        return b;
    }

    private interface Placer {

        void place(List26.Row row, int top);
    }

    private interface Texts {

        void draw(int top, int mouseX, int mouseY);
    }

    private List26.Row row(int height, Placer placer, Texts texts, GuiButton... widgets) {
        List26.Row row = new List26.Row(height) {

            @Override
            protected void place(List26 list, int left, int top) {
                placer.place(this, top);
            }

            @Override
            protected void draw(List26 list, int left, int top, int mouseX, int mouseY) {
                if (texts != null) {
                    texts.draw(top, mouseX, mouseY);
                }
            }
        };
        for (GuiButton b : widgets) {
            row.widgets.add(b);
        }
        this.list.rows.add(row);
        return row;
    }

    /** FocusableTextWidget of a category: bold and underlined, in the middle, 4 in. */
    private void header(String key, int y) {
        String s = "\u00a7n\u00a7l" + I18n.format(key);
        Menu26.text(this.font(), s, (this.width - this.font().getStringWidth(s)) / 2, y, 0xFFFFFF, 1.0F);
    }

    @Override
    protected void addOptions() {
        Keyboard.enableRepeatEvents(true);
        // General: the header 8 under the top (2 of them the list's), 4 above the rows
        this.row(27, (r, top) -> {}, (top, mx, my) -> this.header("options.worldOptions.general.title", top + 10));
        this.difficulty = this.make(130);
        this.lock = new LockButton(this.id());
        this.buttons.add(this.lock);
        if (this.host) {
            this.defaultMode = this.make(308);
            this.row(24, (r, top) -> this.at(this.defaultMode, this.x0(), top), null, this.defaultMode);
            if (this.wantedPersonal >= 0) {
                this.personalMode = this.make(308);
                this.row(24, (r, top) -> this.at(this.personalMode, this.x0(), top), null, this.personalMode);
            }
            this.allowCommands = this.make(150);
            this.row(this.server != null ? 44 : 26, (r, top) -> {
                this.at(this.allowCommands, this.x0(), top);
                this.at(this.difficulty, this.x1(), top);
                this.at(this.lock, this.x1() + 130, top);
            }, null, this.allowCommands, this.difficulty, this.lock);
        } else {
            this.row(this.server != null ? 44 : 26, (r, top) -> {
                this.at(this.difficulty, this.list.width / 2 - 75, top);
                this.at(this.lock, this.list.width / 2 - 75 + 130, top);
            }, null, this.difficulty, this.lock);
        }
        if (this.server != null) {
            this.row(21, (r, top) -> {}, (top, mx, my) -> this.header("options.worldOptions.multiplayer.title", top + 4));
            this.lan = this.make(150);
            GuiTextField old = this.portBox;
            this.portBox = new GuiTextField(this.font(), 0, 0, 142, 8);
            this.portBox.setEnableBackgroundDrawing(false);
            this.portBox.setText(old != null ? old.getText() : this.initialLan ? String.valueOf(this.initialPort) : "");
            this.portBox.setEnabled(this.wantedLan);
            this.setPortError(this.wantedLan ? this.tryParsePort(this.portBox.getText()) : null);
            this.portRow = this.row(24, (r, top) -> {
                this.at(this.lan, this.x0(), top);
                this.portBox.xPosition = this.x1() + 4;
                this.portBox.yPosition = top + 6;
            }, this::drawPort, this.lan);
            this.guest = this.make(150);
            this.force = this.make(150);
            this.row(26, (r, top) -> {
                this.at(this.guest, this.x0(), top);
                this.at(this.force, this.x1(), top);
            }, null, this.guest, this.force);
            if (!this.initialized) {
                this.updateGuest();
            }
        }
        this.initialized = true;
        this.refresh();
    }

    private void at(GuiButton b, int x, int y) {
        b.xPosition = x;
        b.yPosition = y;
    }

    @Override
    protected void addFooter() {
        int y = this.height - FOOTER + 6;
        this.apply = new Button26(this.id(), this.width / 2 - 154, y, 150, 20, I18n.format("menu.multiplayerOptions.applyChanges"));
        this.cancel = new Button26(this.id(), this.width / 2 + 4, y, 150, 20, I18n.format("gui.cancel"));
        this.footer.add(this.apply);
        this.footer.add(this.cancel);
        this.buttons.add(this.apply);
        this.buttons.add(this.cancel);
        this.updateApply();
    }

    // ------------------------------------------------------------------ the buttons' state

    private static String value(String name, String value) {
        return I18n.format("options.generic_value", name, value);
    }

    private static String onOff(boolean on) {
        return I18n.format(on ? "options.on" : "options.off");
    }

    private static String mode(int mode) {
        return I18n.format("selectWorld.gameMode." + MODES[mode]);
    }

    /** The labels, actives and tooltips from the wanted values (26.4's update* methods). */
    private void refresh() {
        // DifficultyButtons.updateDifficultyButtonsState: the owner here, no operator known on another server
        this.difficulty.displayString = value(
            I18n.format("options.difficulty"),
            I18n.format(this.wantedDifficulty.getDifficultyResourceKey()));
        this.lock.locked = this.wantedLocked;
        if (!this.host) {
            this.difficulty.enabled = this.lock.enabled = false;
            this.difficulty.tooltip = I18n.format("options.worldOptions.difficulty.disabled.operator.tooltip");
        } else if (this.levelLocked) {
            this.difficulty.enabled = this.lock.enabled = false;
            this.difficulty.tooltip = I18n.format("options.worldOptions.difficulty.disabled.locked.tooltip");
        } else if (this.hardcore) {
            this.difficulty.enabled = this.lock.enabled = false;
            this.difficulty.tooltip = I18n.format("options.worldOptions.difficulty.disabled.hardcore.tooltip");
        } else {
            this.difficulty.enabled = this.lock.enabled = true;
            this.difficulty.tooltip = null;
        }
        if (this.host) {
            this.defaultMode.displayString = value(I18n.format("options.worldOptions.game_mode"), mode(this.wantedDefault));
            this.gameModeState(this.defaultMode, "options.worldOptions.game_mode.tooltip");
            if (this.personalMode != null) {
                this.personalMode.displayString = value(
                    I18n.format("options.worldOptions.personal_game_mode"),
                    mode(this.wantedPersonal));
                this.gameModeState(this.personalMode, "options.worldOptions.personal_game_mode.tooltip");
            }
            this.allowCommands.displayString = value(I18n.format("futureold.selectWorld.allowCommands"), onOff(this.wantedAllow));
            this.allowCommands.enabled = !this.hardcore;
            this.allowCommands.tooltip = I18n.format(
                this.hardcore ? "options.worldOptions.allow_commands.disabled.tooltip"
                    : "options.worldOptions.allow_commands.tooltip");
        }
        if (this.server != null) {
            this.lan.displayString = value(I18n.format("menu.multiplayerOptions.lan"), onOff(this.wantedLan));
            this.lan.tooltip = I18n.format(
                this.wantedLan ? "menu.multiplayerOptions.network.lan.tooltip"
                    : "menu.multiplayerOptions.network.off.tooltip");
            this.guest.enabled = this.wantedLan && this.wantedAllow;
            this.showGuest(this.guestTooltip);
            this.force.enabled = this.wantedLan && !this.wantedGuest && !this.server.isHardcore();
            this.showForce(this.forceTooltip);
        }
    }

    /** updateButton: active with commands and not in hardcore. */
    private void gameModeState(Button26 b, String tooltip) {
        b.enabled = !this.hardcore && this.wantedAllow;
        b.tooltip = I18n.format(
            this.hardcore ? "options.worldOptions.game_mode.disabled.tooltip"
                : this.wantedAllow ? tooltip : "options.worldOptions.game_mode.disabled.operator.tooltip");
    }

    /** updateGuestCommandAccessButton */
    private void updateGuest() {
        String tooltip;
        if (!this.wantedLan) {
            this.wantedGuest = false;
            tooltip = "options.worldOptions.guest.command_access.disabled.scope.tooltip";
        } else if (!this.wantedAllow) {
            this.wantedGuest = false;
            tooltip = "options.worldOptions.guest.command_access.disabled.commands.tooltip";
        } else {
            this.wantedGuest = LanServer.guestCommandAccess(this.server);
            tooltip = "options.worldOptions.guest.command_access.tooltip";
        }
        this.guestTooltip = tooltip;
        this.updateForce();
    }

    private void showGuest(String tooltip) {
        this.guest.displayString = value(I18n.format("options.worldOptions.guest.command_access"), onOff(this.wantedGuest));
        this.guest.tooltip = I18n.format(tooltip);
    }

    /** updateForceGameModeButton */
    private void updateForce() {
        String tooltip;
        if (this.server.isHardcore()) {
            this.wantedForce = true;
            tooltip = "options.worldOptions.guest.force_game_mode.off.hardcore.tooltip";
        } else if (!this.wantedLan) {
            this.wantedForce = true;
            tooltip = "options.worldOptions.guest.force_game_mode.off.scope.tooltip";
        } else if (this.wantedGuest) {
            this.wantedForce = false;
            tooltip = "options.worldOptions.guest.force_game_mode.off.commands.tooltip";
        } else {
            this.wantedForce = LanServer.forceGameMode(this.server);
            tooltip = this.wantedForce ? "options.worldOptions.guest.force_game_mode.on.tooltip"
                : "options.worldOptions.guest.force_game_mode.off.tooltip";
        }
        this.forceTooltip = tooltip;
    }

    private void showForce(String tooltip) {
        this.force.displayString = value(I18n.format("options.worldOptions.guest.force_game_mode"), onOff(this.wantedForce));
        this.force.tooltip = I18n.format(tooltip);
    }

    /** updatePortControlsState: the box takes the port only while LAN is wanted. */
    private void updatePort() {
        if (this.portBox == null) {
            return;
        }
        String desired = this.wantedLan && this.initialLan ? String.valueOf(this.initialPort) : "";
        if (!this.portBox.getText()
            .equals(desired)) {
            this.portBox.setText(desired);
            this.portChanged();
        }
        this.portBox.setEnabled(this.wantedLan);
        if (!this.wantedLan) {
            if (this.focus == PORT) {
                this.setFocus(null, false);
            }
            this.setPortError(null);
        }
    }

    /** The box's responder: tryParsePort, setPortError. */
    private void portChanged() {
        this.setPortError(this.tryParsePort(this.portBox.getText()));
        this.updateApply();
    }

    private String tryParsePort(String value) {
        if (value.trim()
            .isEmpty()) {
            this.port = LanServer.availablePort();
            return null;
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1024 || parsed > 65535) {
                return lines("lanServer.port.invalid");
            }
            if (parsed != this.initialPort && !LanServer.portAvailable(parsed)) {
                return lines("lanServer.port.unavailable");
            }
            this.port = parsed;
            return null;
        } catch (NumberFormatException e) {
            this.port = LanServer.availablePort();
            return lines("lanServer.port.invalid");
        }
    }

    /** A text of lines (the lang file keeps 26.4's line breaks as \\n). */
    private static String lines(String key) {
        return I18n.format(key)
            .replace("\\n", "\n");
    }

    private void setPortError(String error) {
        this.portValid = error == null;
        this.portBox.setTextColor(error == null ? 0xE0E0E0 : 0xDF5050);
        this.portTooltip = error == null ? I18n.format("lanServer.port") : error;
    }

    private boolean lanPortChanged() {
        return this.wantedLan && this.initialLan && this.port != this.initialPort;
    }

    private boolean hasChanges() {
        boolean changes = this.wantedDifficulty != this.initialDifficulty || this.wantedLocked != this.initialLocked
            || this.server != null && (this.wantedDefault != this.initialDefault
                || this.wantedPersonal != this.initialPersonal
                || this.wantedAllow != this.initialAllow
                || this.wantedLan != this.initialLan
                || this.wantedGuest != this.initialGuest
                || this.wantedForce != this.initialForce
                || this.lanPortChanged());
        return changes && (!this.wantedLan || this.portValid);
    }

    private void updateApply() {
        if (this.apply != null) {
            this.apply.enabled = this.hasChanges();
        }
    }

    // ------------------------------------------------------------------ presses

    @Override
    public void action(GuiButton b) {
        if (b == this.cancel) {
            this.onEscape();
            return;
        }
        if (b == this.apply) {
            if (this.wantedLocked != this.initialLocked) {
                this.mc.displayGuiScreen(
                    Popup26.yesNo(
                        this.screen,
                        I18n.format("difficulty.lock.title"),
                        I18n.format(
                            "difficulty.lock.question",
                            I18n.format(this.wantedDifficulty.getDifficultyResourceKey())),
                        () -> {
                            this.applyChanges();
                            this.mc.displayGuiScreen(this.parent);
                        },
                        () -> this.mc.displayGuiScreen(this.screen)));
            } else {
                this.applyChanges();
                this.mc.displayGuiScreen(this.parent);
            }
            return;
        }
        if (b == this.difficulty) {
            this.wantedDifficulty = EnumDifficulty.getDifficultyEnum(
                (this.wantedDifficulty.getDifficultyId() + (this.shift() ? 3 : 1)) & 3);
        } else if (b == this.lock) {
            this.wantedLocked = !this.wantedLocked;
        } else if (b == this.defaultMode) {
            this.wantedDefault = (this.wantedDefault + (this.shift() ? 2 : 1)) % 3;
        } else if (b == this.personalMode) {
            this.wantedPersonal = (this.wantedPersonal + (this.shift() ? 3 : 1)) % 4;
        } else if (b == this.allowCommands) {
            this.wantedAllow = !this.wantedAllow;
            // updatePermissionDependentButtons: without commands, the game modes back to the world's default
            if (!this.wantedAllow && this.personalMode != null) {
                this.wantedDefault = this.initialDefault;
                this.wantedPersonal = this.wantedDefault;
            }
            if (this.server != null) {
                this.updateGuest();
            }
        } else if (b == this.lan) {
            this.wantedLan = !this.wantedLan;
            this.updateGuest();
            this.updatePort();
        } else if (b == this.guest) {
            this.wantedGuest = !this.wantedGuest;
            this.updateForce();
        } else if (b == this.force) {
            this.wantedForce = !this.wantedForce;
            this.forceTooltip = this.wantedForce ? "options.worldOptions.guest.force_game_mode.on.tooltip"
                : "options.worldOptions.guest.force_game_mode.off.tooltip";
        } else {
            return;
        }
        this.refresh();
        this.updateApply();
    }

    /** applyChanges: in 26.4's order, on the server's thread; the chat told what publishing did. */
    private void applyChanges() {
        IntegratedServer s = this.server;
        EnumDifficulty difficulty = this.wantedDifficulty != this.initialDifficulty ? this.wantedDifficulty : null;
        boolean lock = this.wantedLocked != this.initialLocked;
        if (s == null) {
            if (difficulty != null) {
                SignNet.setDifficulty(difficulty);
            }
            return;
        }
        if (difficulty != null) {
            this.mc.theWorld.difficultySetting = difficulty;
        }
        boolean allow = this.wantedAllow != this.initialAllow, wantAllow = this.wantedAllow;
        boolean force = this.wantedForce != this.initialForce, wantForce = this.wantedForce;
        int defaultMode = this.wantedDefault != this.initialDefault ? this.wantedDefault : -1;
        int personal = this.wantedPersonal != this.initialPersonal ? this.wantedPersonal : -1;
        boolean guest = this.wantedGuest != this.initialGuest, wantGuest = this.wantedGuest;
        boolean scope = this.wantedLan != this.initialLan || this.lanPortChanged(), wantLan = this.wantedLan;
        int port = this.port;
        String owner = s.getServerOwner();
        Minecraft mc = this.mc;
        SignNet.onServer(() -> {
            EntityPlayerMP player = s.getConfigurationManager()
                .func_152612_a(owner);
            if (difficulty != null && player != null) {
                WorldDifficulty.change(player, difficulty);
            }
            if (lock) {
                WorldDifficulty.lock(LanServer.info(s));
            }
            if (allow) {
                LanServer.setWorldAllowCommands(s, wantAllow);
            }
            if (force) {
                LanServer.setForceGameMode(s, wantForce);
            }
            if (defaultMode >= 0) {
                LanServer.setWorldGameType(s, LanServer.type(defaultMode));
            }
            if (personal >= 0) {
                LanServer.setPersonalGameType(s, personal);
            }
            if (guest) {
                LanServer.setGuestCommandAccess(s, wantGuest);
            }
            if (scope) {
                List<IChatComponent> messages = new ArrayList<>();
                if (LanServer.unpublish(s)) {
                    messages.add(new ChatComponentTranslation("menu.multiplayerOptions.publish.stopped"));
                }
                if (wantLan) {
                    messages.add(
                        LanServer.publish(s, port)
                            ? new ChatComponentTranslation("menu.multiplayerOptions.publish.started.lan", copyOnClick(port))
                            : new ChatComponentTranslation("commands.publish.failed"));
                }
                mc.func_152344_a(() -> {
                    for (IChatComponent m : messages) {
                        mc.ingameGUI.getChatGUI()
                            .printChatMessage(m);
                    }
                });
            }
        });
    }

    /** ComponentUtils.copyOnClickText: the port in green brackets (1.7.10's chat has no copying click). */
    private static IChatComponent copyOnClick(int port) {
        IChatComponent c = new ChatComponentText("[" + port + "]");
        c.getChatStyle()
            .setColor(EnumChatFormatting.GREEN)
            .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(String.valueOf(port))));
        return c;
    }

    /** onClose: the screen before, nothing applied. */
    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.parent);
    }

    @Override
    public void close() {
        Keyboard.enableRepeatEvents(false);
    }

    // ------------------------------------------------------------------ the port box

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        for (GuiButton b : this.list.widgets()) {
            order.add(b);
            if (b == this.lan) {
                order.add(PORT);
            }
        }
        order.addAll(this.footer);
        return order;
    }

    private int[] portRect() {
        return new int[] { this.x1(), this.portBox.yPosition - 6, 150, 20 };
    }

    @Override
    protected int[] rect(Object o) {
        return o == PORT ? this.portRect() : super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        return o == PORT ? this.portBox != null && this.wantedLan : super.can(o);
    }

    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (this.portBox != null) {
            this.portBox.setFocused(f == PORT);
        }
        if (f == PORT && this.list != null && this.portRow != null) {
            this.list.scrollTo(this.lan);
        }
    }

    @Override
    public boolean key(char typed, int keyCode) {
        if (this.focus == PORT && keyCode != Keyboard.KEY_ESCAPE
            && keyCode != Keyboard.KEY_TAB
            && keyCode != Keyboard.KEY_UP
            && keyCode != Keyboard.KEY_DOWN) {
            String before = this.portBox.getText();
            this.portBox.textboxKeyTyped(typed, keyCode);
            if (!before.equals(this.portBox.getText())) {
                this.portChanged();
            }
            return true;
        }
        return super.key(typed, keyCode);
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        if (this.portBox != null && this.can(PORT) && this.list.over(x, y) && over(this.portRect(), x, y)) {
            Menu26.keyboard = false;
            this.setFocus(PORT, false);
            this.portBox.mouseClicked(
                Math.max(this.portBox.xPosition, Math.min(x, this.portBox.xPosition + this.portBox.width - 1)),
                this.portBox.yPosition,
                0);
            return true;
        }
        if (this.focus == PORT && button == 0) {
            this.setFocus(null, false);
        }
        return super.mouseClicked(x, y, button);
    }

    private static boolean over(int[] r, int x, int y) {
        return x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3];
    }

    @Override
    public void tick() {
        if (this.portBox != null) {
            this.portBox.updateCursorCounter();
        }
    }

    /** EditBox: text_field (highlighted while edited, or under the mouse), the text, the hint while empty. */
    private void drawPort(int top, int mx, int my) {
        int[] r = this.portRect();
        boolean hovered = this.list.over(mx, my) && over(r, mx, my);
        boolean highlighted = this.wantedLan && (this.focus == PORT || !Menu26.keyboard && hovered);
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
        this.portBox.drawTextBox();
        if (this.portBox.getText()
            .isEmpty() && this.focus != PORT) {
            String hint = this.wantedLan ? String.valueOf(this.port) : I18n.format("lanServer.port");
            Menu26.text(this.font(), hint, r[0] + 4, r[1] + 6, 0x555555, 1.0F);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (this.portTooltip == null) {
            this.portTooltip = I18n.format("lanServer.port");
        }
        if (hovered || Menu26.keyboard && this.focus == PORT) {
            this.setTooltip(this.portTooltip, r, !hovered);
        }
    }
}
