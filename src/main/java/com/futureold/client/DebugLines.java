package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * The mod's lines on the F3 screen (left, after the game's): Bedrock's snowy leaves (the phase, and for the leaves
 * looked at why they are or are not frosted — client/SnowyLeaves), 26.3's fog in the open (client/WorldFog) and, in a
 * world "Default (26.3)", the vanilla biome other mods see at the player (the chunk's array: worldgen/platform/
 * VanillaBiomes) next to 26.3's. In a world kept above 26.3's y (compat/Height.shift) the game's "y:" line is 26.3's y,
 * what the player types into commands, and the y other mods see is told after it.
 */
public final class DebugLines {

    @SubscribeEvent
    public void onText(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!mc.gameSettings.showDebugInfo || mc.theWorld == null) {
            return;
        }
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            event.left.add(SnowyLeaves.debug(mc.theWorld, hit.blockX, hit.blockY, hit.blockZ));
        } else {
            event.left.add(SnowyLeaves.debug(null, 0, 0, 0));
        }
        event.left.add(WorldFog.debug());
        event.left.add(WorldFog.drawnDebug());
        int shift = com.futureold.compat.Height.shift(mc.theWorld);
        if (shift != 0 && mc.thePlayer != null) {
            for (int i = 0; i < event.left.size(); i++) {
                String line = event.left.get(i);
                if (line != null && line.startsWith("y: ")) {
                    // GuiIngameForge.renderHUDText's line, at 26.3's y
                    event.left.set(i, String.format("y: %.3f (feet pos, %.3f eyes pos)", mc.thePlayer.boundingBox.minY - shift,
                        mc.thePlayer.posY - shift));
                } else if (line != null && line.startsWith("lc: ")) {
                    // the top of the highest section, "lc: N b: ...", at 26.3's y
                    int end = line.indexOf(' ', 4);
                    try {
                        int lc = Integer.parseInt(line.substring(4, end < 0 ? line.length() : end));
                        event.left.set(i, "lc: " + (lc - shift) + (end < 0 ? "" : line.substring(end)));
                    } catch (NumberFormatException ignored) {}
                }
            }
            event.left.add("[Height 26.3] y " + (net.minecraft.util.MathHelper.floor_double(mc.thePlayer.boundingBox.minY) - shift)
                + ", to other mods " + net.minecraft.util.MathHelper.floor_double(mc.thePlayer.boundingBox.minY));
        }
        if (com.futureold.worldgen.platform.Biomes3D.has26(mc.theWorld) && mc.thePlayer != null) {
            int x = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posX);
            int y = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posY);
            int z = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posZ);
            net.minecraft.world.biome.BiomeGenBase vanilla = mc.theWorld.getBiomeGenForCoords(x, z);
            net.minecraft.world.biome.BiomeGenBase own = com.futureold.worldgen.platform.Biomes3D.point(mc.theWorld, x, y, z);
            event.left.add("[Biome 26.3] " + own.biomeName + ", to other mods " + vanilla.biomeName + " (" + vanilla.biomeID + ")");
        }
    }
}
