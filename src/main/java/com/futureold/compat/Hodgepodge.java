package com.futureold.compat;

/**
 * Hodgepodge's moveInventoryCraftingGrid (its own inventory texture, the player's 2x2 crafting grid, its output and
 * title 2 pixels right and 4 up) undone: the mod draws the player's inventory, Modern Poses' off hand slot in it.
 * Without Hodgepodge, or with the option off, nothing changes. No Hodgepodge class is used: the slots tell.
 */
public final class Hodgepodge {

    /** Hodgepodge's shift of the crafting grid, its output and title. */
    public static final int DX = 2, DY = -4;

    /** Whether Hodgepodge moved the player's crafting grid (MixinContainerPlayerCraftingGrid put it back). */
    public static boolean movedCraftingGrid;

    private Hodgepodge() {}
}
