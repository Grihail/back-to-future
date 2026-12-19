package com.futureold.command;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/**
 * The y of a command in a world kept above 26.3's y (Height.shift): what the player types and reads is 26.3's, the
 * world's own is higher. A relative one ({@code ~}) is from the world's y already; an absolute one is 26.3's. Vanilla's
 * commands with a y — /tp, /setblock, /testforblock, /summon, /playsound, /spawnpoint, /setworldspawn — go by here
 * (mixins/early/command), and so do the mod's.
 */
public final class Coords {

    private Coords() {}

    /** The world's y of a y argument parsed by CommandBase.func_110665_a (its {@code ~} from the world's y). */
    public static double y(World world, double parsed, String arg) {
        return arg.startsWith("~") ? parsed : parsed + Height.shift(world);
    }

    /** {@link #y} of an integer argument (CommandBase.parseIntBounded: no {@code ~}). */
    public static int y(World world, int parsed) {
        return parsed + Height.shift(world);
    }

    /** The world of a command's target: the entity's, else the sender's. */
    public static World world(ICommandSender sender, Entity target) {
        return target != null && target.worldObj != null ? target.worldObj : sender.getEntityWorld();
    }
}
