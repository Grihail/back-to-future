package com.futureold;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.DimensionManager;

/**
 * Each world's own difficulty, as 26.4 keeps it (since 1.8): in level.dat ("Difficulty", a byte), set by the world
 * creation screen (carried by WorldSettings to the new WorldInfo) and by whatever sets the server's difficulty
 * (MinecraftServer.func_147139_a: /difficulty, the options screen in the world through SignNet.SetDifficulty). The
 * integrated server opens a world with its own (IntegratedServer.func_147135_j), not 1.7.10's game setting, which is
 * only what a world saved before the mod takes the first time it opens; the owner's client settings no longer set it
 * (EntityPlayerMP.func_147100_a). A hardcore world stays hard. The lock (26.4's DifficultyLocked, set from the world
 * options for good) keeps SetDifficulty from changing it; /difficulty still does, as 26.4's ignores the lock.
 */
public interface WorldDifficulty {

    /** The world's difficulty, or null when it keeps none (saved before the mod). */
    EnumDifficulty futureold$difficulty();

    void futureold$setDifficulty(EnumDifficulty difficulty);

    boolean futureold$locked();

    void futureold$setLocked(boolean locked);

    String NBT = "Difficulty";
    String NBT_LOCKED = "DifficultyLocked";

    /** The difficulty kept by a world's info (or settings), or null. */
    static EnumDifficulty of(Object info) {
        return info instanceof WorldDifficulty ? ((WorldDifficulty) info).futureold$difficulty() : null;
    }

    static void set(Object info, EnumDifficulty difficulty) {
        if (info instanceof WorldDifficulty) {
            ((WorldDifficulty) info).futureold$setDifficulty(difficulty);
        }
    }

    /** LevelData.isDifficultyLocked */
    static boolean locked(Object info) {
        return info instanceof WorldDifficulty && ((WorldDifficulty) info).futureold$locked();
    }

    /** The world options' lock (ServerboundLockDifficultyPacket: only ever locked; server). */
    static void lock(WorldInfo info) {
        if (info instanceof WorldDifficulty) {
            ((WorldDifficulty) info).futureold$setLocked(true);
        }
    }

    /** The overworld's info (where the save's level.dat is), or null before it loads. */
    static WorldInfo overworld() {
        WorldServer world = DimensionManager.getWorld(0);
        return world == null ? null : world.getWorldInfo();
    }

    /**
     * SetDifficulty from a client: as 26.4's ServerboundChangeDifficultyPacket, only the owner of a singleplayer world
     * or an operator, and not in hardcore or locked.
     */
    static void change(EntityPlayerMP player, EnumDifficulty difficulty) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || difficulty == null) {
            return;
        }
        boolean owner = server.isSinglePlayer() && player.getCommandSenderName()
            .equals(server.getServerOwner());
        boolean op = server.getConfigurationManager()
            .func_152596_g(player.getGameProfile());
        WorldInfo info = overworld();
        if ((owner || op) && info != null && !info.isHardcoreModeEnabled() && !locked(info)) {
            server.func_147139_a(difficulty);
        }
    }
}
