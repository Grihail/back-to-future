package com.futureold.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.block.SmithingTable;
import com.futureold.entity.EntityArmorStand;
import com.futureold.item.ItemSmithingTemplate;

/** Smithing table screen: cycling slot icons, error icon, tooltips and the result on an armor stand. */
final class SmithingGui extends GuiContainer {

    private static final ResourceLocation BG = WorkstationGuis.texture("gui/container/smithing");
    private static final ResourceLocation ERROR = WorkstationGuis.texture("gui/smithing/error");
    private static final List<String> TEMPLATE_ICONS = Arrays
        .asList("smithing_template_armor_trim", "smithing_template_netherite_upgrade");

    private final SmithingTable.ContainerSmithing menu;
    private final InventoryPlayer player;
    private final Cycling[] icons = { new Cycling(0), new Cycling(1), new Cycling(2) };
    private EntityArmorStand stand;
    private ItemStack shown;

    SmithingGui(InventoryPlayer player, World world, int x, int y, int z) {
        super(new SmithingTable.ContainerSmithing(player, world, x, y, z));
        this.menu = (SmithingTable.ContainerSmithing) this.inventorySlots;
        this.player = player;
        this.ySize = 166;
    }

    /** CyclingSlotBackground. */
    private final class Cycling {

        final int slot;
        List<String> list = Collections.emptyList();
        int tick, index;

        Cycling(int slot) {
            this.slot = slot;
        }

        void tick(List<String> icons) {
            if (!this.list.equals(icons)) {
                this.list = icons;
                this.index = 0;
            }
            if (!this.list.isEmpty() && ++this.tick % 30 == 0) {
                this.index = (this.index + 1) % this.list.size();
            }
        }

        void draw(float partial) {
            Slot s = SmithingGui.this.inventorySlots.getSlot(this.slot);
            if (this.list.isEmpty() || s.getHasStack()) {
                return;
            }
            float alpha = this.list.size() > 1 && this.tick >= 30 ? Math.min(this.tick % 30 + partial, 4.0F) / 4.0F
                : 1.0F;
            if (alpha < 1.0F) {
                icon(this.list.get(Math.floorMod(this.index - 1, this.list.size())), 1.0F - alpha, s);
            }
            icon(this.list.get(this.index), alpha, s);
        }

        private void icon(String name, float alpha, Slot s) {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
            WorkstationGuis.sprite(
                SmithingGui.this.mc,
                WorkstationGuis.texture("gui/smithing/" + name),
                SmithingGui.this.guiLeft + s.xDisplayPosition,
                SmithingGui.this.guiTop + s.yDisplayPosition,
                16,
                16);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /** The template in its slot, or null. */
    private ItemSmithingTemplate template() {
        ItemStack t = this.inventorySlots.getSlot(0)
            .getStack();
        return t != null && t.getItem() instanceof ItemSmithingTemplate ? (ItemSmithingTemplate) t.getItem() : null;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ItemSmithingTemplate t = template();
        this.icons[0].tick(TEMPLATE_ICONS);
        this.icons[1].tick(t != null ? Arrays.asList(t.baseIcons()) : Collections.<String>emptyList());
        this.icons[2].tick(t != null ? Arrays.asList(t.additionIcons()) : Collections.<String>emptyList());
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        this.fontRendererObj.drawString(I18n.format("container.upgrade"), 44, 15, 0x404040);
        this.fontRendererObj.drawString(I18n.format(this.player.getInventoryName()), 8, this.ySize - 94, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BG);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        for (Cycling c : this.icons) {
            c.draw(partial);
        }
        if (this.menu.error) {
            WorkstationGuis.sprite(this.mc, ERROR, this.guiLeft + 65, this.guiTop + 46, 28, 21);
        }
        drawStand();
    }

    /** updateArmorStandPreview and the entity drawn in (121, 20)-(161, 80), scale 25, turned 210 and tipped 25. */
    private void drawStand() {
        ItemStack result = this.inventorySlots.getSlot(3)
            .getStack();
        if (this.stand == null) {
            this.stand = new EntityArmorStand(this.mc.theWorld);
        }
        if (result != this.shown) {
            this.shown = result;
            for (int i = 0; i <= 4; i++) {
                this.stand.setCurrentItemOrArmor(i, null);
            }
            if (result != null) {
                int slot = result.getItem() instanceof ItemArmor ? 4 - ((ItemArmor) result.getItem()).armorType : 0;
                this.stand.setCurrentItemOrArmor(slot, result.copy());
            }
        }
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        GL11.glPushMatrix();
        GL11.glTranslatef(this.guiLeft + 141.0F, this.guiTop + 50.0F, 50.0F);
        GL11.glScalef(-25.0F, 25.0F, 25.0F);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(25.0F, 1.0F, 0.0F, 0.0F);
        GL11.glTranslatef(0.0F, -1.0F, 0.0F);
        RenderHelper.enableStandardItemLighting();
        this.stand.renderYawOffset = this.stand.prevRenderYawOffset = 210.0F;
        this.stand.rotationYaw = this.stand.prevRotationYaw = 210.0F;
        this.stand.rotationYawHead = this.stand.prevRotationYawHead = 210.0F;
        RenderManager.instance.playerViewY = 180.0F;
        RenderManager.instance.renderEntityWithPosYaw(this.stand, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F);
        GL11.glPopMatrix();
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    /** extractOnboardingTooltips. */
    @Override
    public void drawScreen(int mx, int my, float partial) {
        super.drawScreen(mx, my, partial);
        String tip = null;
        if (this.menu.error && func_146978_c(65, 46, 28, 21, mx, my)) {
            tip = I18n.format("container.upgrade.error_tooltip");
        }
        for (int i = 0; i < 3; i++) {
            Slot s = this.inventorySlots.getSlot(i);
            if (!func_146978_c(s.xDisplayPosition, s.yDisplayPosition, 16, 16, mx, my)) {
                continue;
            }
            if (this.inventorySlots.getSlot(0)
                .getStack() == null) {
                if (i == 0) {
                    tip = I18n.format("container.upgrade.missing_template_tooltip");
                }
            } else if (template() != null && !s.getHasStack()) {
                if (i == 1) {
                    tip = template().baseSlotDescription();
                } else if (i == 2) {
                    tip = template().additionsSlotDescription();
                }
            }
        }
        if (tip != null) {
            func_146283_a(this.fontRendererObj.listFormattedStringToWidth(tip, 115), mx, my);
        }
    }
}
