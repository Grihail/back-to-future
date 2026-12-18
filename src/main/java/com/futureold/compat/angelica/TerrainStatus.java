package com.futureold.compat.angelica;

import com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer;

/**
 * Angelica's terrain, for 26.4's world icon (client/menu/WorldIcons): more than 10 sections drawn and none left to
 * build (26.4's countRenderedSections and hasRenderedAllSections).
 */
public final class TerrainStatus {

    private TerrainStatus() {}

    public static boolean done() {
        CeleritasWorldRenderer r = CeleritasWorldRenderer.getInstanceOrNull();
        return r != null && r.getVisibleChunkCount() > 10 && r.isTerrainRenderComplete();
    }
}
