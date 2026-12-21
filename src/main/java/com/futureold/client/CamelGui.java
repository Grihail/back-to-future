package com.futureold.client;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.ContainerCamel;
import com.futureold.entity.EntityCamel;

/** Camel inventory screen: saddle slot for grown camels, no armor slot. */
final class CamelGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/horse");
    private static final ResourceLocation SLOT = WorkstationGuis.texture("gui/horse/slot");
    private static final ResourceLocation SADDLE = WorkstationGuis.texture("gui/horse/saddle");

    private final EntityCamel camel;
    private float xMouse;
    private float yMouse;

    CamelGui(InventoryPlayer player, EntityCamel camel) {
        super(new ContainerCamel(player, camel));
        this.camel = camel;
        this.ySize = 166;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        this.xMouse = mouseX;
        this.yMouse = mouseY;
        super.drawScreen(mouseX, mouseY, partial);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        this.fontRendererObj.drawString(this.camel.getCommandSenderName(), 8, 6, 0x404040);
        this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, this.ySize - 96 + 2, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int xo = this.guiLeft;
        int yo = this.guiTop;
        this.mc.getTextureManager()
            .bindTexture(BG);
        drawTexturedModalRect(xo, yo, 0, 0, this.xSize, this.ySize);
        if (this.camel.canUseSaddleSlot()) {
            WorkstationGuis.sprite(this.mc, SLOT, xo + 7, yo + 35 - 18, 18, 18);
            Slot saddle = (Slot) this.inventorySlots.inventorySlots.get(0);
            if (!saddle.getHasStack()) {
                WorkstationGuis
                    .sprite(this.mc, SADDLE, xo + saddle.xDisplayPosition, yo + saddle.yDisplayPosition, 16, 16);
            }
        }
        // extractEntityInInventoryFollowsMouse(xo + 26, yo + 18, xo + 78, yo + 70, 17, 0.25): its box's middle
        GuiInventory.func_147046_a(
            xo + 52,
            yo + 60,
            17,
            xo + 52 - this.xMouse,
            yo + 60 - 50 - this.yMouse,
            this.camel);
    }
}
