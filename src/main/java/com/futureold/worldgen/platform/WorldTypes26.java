package com.futureold.worldgen.platform;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;

import com.futureold.ModConfig;
import com.futureold.compat.Height;

/** The 26.4 world types; every world type check goes through here without loading ExtendedHeight. */
public final class WorldTypes26 {

    /** The level-types (server.properties, level.dat). */
    public static final String FULL_NAME = "default_26_3", LOW_NAME = "normal_26_3";

    /** 26.4's height, −64…319; null without ExtendedHeight. */
    public static WorldType full;
    /** 1.7.10's height, 0…255 ({@link LowWorld}). */
    public static WorldType low;

    private WorldTypes26() {}

    /** Pre-init. */
    public static void register() {
        if (Height.LOADED) {
            full = WorldType26.register();
            low = WorldType26.low();
        } else {
            low = new NormalType26();
        }
    }

    public static boolean is26(WorldType type) {
        return type != null && (type == full || type == low);
    }

    /** The world's overworld, Nether and End are 26.4's (both sides). */
    public static boolean is26(World world) {
        return world != null && world.getWorldInfo() != null && is26(world.getWorldInfo().getTerrainType());
    }

    /** The world is of 26.4's height ("Default (26.3)" with ExtendedHeight; both sides). */
    public static boolean isFull(World world) {
        return full != null && world.getWorldInfo() != null && world.getWorldInfo().getTerrainType() == full;
    }

    public static boolean isLow(World world) {
        return low != null && world.getWorldInfo().getTerrainType() == low;
    }

    /** Whether new "Default" worlds use the low 26.4 type (off with ModConfig.newDefaultWorld). */
    public static boolean replacesDefault() {
        return low != null && ModConfig.newDefaultWorld;
    }

    /** The type of a new world asked for as this one (a dedicated server's level-type). */
    public static WorldType forNew(WorldType type) {
        return type == WorldType.DEFAULT && replacesDefault() ? low : type;
    }

    /** The type the world creation screen opens with, or null: 1.7.10's own. */
    public static WorldType first() {
        return full != null ? full : replacesDefault() ? low : null;
    }

    /** Whether the world creation screen lists this type. */
    public static boolean listed(WorldType type) {
        return type == WorldType.DEFAULT ? !replacesDefault() : type != low || full == null || replacesDefault();
    }
}
