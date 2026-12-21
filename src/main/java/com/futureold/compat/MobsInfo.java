package com.futureold.compat;

import net.minecraftforge.common.MinecraftForge;

import com.futureold.FutureOld;
import com.kuba6000.mobsinfo.api.event.PreMobRegistrationEvent;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MobsInfo soft dependency: it shows other mods' mobs; vanilla's and ours are in our own NEI tab. */
public final class MobsInfo {

    private MobsInfo() {}

    /** Call in init. */
    public static void register() {
        if (Loader.isModLoaded("mobsinfo")) {
            MinecraftForge.EVENT_BUS.register(new LeaveOut());
        }
    }

    public static final class LeaveOut {

        /** Cancelled: the mob is not added to MobsInfo's NEI (fired on both sides). */
        @SubscribeEvent
        public void onMob(PreMobRegistrationEvent event) {
            Class<?> c = event.recipe.entity == null ? null : event.recipe.entity.getClass();
            if (event.currentMob.startsWith(FutureOld.MOD_ID + ".") || c != null && (c.getName()
                .startsWith("net.minecraft.")
                || c.getName()
                    .startsWith("com.futureold."))) {
                event.setCanceled(true);
            }
        }
    }
}
