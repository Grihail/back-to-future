package com.futureold.compat;

/** Undoes Hodgepodge's moved crafting grid so the mod draws the player's inventory. */
public final class Hodgepodge {

    /** Hodgepodge's shift of the crafting grid, its output and title. */
    public static final int DX = 2, DY = -4;

    /** Whether Hodgepodge moved the player's crafting grid (MixinContainerPlayerCraftingGrid put it back). */
    public static boolean movedCraftingGrid;

    private Hodgepodge() {}
}
