package com.futureold.compat;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.extendedheight.api.gen.CubeEvent;

/** ExtendedHeight event handlers; registered only when the mod is loaded. */
public final class HeightEvents {

    @SubscribeEvent
    public void onCubeLoad(CubeEvent.Load event) {
        com.futureold.entity.Pois.scanCube(event.world, event.cx, event.cy, event.cz);
    }
}
