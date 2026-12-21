package com.futureold.client;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.ContainerNautilus;
import com.futureold.entity.EntityModNautilus;

/** Nautilus inventory screen: saddle and armor slots and the nautilus following the mouse. */
final class NautilusGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/nautilus");
    private static final ResourceLocation SLOT = WorkstationGuis.texture("gui/horse/slot");
    private static final ResourceLocation SADDLE = WorkstationGuis.texture("gui/horse/saddle");
    private static final ResourceLocation ARMOR = WorkstationGuis.texture("gui/horse/nautilus_armor_inventory");

    private final EntityModNautilus nautilus;
    private float xMouse;
    private float yMouse;

    NautilusGui(InventoryPlayer player, EntityModNautilus nautilus) {
        super(new ContainerNautilus(player, nautilus));
        this.nautilus = nautilus;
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
        this.fontRendererObj.drawString(this.nautilus.getCommandSenderName(), 8, 6, 0x404040);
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
        if (this.nautilus.canUseEquipmentSlots()) {
            WorkstationGuis.sprite(this.mc, SLOT, xo + 7, yo + 35 - 18, 18, 18);
            WorkstationGuis.sprite(this.mc, SLOT, xo + 7, yo + 35, 18, 18);
            for (int i = 0; i < 2; i++) {
                Slot s = (Slot) this.inventorySlots.inventorySlots.get(i);
                if (!s.getHasStack()) {
                    WorkstationGuis.sprite(
                        this.mc,
                        i == 0 ? SADDLE : ARMOR,
                        xo + s.xDisplayPosition,
                        yo + s.yDisplayPosition,
                        16,
                        16);
                }
            }
        }
        GuiInventory.func_147046_a(
            xo + 52,
            yo + 60,
            17,
            xo + 52 - this.xMouse,
            yo + 60 - 50 - this.yMouse,
            this.nautilus);
    }
}
