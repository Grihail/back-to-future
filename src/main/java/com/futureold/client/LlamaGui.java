package com.futureold.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.ContainerLlama;
import com.futureold.entity.EntityLlama;

/** Llama inventory screen: chest columns, body slot and the llama. */
final class LlamaGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/horse");
    private static final ResourceLocation CHEST_SLOTS = WorkstationGuis.texture("gui/horse/chest_slots");
    private static final ResourceLocation SLOT = WorkstationGuis.texture("gui/horse/slot");
    private static final ResourceLocation LLAMA_ARMOR = WorkstationGuis.texture("gui/horse/llama_armor");

    private final EntityLlama llama;
    private final int inventoryColumns;
    private float xMouse;
    private float yMouse;

    LlamaGui(InventoryPlayer player, EntityLlama llama) {
        super(new ContainerLlama(player, llama));
        this.llama = llama;
        this.inventoryColumns = llama.getInventoryColumns();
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
        this.fontRendererObj.drawString(this.llama.getCommandSenderName(), 8, 6, 0x404040);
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
        if (this.inventoryColumns > 0) {
            this.mc.getTextureManager()
                .bindTexture(CHEST_SLOTS);
            Gui.func_146110_a(xo + 79, yo + 17, 0, 0, this.inventoryColumns * 18, 54, 90, 54);
        }
        // the armor slot (Llama: canUseSlot(BODY)), its empty icon
        WorkstationGuis.sprite(this.mc, SLOT, xo + 7, yo + 35, 18, 18);
        Slot body = (Slot) this.inventorySlots.inventorySlots.get(0);
        if (!body.getHasStack()) {
            WorkstationGuis
                .sprite(this.mc, LLAMA_ARMOR, xo + body.xDisplayPosition, yo + body.yDisplayPosition, 16, 16);
        }
        // extractEntityInInventoryFollowsMouse(xo + 26, yo + 18, xo + 78, yo + 70, 17, 0.25): its box's middle
        GuiInventory.func_147046_a(
            xo + 52,
            yo + 60,
            17,
            xo + 52 - this.xMouse,
            yo + 60 - 50 - this.yMouse,
            this.llama);
    }
}
