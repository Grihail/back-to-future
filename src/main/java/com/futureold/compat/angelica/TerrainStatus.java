package com.futureold.compat.angelica;

import com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer;

/** Angelica's terrain status for the world icon: more than 10 sections drawn and none left to build. */
public final class TerrainStatus {

    private TerrainStatus() {}

    public static boolean done() {
        CeleritasWorldRenderer r = CeleritasWorldRenderer.getInstanceOrNull();
        return r != null && r.getVisibleChunkCount() > 10 && r.isTerrainRenderComplete();
    }
}
