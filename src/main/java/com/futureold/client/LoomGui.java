package com.futureold.client;

import java.util.List;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.block.BlockLoom;

/** Loom screen: pattern grid, result banner, or an error when the banner has all its layers. */
final class LoomGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/loom");
    private static final ResourceLocation PATTERN = WorkstationGuis.texture("gui/loom/pattern");
    private static final ResourceLocation SELECTED = WorkstationGuis.texture("gui/loom/pattern_selected");
    private static final ResourceLocation HIGHLIGHTED = WorkstationGuis.texture("gui/loom/pattern_highlighted");
    private static final ResourceLocation SCROLLER = WorkstationGuis.texture("gui/loom/scroller");
    private static final ResourceLocation SCROLLER_OFF = WorkstationGuis.texture("gui/loom/scroller_disabled");
    private static final ResourceLocation ERROR = WorkstationGuis.texture("gui/loom/error");
    private static final ResourceLocation BANNER_SLOT = WorkstationGuis.texture("gui/loom/banner");
    private static final ResourceLocation DYE_SLOT = WorkstationGuis.texture("gui/loom/dye");
    private static final ResourceLocation PATTERN_SLOT = WorkstationGuis.texture("gui/loom/banner_pattern");
    private static final int LEFT = 60, TOP = 13, COLS = 4, ROWS = 4, S = 14;
    /** The flag's front on the 64 x 64 banner textures. */
    private static final float U0 = 1.0F / 64, U1 = 21.0F / 64, V0 = 1.0F / 64, V1 = 41.0F / 64;

    private final BlockLoom.ContainerLoom menu;
    private final InventoryPlayer player;
    private int row;
    private boolean scrolling;

    LoomGui(InventoryPlayer player, World world, int x, int y, int z) {
        super(new BlockLoom.ContainerLoom(player, world, x, y, z));
        this.menu = (BlockLoom.ContainerLoom) this.inventorySlots;
        this.player = player;
        this.ySize = 166;
    }

    private int hidden() {
        if (!this.menu.showsPatterns()) {
            return 0;
        }
        return Math.max(
            0,
            (this.menu.selectable()
                .size() + COLS - 1) / COLS - ROWS);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        this.fontRendererObj.drawString(I18n.format("container.loom"), 8, 4, 0x404040);
        this.fontRendererObj.drawString(I18n.format(this.player.getInventoryName()), 8, this.ySize - 94, 0x404040);
    }

    /** A banner texture's flag front at a place and size, in a color. */
    private void flag(String texture, int color, int x, int y, int w, int h) {
        this.mc.getTextureManager()
            .bindTexture(ContainerRenders.texture("entity/banner/" + texture));
        GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, this.zLevel, U0, V1);
        t.addVertexWithUV(x + w, y + h, this.zLevel, U1, V1);
        t.addVertexWithUV(x + w, y, this.zLevel, U1, V0);
        t.addVertexWithUV(x, y, this.zLevel, U0, V0);
        t.draw();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BG);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        int l = this.guiLeft, t = this.guiTop;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (this.menu.banner() == null) {
            WorkstationGuis.sprite(this.mc, BANNER_SLOT, l + 13, t + 26, 16, 16);
        }
        if (this.menu.dye() == null) {
            WorkstationGuis.sprite(this.mc, DYE_SLOT, l + 33, t + 26, 16, 16);
        }
        if (this.menu.patternItem() == null) {
            WorkstationGuis.sprite(this.mc, PATTERN_SLOT, l + 23, t + 45, 16, 16);
        }
        this.row = Math.min(this.row, hidden());
        int sy = hidden() == 0 ? 0 : 41 * this.row / hidden();
        WorkstationGuis.sprite(this.mc, hidden() > 0 ? SCROLLER : SCROLLER_OFF, l + 119, t + 13 + sy, 12, 15);
        ItemStack result = this.inventorySlots.getSlot(3)
            .getStack();
        if (result != null && result.getItem() instanceof BlockBanner.ItemBanner) {
            flag("base", ((BlockBanner.ItemBanner) result.getItem()).tint(), l + 141, t + 8, 20, 40);
            for (BannerPatterns.Layer layer : BannerPatterns.of(result)) {
                flag(layer.pattern, BlockBanner.COLORS[layer.color], l + 141, t + 8, 20, 40);
            }
        } else if (this.menu.full()) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            WorkstationGuis.sprite(this.mc, ERROR, l + 143 - 5, t + 57 - 5, 26, 26);
        }
        if (this.menu.showsPatterns()) {
            List<String> list = this.menu.selectable();
            for (int i = this.row * COLS; i < Math.min(list.size(), (this.row + ROWS) * COLS); i++) {
                int k = i - this.row * COLS;
                int x = l + LEFT + k % COLS * S, y = t + TOP + k / COLS * S;
                boolean over = mx >= x && my >= y && mx < x + S && my < y + S;
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                WorkstationGuis
                    .sprite(this.mc, i == this.menu.selected ? SELECTED : over ? HIGHLIGHTED : PATTERN, x, y, S, S);
                // 26.3's extractBannerOnButton: the flag's front at 5 x 10, the pattern white on gray
                drawRect(x + 4, y + 2, x + 9, y + 12, 0xFF000000 | BlockBanner.COLORS[7]);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                flag(list.get(i), 0xFFFFFF, x + 4, y + 2, 5, 10);
            }
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        super.drawScreen(mx, my, partial);
        int i = at(mx, my);
        if (i >= 0) {
            int color = Math.max(0, BannerPatterns.dyeColor(this.menu.dye()));
            String key = FutureOld.MOD_ID + ".banner."
                + this.menu.selectable()
                    .get(i)
                + "."
                + BannerPatterns.COLOR_NAMES[color];
            drawCreativeTabHoveringText(StatCollector.translateToLocal(key), mx, my);
        }
    }

    /** The pattern under the mouse, or -1. */
    private int at(int mx, int my) {
        if (!this.menu.showsPatterns()) {
            return -1;
        }
        int x = mx - this.guiLeft - LEFT, y = my - this.guiTop - TOP;
        if (x < 0 || y < 0 || x >= COLS * S || y >= ROWS * S) {
            return -1;
        }
        int i = (this.row + y / S) * COLS + x / S;
        return i < this.menu.selectable()
            .size() ? i : -1;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        int i = at(mx, my);
        if (i >= 0 && this.menu.enchantItem(this.mc.thePlayer, i)) {
            this.mc.getSoundHandler()
                .playSound(
                    PositionedSoundRecord
                        .func_147674_a(new ResourceLocation(FutureOld.MOD_ID, "ui.loom.select_pattern"), 1.0F));
            this.mc.playerController.sendEnchantPacket(this.menu.windowId, i);
            return;
        }
        int x = mx - this.guiLeft - 119, y = my - this.guiTop - 13;
        this.scrolling = x >= 0 && x < 12 && y >= 0 && y < 56 && hidden() > 0;
        super.mouseClicked(mx, my, button);
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (this.scrolling) {
            float f = (my - this.guiTop - 13 - 7.5F) / 41.0F;
            this.row = Math.max(0, Math.min(hidden(), Math.round(f * hidden())));
            return;
        }
        super.mouseClickMove(mx, my, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mx, int my, int button) {
        if (button != -1) {
            this.scrolling = false;
        }
        super.mouseMovedOrUp(mx, my, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && hidden() > 0) {
            this.row = Math.max(0, Math.min(hidden(), this.row - Integer.signum(wheel)));
        }
    }

}
