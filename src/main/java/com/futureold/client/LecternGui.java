package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BlockLectern;

/** Lectern screen: shows the book, turns pages on the server, Take Book only for players who may build. */
public final class LecternGui extends GuiContainer {

    private static final ResourceLocation BOOK = new ResourceLocation("textures/gui/book.png");
    private static final int WIDTH = 192;
    private static final int HEIGHT = 192;

    private final BlockLectern.ContainerLectern menu;
    private PageButton next;
    private PageButton prev;

    LecternGui(EntityPlayer player) {
        this(BlockLectern.ContainerLectern.client(player.inventory));
    }

    private LecternGui(BlockLectern.ContainerLectern menu) {
        super(menu);
        this.menu = menu;
        this.xSize = WIDTH;
        this.ySize = HEIGHT;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        int k = (this.width - WIDTH) / 2;
        int y = 4 + HEIGHT;
        if (this.mc.thePlayer.capabilities.allowEdit) {
            this.buttonList.add(new GuiButton(0, this.width / 2 - 98 - 2, y, 98, 20, I18n.format("gui.done")));
            this.buttonList.add(new GuiButton(3, this.width / 2 + 2, y, 98, 20, I18n.format("futureold.lectern.take_book")));
        } else {
            this.buttonList.add(new GuiButton(0, this.width / 2 - 100, y, 200, 20, I18n.format("gui.done")));
        }
        this.next = new PageButton(2, k + 120, 2 + 154, true);
        this.prev = new PageButton(1, k + 38, 2 + 154, false);
        this.buttonList.add(this.next);
        this.buttonList.add(this.prev);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.thePlayer.closeScreen();
        } else {
            this.mc.playerController.sendEnchantPacket(this.menu.windowId, button.id);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        int page = this.menu.getPage();
        int count = Math.max(1, this.menu.pageCount());
        this.next.visible = page < count - 1;
        this.prev.visible = page > 0;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BOOK);
        int k = (this.width - WIDTH) / 2;
        drawTexturedModalRect(k, 2, 0, 0, WIDTH, HEIGHT);
        String indicator = I18n.format("book.pageIndicator", page + 1, count);
        int w = this.fontRendererObj.getStringWidth(indicator);
        this.fontRendererObj.drawString(indicator, k - w + WIDTH - 44, 2 + 16, 0);
        this.fontRendererObj.drawSplitString(this.menu.pageText(page), k + 36, 2 + 16 + 16, 116, 0);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {}

    /** BookViewScreen's page buttons (1.7.10's book's arrows). */
    private static final class PageButton extends GuiButton {

        private final boolean forward;

        PageButton(int id, int x, int y, boolean forward) {
            super(id, x, y, 23, 13, "");
            this.forward = forward;
        }

        @Override
        public void drawButton(Minecraft mc, int mx, int my) {
            if (!this.visible) {
                return;
            }
            boolean over = mx >= this.xPosition && my >= this.yPosition && mx < this.xPosition + this.width
                && my < this.yPosition + this.height;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager()
                .bindTexture(BOOK);
            drawTexturedModalRect(this.xPosition, this.yPosition, over ? 23 : 0, this.forward ? 192 : 205, 23, 13);
        }
    }
}
