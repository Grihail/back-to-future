package com.futureold;

import java.util.Random;

import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Set-up of the side, and what only the client does (nothing on the server). */
public class CommonProxy {

    public void init() {}

    /** The file of a sound the client plays (a sound event's), or null; null on a dedicated server. */
    public java.io.InputStream soundFile(net.minecraft.util.ResourceLocation event) throws java.io.IOException {
        return null;
    }

    /** A chunk's waterlogged cells, or one that changed, arrived (the network thread; waterlog/). */
    public void waterlogChunk(com.futureold.waterlog.MsgChunk message) {}

    public void waterlogCell(com.futureold.waterlog.MsgCell message) {}

    /** The client's waterlogged cells of a chunk column (made if asked); null on the server. */
    public com.futureold.waterlog.data.ChunkMask waterlogMask(int cx, int cz, boolean create) {
        return null;
    }

    /** The client changed a waterlogged cell by itself (before the server's word): drawn anew. */
    public void waterlogChanged(World world, int x, int y, int z) {}

    /** A chunk's biomes by quarts arrived (the network thread; worldgen/platform/Biomes3D). */
    public void biomes3D(int cx, int cz, byte[] quarts) {}

    /**
     * A use of an item on a block that the mod handles on the server: the client cancels its own event, which in
     * 1.7.10 also keeps the click from the server, so it sends the click itself (the server's event does the work).
     */
    public void sendClick(PlayerInteractEvent event) {}

    /** The spore blossom's particles (client). */
    public void sporeBlossom(World world, int x, int y, int z, Random random) {}

    /** A drop (client): 0 water, 1 lava, 2 crying obsidian's tear. */
    public void dripKind(World world, double x, double y, double z, int kind) {}

    /** A drop of honey hanging under a full hive (client). */
    public void honeyDrip(World world, double x, double y, double z) {}

    /** Nectar falling from a bee (client). */
    public void nectar(World world, double x, double y, double z) {}

    /** A drop of water or lava hanging from pointed dripstone (client). */
    public void drip(World world, double x, double y, double z, boolean lava) {}

    /** Trails between a creaking heart and its creaking: from and to of each, its lifetime (client). */
    public void creakingTrails(int color, double[] trails, int[] lifetimes) {}

    /** A tearing creaking's crumbs, of pale oak wood or the awake heart (client). */
    public void creakingCrumble(double x, double y, double z, double xs, double ys, double zs, int count,
        boolean heart) {}

    /** The trail an eyeblossom sends off when it opens or closes (client). */
    public void eyeblossomTrail(World world, int x, int y, int z, boolean open) {}

    /** Lunge's push of the own player (client; from the network thread). */
    public void impulse(double x, double z) {}

    /** A wind burst on the client: its sound, its gusts, the player's push (or null). */
    public void windBurst(double x, double y, double z, boolean large, boolean breeze, double[] knockback) {}

    /** The elder guardian's curse on the own player: its ghost, and its sound (client; from the network thread). */
    public void elderCurse(boolean sound) {}

    /** A guardian's beam starts: its looping sound (client; entity event 21). */
    public void guardianAttackSound(com.futureold.entity.EntityGuardian guardian) {}

    /** The sniffer's digging sound (entity event 63, the client's SnifferSoundInstance). */
    public void snifferDiggingSound(com.futureold.entity.EntitySniffer sniffer) {}

    /** A charged spear hit, of this player (client; from the network thread). */
    public void kineticHit(int entityId) {}

    /** Whether the entity is the client's own player (its EntityPlayerSP). */
    public boolean isOwnPlayer(net.minecraft.entity.Entity e) {
        return false;
    }

    /** The texture of elytra worn by the entity (client). */
    public String elytraTexture(net.minecraft.entity.Entity e) {
        return FutureOld.MOD_ID + ":textures/entity/elytra.png";
    }

    /** Whether the entity is a particle (client's EntityFX). */
    public boolean isParticle(net.minecraft.entity.Entity e) {
        return false;
    }

    /** Opens the editor of a sign's side (client; the server asked for it). */
    public void openSignEditor(int x, int y, int z, boolean front) {}

    /** The shulker box's screen (client). */
    public Object shulkerGui(net.minecraft.entity.player.EntityPlayer player,
        com.futureold.block.BlockShulkerBox.Tile box) {
        return null;
    }

    /** The screen of a workstation (smoker and blast furnace, stonecutter, grindstone, loom) at a place (client). */
    public Object stationGui(int id, net.minecraft.entity.player.EntityPlayer player, World world, int x, int y,
        int z) {
        return null;
    }

    /** One of 26.3's particles of the trial spawner (block/TrialSpawner's kinds; client). */
    public void trialParticle(World world, int kind, double x, double y, double z, double vx, double vy, double vz) {}

    /** A candle's small flame (client). */
    public void smallFlame(World world, double x, double y, double z) {}

    /** The crafter's white smoke out of a face (client; 26.3's level event 2010). */
    public void whiteSmoke(World world, int x, int y, int z, int side) {}

    /** A soul or copper torch's flame, of its sprite (client). */
    public void torchFlame(World world, double x, double y, double z, IIcon icon) {}

    /** ParticleTypes.SULFUR_BUBBLES, always visible (client). */
    public void sulfurBubble(World world, double x, double y, double z) {}

    /** ParticleTypes.NOXIOUS_GAS_CLOUD at a potent sulfur's gas source (client). */
    public void noxiousGasCloud(World world, double x, double y, double z) {}

    /** ParticleTypes.GEYSER over so many water blocks (client). */
    public void geyser(World world, double x, double y, double z, int waterBlocks) {}

    /** ParticleTypes.SULFUR_CUBE_GOO (client). */
    public void sulfurCubeGoo(World world, double x, double y, double z) {}

    /** 26.4's freezing particle (entity/Freezing). */
    public void freezingParticle(World world, double x, double y, double z) {}

    /** A vibration on its way from a place to a sculk sensor over some ticks: sent to the clients near (server). */
    public void vibrationTo(World world, double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {
        com.futureold.network.SignNet.sendVibration(world, fx, fy, fz, tx, ty, tz, ticks);
    }

    /** The vibration's particle (client). */
    public void vibrationParticle(double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {}

    /** A sculk shrieker's rings (client). */
    public void shriek(World world, int x, int y, int z) {}

    /** A sculk catalyst's soul rising (client). */
    public void sculkSoul(World world, double x, double y, double z) {}

    /** Soul Speed's soul particle (client). */
    public void soulParticle(World world, double x, double y, double z, double xa, double ya, double za) {}

    /** A campfire's smoke (client): a signal fire's lasting longer; douse: the puff of putting it out. */
                                                                                                          /**
                                                                                                           * 26.3's
                                                                                                           * DragonBreathParticle
                                                                                                           * (client).
                                                                                                           */
    public void dragonBreath(World world, double x, double y, double z, double vx, double vy, double vz, float power) {}

    /** 26.3's end rod particle (the shulker's bullet's trail). */
    public void endRod(World world, double x, double y, double z, double vx, double vy, double vz) {}

    /** 26.3's reverse portal particle (a charged respawn anchor's), client. */
    public void reversePortal(World world, double x, double y, double z, double vx, double vy, double vz) {}

    /** A firefly of the firefly bush. */
    public void firefly(World world, double x, double y, double z) {}

    /** 26.3's nautilus particle (a conduit's): from (x, y, z) + d flying to (x, y, z) (client). */
    public void nautilus(World world, double x, double y, double z, double dx, double dy, double dz) {}

    /** A golden dandelion's glints over a baby for 2 s, rising when its age was let go (client). */
    public void ageLockParticles(int entity, boolean locked) {}

    /** The client world's entity by its id (client), or null. */
    public net.minecraft.entity.Entity clientEntity(int id) {
        return null;
    }

    public void campfireSmoke(World world, int x, int y, int z, boolean signal, boolean douse) {}


    /** A llama's inventory screen (client). */
    public Object llamaGui(net.minecraft.entity.player.EntityPlayer player, com.futureold.entity.EntityLlama llama) {
        return null;
    }

    /** A merchant's trading screen (client; x of Guis: its entity). */
    public Object merchantGui(net.minecraft.entity.player.EntityPlayer player, net.minecraft.entity.Entity merchant) {
        return null;
    }

    /** A trading screen's offers from the server (client). */
    public void merchantOffers(com.futureold.network.SignNet.MerchantOffersMsg msg) {}

    /** A nautilus's inventory screen (client). */
    public Object nautilusGui(net.minecraft.entity.player.EntityPlayer player,
        com.futureold.entity.EntityModNautilus nautilus) {
        return null;
    }

    /** A camel's inventory screen (client). */
    public Object camelGui(net.minecraft.entity.player.EntityPlayer player, com.futureold.entity.EntityCamel camel) {
        return null;
    }

    /** 26.3's dolphin particle (SuspendedTownParticle's DolphinSpeedProvider; client). */
    public void dolphinSpeed(World world, double x, double y, double z) {}

    /** A glow squid's glow particle (GlowSquid.aiStep's ParticleTypes.GLOW; client). */
    public void glowSquidGlow(World world, double x, double y, double z) {}

    /** 26.3's spit particle (client). */
    public void llamaSpit(World world, double x, double y, double z, double vx, double vy, double vz) {}

    /** 26.3's sneeze particle (PlayerCloudParticle's SneezeProvider; client). */
    public void pandaSneeze(World world, double x, double y, double z, double vx, double vy, double vz) {}

    /** A message above the hotbar (26.3's overlay message; the client's). */
    public void overlayMessage(net.minecraft.util.IChatComponent message) {}

    /** An operation on a raid's boss bar (client: client/RaidBars; from the network thread). */
    public void raidBar(com.futureold.network.SignNet.RaidBar message) {}

    /** The server's ids are not the client's (FixedIds): leaves it, telling which (client). */
    public void wrongIds(String differences) {}

    /** The frost of the dimension's leaves came (client/SnowyLeaves). */
    public void snowyLeaves(int step) {}

    /** The advancements the server tells of (client: advancement's ClientAdvancements). */
    public void advancements(com.futureold.network.SignNet.AdvancementsMsg message) {}
}
