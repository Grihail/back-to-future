package com.futureold.client;

import java.util.Collections;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BlockCrafter;

/** Crafter screen: toggleable slots, the redstone arrow and the result preview. */
final class CrafterGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/crafter");
    private static final ResourceLocation DISABLED = WorkstationGuis.texture("gui/crafter/disabled_slot");
    private static final ResourceLocation POWERED = WorkstationGuis.texture("gui/crafter/powered_redstone");
    private static final ResourceLocation UNPOWERED = WorkstationGuis.texture("gui/crafter/unpowered_redstone");

    private final BlockCrafter.ContainerCrafter menu;
    private final InventoryPlayer player;

    CrafterGui(InventoryPlayer player, BlockCrafter.Tile tile) {
        super(new BlockCrafter.ContainerCrafter(player, tile));
        this.menu = (BlockCrafter.ContainerCrafter) this.inventorySlots;
        this.player = player;
        this.ySize = 166;
    }

    private static boolean isGrid(Slot slot) {
        return slot != null && slot.slotNumber < 9;
    }

    /** slotClicked: an empty slot of the grid turned off or on, before the click itself. */
    @Override
    protected void handleMouseClick(Slot slot, int index, int button, int mode) {
        if (isGrid(slot) && !slot.getHasStack()) {
            if (mode == 0) {
                if (this.menu.isDisabled(index)) {
                    setSlot(index, true);
                } else if (this.player.getItemStack() == null) {
                    setSlot(index, false);
                }
            } else if (mode == 2) {
                ItemStack hotbar = this.player.getStackInSlot(button);
                if (this.menu.isDisabled(index) && hotbar != null) {
                    setSlot(index, true);
                }
            }
        }
        super.handleMouseClick(slot, index, button, mode);
    }

    private void setSlot(int slot, boolean enabled) {
        this.menu.setSlotEnabled(slot, enabled);
        this.mc.playerController.sendEnchantPacket(this.menu.windowId, slot * 2 + (enabled ? 1 : 0));
        this.mc.getSoundHandler()
            .playSound(
                PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), enabled ? 1.0F : 0.75F));
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BG);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        // The slots that are off (they are empty), and the redstone arrow
        for (int i = 0; i < 9; i++) {
            if (this.menu.isDisabled(i)) {
                Slot s = (Slot) this.inventorySlots.inventorySlots.get(i);
                WorkstationGuis.sprite(
                    this.mc,
                    DISABLED,
                    this.guiLeft + s.xDisplayPosition - 1,
                    this.guiTop + s.yDisplayPosition - 1,
                    18,
                    18);
            }
        }
        WorkstationGuis.sprite(
            this.mc,
            this.menu.isPowered() ? POWERED : UNPOWERED,
            this.width / 2 + 9,
            this.height / 2 - 48,
            16,
            16);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        super.drawScreen(mouseX, mouseY, partial);
        // "Click to disable slot" over an empty slot that is on, with nothing held
        Slot hovered = slotAt(mouseX, mouseY);
        if (isGrid(hovered) && !hovered.getHasStack()
            && !this.menu.isDisabled(hovered.slotNumber)
            && this.player.getItemStack() == null) {
            func_146283_a(Collections.singletonList(I18n.format("gui.togglable_slot")), mouseX, mouseY);
        }
    }

    private Slot slotAt(int mouseX, int mouseY) {
        for (Object o : this.inventorySlots.inventorySlots) {
            Slot s = (Slot) o;
            if (func_146978_c(s.xDisplayPosition, s.yDisplayPosition, 16, 16, mouseX, mouseY)) {
                return s;
            }
        }
        return null;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = I18n.format("container.crafter");
        this.fontRendererObj
            .drawString(title, (this.xSize - this.fontRendererObj.getStringWidth(title)) / 2, 6, 0x404040);
        this.fontRendererObj.drawString(I18n.format("container.inventory"), 8, this.ySize - 96 + 2, 0x404040);
    }
}
