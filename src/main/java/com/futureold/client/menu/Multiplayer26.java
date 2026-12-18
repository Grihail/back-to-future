package com.futureold.client.menu;

import java.awt.image.BufferedImage;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.ServerListEntryLanDetected;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.gui.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.network.LanServerDetector;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.google.common.base.Charsets;
import com.google.common.util.concurrent.ThreadFactoryBuilder;

import cpw.mods.fml.client.FMLClientHandler;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.base64.Base64;

/**
 * 26.4's multiplayer screen (JoinMultiplayerScreen, ServerSelectionList and its entries) over 1.7.10's GuiMultiplayer
 * (MixinGuiMultiplayer): its server list, LAN search, pinger, buttons and actions stay 1.7.10's, at 26.4's places
 * (Join Server, Direct Connection, Add Server over Edit, Delete, Refresh, Back). The list (rows 305 wide, 36 high,
 * between the header of 33 and the footer of 60) shows each saved server's icon, name, two lines of its MOTD, player
 * count (its version in red when incompatible) and status sprite (ping bars, the pinging animation, unreachable,
 * incompatible) with their tooltips (ping, the players), and Forge's marker of a modded server; the hovered row's icon
 * gets join, move up and move down, clicked as 26.4; the LAN header (the scanning label and its dots) and the LAN
 * worlds under it. Servers are pinged when their row is in view (pingVisibleServers), with 26.4's texts for failures.
 * Enter or Space joins the selected server, Shift+Up/Down move it, F5 refreshes, a double click joins.
 */
public final class Multiplayer26 extends Screen26 {

    private static final Logger LOG = LogManager.getLogger("futureold");
    private static final int ROW_WIDTH = 305, ITEM_HEIGHT = 36, HEADER = 33, FOOTER = 60;
    private static final int SCROLL_RATE = ITEM_HEIGHT / 2;
    private static final Object LIST = new Object();
    /** 26.4's footer order of 1.7.10's ids: Join, Direct Connection, Add Server, Edit, Delete, Refresh, Back. */
    private static final int[] ORDER = { 1, 4, 3, 7, 2, 8, 0 };
    /** 1.7.10's pinger's failures (OldServerPinger, ServerListEntryNormal). */
    private static final String CANT_CONNECT = "\u00a74Can't connect to server.";
    private static final String CANT_RESOLVE = "\u00a74Can't resolve hostname";
    private static final String[] DOTS = { "O o o", "o O o", "o o O", "o O o" };
    private static final ThreadPoolExecutor PINGERS = new ScheduledThreadPoolExecutor(
        5,
        new ThreadFactoryBuilder().setNameFormat("Server Pinger #%d")
            .setDaemon(true)
            .build());

    private static final ResourceLocation[] PING = new ResourceLocation[5], PINGING = new ResourceLocation[5];
    private static final ResourceLocation INCOMPATIBLE = Menu26.sprite("server_list/incompatible");
    private static final ResourceLocation UNREACHABLE = Menu26.sprite("server_list/unreachable");
    private static final ResourceLocation JOIN = Menu26.sprite("server_list/join");
    private static final ResourceLocation JOIN_HIGHLIGHTED = Menu26.sprite("server_list/join_highlighted");
    private static final ResourceLocation MOVE_UP = Menu26.sprite("server_list/move_up");
    private static final ResourceLocation MOVE_UP_HIGHLIGHTED = Menu26.sprite("server_list/move_up_highlighted");
    private static final ResourceLocation MOVE_DOWN = Menu26.sprite("server_list/move_down");
    private static final ResourceLocation MOVE_DOWN_HIGHLIGHTED = Menu26.sprite("server_list/move_down_highlighted");

    static {
        for (int i = 0; i < 5; i++) {
            PING[i] = Menu26.sprite("server_list/ping_" + (i + 1));
            PINGING[i] = Menu26.sprite("server_list/pinging_" + (i + 1));
        }
    }

    private enum State {
        INITIAL,
        PINGING,
        UNREACHABLE,
        INCOMPATIBLE,
        SUCCESSFUL
    }

    /** What 26.4's entry keeps of a server beside its ServerData: the failure's text, the icon's texture. */
    private static final class Info {

        volatile String error;
        ResourceLocation icon;
        DynamicTexture texture;
        String lastIcon;
    }

    private final GuiMultiplayer multiplayer;
    private final MultiplayerHost host;
    private final Map<ServerData, Info> infos = new IdentityHashMap<>();
    private double scroll;
    private boolean scrolling;
    private int dragY;
    private long lastClick = Long.MIN_VALUE / 2;
    private int lastClickIndex = -1;
    private int top, bottom, rowLeft;

    public Multiplayer26(GuiMultiplayer screen) {
        super(screen);
        this.multiplayer = screen;
        this.host = (MultiplayerHost) screen;
    }

    /** initGui's end: 1.7.10's buttons made 26.4's at 26.4's places (the screen points its fields at them). */
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.top = HEADER;
        this.bottom = height - FOOTER;
        this.rowLeft = width / 2 - ROW_WIDTH / 2;
        int c = width / 2;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.getClass() != GuiButton.class) {
                continue;
            }
            Button26 n;
            switch (b.id) {
                case 1:
                    n = Button26.of(b, c - 154, height - 52, 100);
                    break;
                case 4:
                    n = Button26.of(b, c - 50, height - 52, 100);
                    n.displayString = I18n.format("futureold.selectServer.direct");
                    break;
                case 3:
                    n = Button26.of(b, c + 54, height - 52, 100);
                    n.displayString = I18n.format("futureold.selectServer.add");
                    break;
                case 7:
                    n = Button26.of(b, c - 154, height - 28, 74);
                    break;
                case 2:
                    n = Button26.of(b, c - 76, height - 28, 74);
                    break;
                case 8:
                    n = Button26.of(b, c + 2, height - 28, 74);
                    break;
                case 0:
                    n = Button26.of(b, c + 80, height - 28, 74);
                    n.displayString = I18n.format("gui.back");
                    break;
                default:
                    continue;
            }
            buttons.set(i, n);
        }
        this.scrolling = false;
        this.setScroll(this.scroll);
        this.initFocus();
    }

    // ---- the list ----

    private ServerSelectionList list() {
        return this.host.futureold$list();
    }

    private int servers() {
        return this.multiplayer.func_146795_p()
            .countServers();
    }

    private int size() {
        return this.host.futureold$size();
    }

    private GuiListExtended.IGuiListEntry entry(int index) {
        return index < 0 || index >= this.size() ? null
            : this.list()
                .getListEntry(index);
    }

    private int selected() {
        return this.list()
            .func_148193_k();
    }

    /** setSelected: 1.7.10's index and buttons (onSelectedChange), scrolled to when keyboard or clipped. */
    private void select(int index) {
        this.multiplayer.func_146790_a(index);
        if (index >= 0) {
            int y = this.rowTop(index);
            if (Menu26.keyboard || y + 2 < this.top || y + ITEM_HEIGHT - 2 > this.bottom) {
                this.scrollTo(index);
            }
        }
    }

    private boolean selectable(int index) {
        GuiListExtended.IGuiListEntry e = this.entry(index);
        return e instanceof ServerListEntryNormal || e instanceof ServerListEntryLanDetected;
    }

    private int rowTop(int index) {
        return this.top + 2 - (int) this.scroll + index * ITEM_HEIGHT;
    }

    private void scrollTo(int index) {
        int y = this.rowTop(index);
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
        return this.size() * ITEM_HEIGHT + 4;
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

    private int indexAt(int x, int y) {
        if (!this.overList(x, y) || x < this.rowLeft || x >= this.rowLeft + ROW_WIDTH) {
            return -1;
        }
        int i = Math.floorDiv(y - (this.top + 2 - (int) this.scroll), ITEM_HEIGHT);
        return i >= 0 && i < this.size() ? i : -1;
    }

    private boolean overScrollbar(int x, int y) {
        int sx = this.scrollbarX();
        return x >= sx && x <= sx + 6 && y >= this.top && y < this.bottom;
    }

    // ---- servers ----

    private Info info(ServerData data) {
        return this.infos.computeIfAbsent(data, d -> new Info());
    }

    /** ServerData.State, from what 1.7.10's pinger leaves in the data. */
    private State state(ServerData data) {
        if (!data.field_78841_f) {
            return State.INITIAL;
        }
        if (this.info(data).error != null) {
            return State.UNREACHABLE;
        }
        if (data.pingToServer >= 0L) {
            return data.field_82821_f == 5 ? State.SUCCESSFUL : State.INCOMPATIBLE;
        }
        if (data.field_82821_f == -1) {
            return State.INCOMPATIBLE; // a pre-1.7 server's answer, without a ping
        }
        if (CANT_CONNECT.equals(data.serverMOTD) || CANT_RESOLVE.equals(data.serverMOTD)) {
            return State.UNREACHABLE;
        }
        return State.PINGING;
    }

    /** OnlineServerEntry.pingIfNeeded, through 1.7.10's pinger. */
    private void pingIfNeeded(final ServerData data) {
        if (data.field_78841_f) {
            return;
        }
        final Info info = this.info(data);
        data.field_78841_f = true;
        data.pingToServer = -2L;
        data.serverMOTD = "";
        data.populationInfo = "";
        info.error = null;
        PINGERS.submit(() -> {
            try {
                this.multiplayer.func_146789_i()
                    .func_147224_a(data);
            } catch (UnknownHostException e) {
                data.pingToServer = -1L;
                data.serverMOTD = CANT_RESOLVE;
                info.error = "multiplayer.status.cannot_resolve";
            } catch (Exception e) {
                data.pingToServer = -1L;
                data.serverMOTD = CANT_CONNECT;
                info.error = "multiplayer.status.cannot_connect";
            }
        });
    }

    /** pingVisibleServers, each tick. */
    @Override
    public void tick() {
        int n = Math.min(this.servers(), this.size());
        for (int i = 0; i < n; i++) {
            int y = this.rowTop(i);
            if (y + ITEM_HEIGHT >= this.top && y <= this.bottom) {
                GuiListExtended.IGuiListEntry e = this.entry(i);
                if (e instanceof ServerListEntryNormal) {
                    this.pingIfNeeded(((ServerListEntryNormal) e).func_148296_a());
                }
            }
        }
    }

    /** refreshIcon: the server's favicon (64 by 64) in its texture, as 1.7.10's entry loads it. */
    private ResourceLocation icon(ServerData data) {
        Info info = this.info(data);
        if (info.icon == null) {
            info.icon = new ResourceLocation("servers/" + data.serverIP + "/icon");
            ITextureObject t = this.mc.getTextureManager()
                .getTexture(info.icon);
            info.texture = t instanceof DynamicTexture ? (DynamicTexture) t : null;
        }
        String base64 = data.getBase64EncodedIconData();
        if (base64 != null && !base64.equals(info.lastIcon)) {
            info.lastIcon = base64;
            if (!this.upload(data, info, base64)) {
                data.func_147407_a(null);
                info.lastIcon = null;
            }
            this.multiplayer.func_146795_p()
                .saveServerList();
        } else if (base64 == null && info.texture != null && info.lastIcon != null) {
            info.lastIcon = null;
            this.mc.getTextureManager()
                .deleteTexture(info.icon);
            info.texture = null;
        }
        return info.texture != null ? info.icon : Menu26.UNKNOWN_SERVER;
    }

    private boolean upload(ServerData data, Info info, String base64) {
        ByteBuf text = Unpooled.copiedBuffer(base64, Charsets.UTF_8);
        ByteBuf bytes = Base64.decode(text);
        try {
            BufferedImage image = ImageIO.read(new ByteBufInputStream(bytes));
            if (image == null || image.getWidth() != 64 || image.getHeight() != 64) {
                throw new IllegalStateException("Must be 64 by 64 pixels");
            }
            if (info.texture == null) {
                info.texture = new DynamicTexture(64, 64);
                this.mc.getTextureManager()
                    .loadTexture(info.icon, info.texture);
            }
            image.getRGB(0, 0, 64, 64, info.texture.getTextureData(), 0, 64);
            info.texture.updateDynamicTexture();
            return true;
        } catch (Exception e) {
            LOG.error("Invalid icon for server {} ({})", data.serverName, data.serverIP, e);
            return false;
        } finally {
            text.release();
            bytes.release();
        }
    }

    private void join(int index) {
        this.select(index);
        this.multiplayer.func_146796_h();
    }

    /** OnlineServerEntry.swap: ServerList.swap, and the moved server stays selected. */
    private void swap(int from, int to) {
        ServerList servers = this.multiplayer.func_146795_p();
        servers.swapServers(from, to);
        servers.saveServerList();
        this.list()
            .func_148195_a(servers);
        this.select(to);
    }

    // ---- drawing ----

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        this.title(I18n.format("multiplayer.title"), 12);
        this.drawList(mouseX, mouseY);
    }

    private void drawList(int mouseX, int mouseY) {
        FontRenderer font = this.font();
        int listH = this.bottom - this.top;
        GL11.glDisable(GL11.GL_ALPHA_TEST);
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
        int hovered = this.indexAt(mouseX, mouseY);
        int selected = this.selected();
        int servers = this.servers();
        Menu26.scissor(0, this.top, this.width, this.bottom);
        for (int i = 0, n = this.size(); i < n; i++) {
            int y = this.rowTop(i);
            if (y + ITEM_HEIGHT < this.top || y > this.bottom) {
                continue;
            }
            int x = this.rowLeft;
            GuiListExtended.IGuiListEntry e = this.entry(i);
            boolean selectable = this.selectable(i);
            if (selectable && selected == i) {
                this.selection(x, y, this.focus == LIST ? 0xFFFFFFFF : 0xFF808080);
            } else if (selectable && hovered == i && !Menu26.keyboard) {
                this.selection(x, y, 0xFF808080);
            }
            int cx = x + 2, cy = y + 2, cw = ROW_WIDTH - 4;
            if (e instanceof ServerListEntryNormal) {
                this.drawServer((ServerListEntryNormal) e, i, servers, cx, cy, cw, hovered == i, mouseX, mouseY, font);
            } else if (e instanceof ServerListEntryLanDetected) {
                LanServerDetector.LanServer lan = ((ServerListEntryLanDetected) e).func_148289_a();
                Menu26.text(font, I18n.format("lanServer.title"), cx + 35, cy + 1, 0xFFFFFF, 1.0F);
                Menu26.text(font, lan.getServerMotd(), cx + 35, cy + 12, 0x808080, 1.0F);
                String address = this.mc.gameSettings.hideServerAddress ? I18n.format("selectServer.hiddenAddress")
                    : lan.getServerIpPort();
                Menu26.text(font, address, cx + 35, cy + 12 + 11, 0x808080, 1.0F);
            } else if (e != null) {
                // LANHeader: LoadingDotsWidget, its label and the dots under it
                String label = I18n.format("lanServer.scanning");
                int middle = cx + cw / 2;
                Menu26.text(font, label, middle - font.getStringWidth(label) / 2, cy + 2, 0xFFFFFF, 1.0F);
                String dots = DOTS[(int) (Minecraft.getSystemTime() / 300L % DOTS.length)];
                Menu26.text(font, dots, middle - font.getStringWidth(dots) / 2, cy + 28 - 9 - 2, 0x808080, 1.0F);
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        Menu26.blit(Menu26.headerSeparator(), 0, this.top - 2, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        Menu26.blit(Menu26.footerSeparator(), 0, this.bottom, 0.0F, 0.0F, this.width, 2, 32, 2, 1.0F);
        if (this.maxScroll() > 0) {
            int sx = this.scrollbarX(), sh = this.scrollerHeight();
            int sy = Math.max(this.top, (int) this.scroll * (listH - sh) / this.maxScroll() + this.top);
            Menu26.nineSlice(Menu26.SCROLLER_BACKGROUND, 6, 32, 1, sx, this.top, 6, listH, 1.0F);
            Menu26.nineSlice(Menu26.SCROLLER, 6, 32, 1, sx, sy, 6, sh, 1.0F);
        }
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** OnlineServerEntry.extractContent. */
    private void drawServer(ServerListEntryNormal entry, int index, int servers, int cx, int cy, int cw,
        boolean hovered, int mouseX, int mouseY, FontRenderer font) {
        ServerData data = entry.func_148296_a();
        State state = this.state(data);
        boolean inList = this.overList(mouseX, mouseY);
        Menu26.text(font, data.serverName, cx + 35, cy + 1, 0xFFFFFF, 1.0F);
        String error = this.info(data).error;
        if (error == null && state == State.UNREACHABLE) {
            error = CANT_RESOLVE.equals(data.serverMOTD) ? "multiplayer.status.cannot_resolve"
                : "multiplayer.status.cannot_connect";
        }
        if (error != null) {
            Menu26.text(font, I18n.format(error), cx + 35, cy + 12, 0xFF0000, 1.0F);
        } else if (data.serverMOTD != null && state != State.PINGING) {
            @SuppressWarnings("unchecked")
            List<String> lines = font.listFormattedStringToWidth(
                FMLClientHandler.instance()
                    .fixDescription(data.serverMOTD),
                cw - 32 - 2);
            for (int i = 0; i < Math.min(lines.size(), 2); i++) {
                Menu26.text(font, lines.get(i), cx + 35, cy + 12 + 9 * i, 0x808080, 1.0F);
            }
        }
        Menu26.blit(this.icon(data), cx, cy, 0.0F, 0.0F, 32, 32, 32, 32, 1.0F);
        ResourceLocation status;
        String statusTooltip;
        String players = null;
        switch (state) {
            case INCOMPATIBLE:
                status = INCOMPATIBLE;
                statusTooltip = I18n.format("multiplayer.status.incompatible");
                players = data.field_147412_i;
                break;
            case UNREACHABLE:
                status = UNREACHABLE;
                statusTooltip = I18n.format("multiplayer.status.no_connection");
                break;
            case SUCCESSFUL:
                long ping = data.pingToServer;
                status = PING[ping < 150L ? 4 : ping < 300L ? 3 : ping < 600L ? 2 : ping < 1000L ? 1 : 0];
                statusTooltip = I18n.format("multiplayer.status.ping", ping);
                players = data.field_147412_i;
                break;
            case PINGING:
                int frame = (int) (Minecraft.getSystemTime() / 100L + index * 2L & 7L);
                if (frame > 4) {
                    frame = 8 - frame;
                }
                status = PINGING[frame];
                statusTooltip = I18n.format("multiplayer.status.pinging");
                break;
            default:
                status = PING[0];
                statusTooltip = I18n.format("multiplayer.status.pinging");
                break;
        }
        int statusX = cx + cw - 10 - 5;
        Menu26.sprite(status, statusX, cy, 10, 8, 1.0F);
        boolean overStatus = inList && mouseX >= statusX && mouseX <= statusX + 10 && mouseY >= cy && mouseY <= cy + 8;
        String text = state == State.INCOMPATIBLE ? "\u00a7c" + data.gameVersion
            : state == State.SUCCESSFUL || state == State.UNREACHABLE ? data.populationInfo : null;
        if (text != null && !text.isEmpty()) {
            int w = font.getStringWidth(text);
            int textX = statusX - w - 5;
            Menu26.text(font, text, textX, cy + 1, 0x808080, 1.0F);
            if (players != null && inList
                && !overStatus
                && mouseX >= textX
                && mouseX <= textX + w
                && mouseY >= cy
                && mouseY <= cy - 1 + 9) {
                this.setTooltip(players, null, false);
            }
        }
        if (overStatus) {
            this.setTooltip(statusTooltip, null, false);
        }
        // Forge's marker of a modded server, and its tooltip
        String fml = FMLClientHandler.instance()
            .enhanceServerListEntry(entry, data, cx, cw, cy, mouseX - cx, mouseY - cy);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (fml != null && inList) {
            this.setTooltip(fml, null, false);
        }
        if (hovered) {
            Menu26.fill(cx, cy, cx + 32, cy + 32, 0xA0909090);
            int rx = mouseX - cx, ry = mouseY - cy;
            Menu26.sprite(rightHalf(rx, ry) ? JOIN_HIGHLIGHTED : JOIN, cx, cy, 32, 32, 1.0F);
            if (index > 0) {
                Menu26.sprite(topLeft(rx, ry) ? MOVE_UP_HIGHLIGHTED : MOVE_UP, cx, cy, 32, 32, 1.0F);
            }
            if (index < servers - 1) {
                Menu26.sprite(bottomLeft(rx, ry) ? MOVE_DOWN_HIGHLIGHTED : MOVE_DOWN, cx, cy, 32, 32, 1.0F);
            }
        }
    }

    private static boolean rightHalf(int x, int y) {
        return x >= 16 && x < 32 && y >= 0 && y < 32;
    }

    private static boolean topLeft(int x, int y) {
        return x >= 0 && x < 16 && y >= 0 && y < 16;
    }

    private static boolean bottomLeft(int x, int y) {
        return x >= 0 && x < 16 && y >= 16 && y < 32;
    }

    /** extractSelection: the outline and black inside it. */
    private void selection(int x, int y, int outline) {
        Menu26.fill(x, y, x + ROW_WIDTH, y + ITEM_HEIGHT, outline);
        Menu26.fill(x + 1, y + 1, x + ROW_WIDTH - 1, y + ITEM_HEIGHT - 1, 0xFF000000);
    }

    // ---- focus and input ----

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        order.add(LIST);
        for (int id : ORDER) {
            for (GuiButton b : this.buttons) {
                if (b instanceof Button26 && b.id == id) {
                    order.add(b);
                }
            }
        }
        for (GuiButton b : this.buttons) {
            if (!(b instanceof Button26) && b.visible) {
                order.add(b); // other mods' buttons
            }
        }
        return order;
    }

    @Override
    protected int[] rect(Object o) {
        if (o == LIST) {
            return new int[] { 0, this.top, this.width, this.bottom - this.top };
        }
        return super.rect(o);
    }

    @Override
    protected boolean can(Object o) {
        if (o == LIST) {
            return this.next(-1, 1) >= 0;
        }
        return super.can(o);
    }

    /** Into the list from the keyboard: its selected row, or the first. */
    @Override
    protected void setFocus(Object f, boolean byArrow) {
        super.setFocus(f, byArrow);
        if (f == LIST && Menu26.keyboard && !this.selectable(this.selected())) {
            this.select(this.next(-1, 1));
        }
    }

    /** The next selectable row from index going by step (past the LAN header), or -1. */
    private int next(int index, int step) {
        for (int i = index + step, n = this.size(); i >= 0 && i < n; i += step) {
            if (this.selectable(i)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * keyPressed: F5 refreshes; on the list Enter and Space join, Shift+Up/Down move the server, Up/Down walk the rows
     * and past the end leave the list without a selection; then the screen's focus keys.
     */
    @Override
    public boolean key(char typed, int keyCode) {
        if (keyCode == Keyboard.KEY_F5) {
            this.mc.displayGuiScreen(new GuiMultiplayer(this.host.futureold$parent()));
            return true;
        }
        if (this.focus == LIST) {
            int sel = this.selected();
            boolean server = sel >= 0 && sel < this.servers();
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_SPACE) {
                if (this.selectable(sel)) {
                    this.join(sel);
                }
                return true;
            }
            if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN) {
                Menu26.keyboard = true;
                int step = keyCode == Keyboard.KEY_UP ? -1 : 1;
                if (this.shift()) {
                    if (server && sel + step >= 0 && sel + step < this.servers()) {
                        this.swap(sel, sel + step);
                    }
                    return true;
                }
                int to = this.selectable(sel) ? this.next(sel, step) : this.next(step > 0 ? -1 : this.size(), step);
                if (to >= 0) {
                    this.select(to);
                    return true;
                }
                // past the end: out of the list, without a selection
                this.multiplayer.func_146790_a(-1);
                this.arrow(step > 0 ? Navigation26.DOWN : Navigation26.UP);
                return true;
            }
        }
        return super.key(typed, keyCode);
    }

    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.host.futureold$parent());
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        Menu26.keyboard = false;
        if (this.overList(x, y)) {
            if (button == 0 && this.maxScroll() > 0 && this.overScrollbar(x, y)) {
                this.scrolling = true;
                this.dragY = y;
                this.setFocus(LIST, false);
                return true;
            }
            int index = this.indexAt(x, y);
            if (index >= 0 && button == 0 && this.selectable(index)) {
                long now = Minecraft.getSystemTime();
                boolean doubleClick = now - this.lastClick < 250L && this.lastClickIndex == index;
                this.lastClick = now;
                this.lastClickIndex = index;
                this.setFocus(LIST, false);
                this.select(index);
                if (index < this.servers()) {
                    int rx = x - (this.rowLeft + 2), ry = y - (this.rowTop(index) + 2);
                    if (rightHalf(rx, ry)) {
                        this.join(index);
                    } else if (index > 0 && topLeft(rx, ry)) {
                        this.swap(index, index - 1);
                    } else if (index < this.servers() - 1 && bottomLeft(rx, ry)) {
                        this.swap(index, index + 1);
                    } else if (doubleClick) {
                        this.join(index);
                    }
                } else if (doubleClick) {
                    this.join(index);
                }
                return true;
            }
            if (index >= 0) {
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void mouseReleased(int button) {
        if (button == 0) {
            this.scrolling = false;
        }
    }

    /** AbstractScrollArea.mouseDragged: the scroller follows the mouse. */
    @Override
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

    @Override
    public void mouseScrolled(int x, int y, int wheel) {
        if (wheel != 0 && this.overList(x, y) && this.maxScroll() > 0) {
            this.setScroll(this.scroll - Integer.signum(wheel) * SCROLL_RATE);
        }
    }

    /** removed: the servers' icons go (OnlineServerEntry.close). */
    @Override
    public void close() {
        for (Info info : this.infos.values()) {
            if (info.texture != null) {
                this.mc.getTextureManager()
                    .deleteTexture(info.icon);
            }
        }
        this.infos.clear();
    }
}
