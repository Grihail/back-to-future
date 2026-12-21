package com.futureold.block;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Bedrock-style snowy leaves: an Overworld-wide frost phase that fades in and out over eight steps with snowfall. */
public final class SnowyLeaves {

    /** The eight steps of the blend. */
    public static final int STEPS = 8;
    /** Ticks of snowfall per step (not known of Bedrock: 15 s, the full blend in 2 min, as long back). */
    public static final int STEP_TICKS = 300;

    private static final Map<World, Data> DATA = new WeakHashMap<>();

    /** The frost of a dimension: ticks of the blend, 0..STEPS * STEP_TICKS. */
    public static final class Data extends WorldSavedData {

        static final String NAME = "futureold_snowy_leaves";
        int ticks;

        public Data(String name) {
            super(name);
        }

        int step() {
            return this.ticks / STEP_TICKS;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            this.ticks = Math.max(0, Math.min(STEPS * STEP_TICKS, tag.getInteger("ticks")));
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            tag.setInteger("ticks", this.ticks);
        }
    }

    private static Data data(World world) {
        Data d = DATA.get(world);
        if (d == null) {
            d = (Data) world.perWorldStorage.loadData(Data.class, Data.NAME);
            if (d == null) {
                d = new Data(Data.NAME);
                world.perWorldStorage.setData(Data.NAME, d);
            }
            DATA.put(world, d);
        }
        return d;
    }

    private static boolean overworld(World world) {
        return world.provider.dimensionId == 0;
    }

    /** The phase of a dimension's leaves, 0 (green) .. STEPS (white). */
    public static int step(World world) {
        return overworld(world) ? data(world).step() : 0;
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)
            || !overworld(event.world)) {
            return;
        }
        World world = event.world;
        Data d = data(world);
        int before = d.step();
        // Use rain strength, not the WorldInfo flag, so dimensions with their own weather work
        int ticks = Math.max(0, Math.min(STEPS * STEP_TICKS, d.ticks + (world.isRaining() ? 1 : -1)));
        if (ticks == d.ticks) {
            return;
        }
        d.ticks = ticks;
        d.markDirty();
        int after = d.step();
        if (after != before) {
            for (Object o : world.playerEntities) {
                if (o instanceof EntityPlayerMP) {
                    SignNet.sendSnowyLeaves((EntityPlayerMP) o, after);
                }
            }
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.player);
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            SignNet.sendSnowyLeaves((EntityPlayerMP) player, step(player.worldObj));
        }
    }
}
