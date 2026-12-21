package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.futureold.block.Vault;

/** Vault renderer: the item it shows, spinning in the middle. */
public class VaultRender extends TileEntitySpecialRenderer {

    private EntityItem shown;

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partial) {
        if (!(te instanceof Vault) || te.getWorldObj() == null) {
            return;
        }
        Vault vault = (Vault) te;
        ItemStack item = vault.displayItem();
        if (item == null) {
            return;
        }
        if (this.shown == null || this.shown.worldObj != te.getWorldObj()) {
            this.shown = new EntityItem(te.getWorldObj());
        }
        this.shown.setEntityItemStack(item);
        this.shown.hoverStart = 0.0F;
        this.shown.age = 0;
        // Mth.rotLerp
        float d = vault.currentSpin - vault.previousSpin;
        while (d < -180.0F) {
            d += 360.0F;
        }
        while (d >= 180.0F) {
            d -= 360.0F;
        }
        float spin = vault.previousSpin + partial * d;
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 0.4D, z + 0.5D);
        GL11.glRotatef(spin, 0.0F, 1.0F, 0.0F);
        boolean frame = RenderItem.renderInFrame;
        RenderItem.renderInFrame = false;
        RenderManager.instance.renderEntityWithPosYaw(this.shown, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        RenderItem.renderInFrame = frame;
        GL11.glPopMatrix();
    }
}
