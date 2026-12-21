package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.item.ExplorerMaps;
import com.futureold.item.ItemExplorerMap;

/** Explorer map: 1.7.10's map plus the stack's marks, in hand and in frames. */
public final class ExplorerMapRender implements IItemRenderer {

    private static final Map<String, ResourceLocation> SPRITES = new HashMap<>();

    /** Call in init: the explorer maps' renderer in the hand. */
    public static void register() {
        ExplorerMapRender r = new ExplorerMapRender();
        for (Object o : Item.itemRegistry) {
            if (o instanceof ItemExplorerMap) {
                MinecraftForgeClient.registerItemRenderer((Item) o, r);
            }
        }
    }

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.FIRST_PERSON_MAP;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return false;
    }

    /** ItemRenderer's map with its marks (data: the player, the texture manager, the map's data). */
    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        MapData map = data.length > 2 && data[2] instanceof MapData ? (MapData) data[2] : null;
        if (map != null) {
            Minecraft.getMinecraft().entityRenderer.getMapItemRenderer()
                .func_148250_a(map, false);
            drawMarks(item, false);
        }
    }

    /** The stack's marks over its map as MapItemRenderer leaves it (the map's 128 by 128, before its icons' matrix). */
    public static void drawMarks(ItemStack stack, boolean inFrame) {
        int i = 0;
        Tessellator t = Tessellator.instance;
        for (Object[] mark : ExplorerMaps.marks(stack)) {
            ExplorerMaps.Decoration d = ExplorerMaps.decorations()
                .get((String) mark[0]);
            if (d == null || inFrame && !d.frame) {
                continue;
            }
            ResourceLocation sprite = SPRITES.computeIfAbsent(
                d.asset,
                a -> new ResourceLocation(FutureOld.MOD_ID, "textures/map/decorations/" + a + ".png"));
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(sprite);
            GL11.glPushMatrix();
            GL11.glTranslatef((Byte) mark[1] / 2.0F + 64.0F, (Byte) mark[2] / 2.0F + 64.0F, -0.02F);
            GL11.glRotatef((Byte) mark[3] * 360 / 16.0F, 0.0F, 0.0F, 1.0F);
            GL11.glScalef(4.0F, 4.0F, 3.0F);
            GL11.glTranslatef(-0.125F, 0.125F, 0.0F);
            // over the players' icons (26.3 draws later decorations nearer)
            double z = -0.001D * (i + 1);
            t.startDrawingQuads();
            t.addVertexWithUV(-1.0D, 1.0D, z, 0.0D, 0.0D);
            t.addVertexWithUV(1.0D, 1.0D, z, 1.0D, 0.0D);
            t.addVertexWithUV(1.0D, -1.0D, z, 1.0D, 1.0D);
            t.addVertexWithUV(-1.0D, -1.0D, z, 0.0D, 1.0D);
            t.draw();
            GL11.glPopMatrix();
            i++;
        }
    }
}
