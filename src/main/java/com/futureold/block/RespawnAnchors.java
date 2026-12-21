package com.futureold.block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.block.BlockDispenser;
import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.ForgeEventFactory;

import com.futureold.FutureOld;
import com.futureold.entity.ai.PathTypes;

/** Respawn anchor: charging, setting the single respawn point, exploding outside the Nether and respawning there. */
public final class RespawnAnchors {

    /** The anchor's point in the player's persisted data: Dim, X, Y, Z. */
    public static final String KEY = "futureold:RespawnAnchor";

    /** RespawnAnchorBlock.RESPAWN_HORIZONTAL_OFFSETS; then those one lower, one higher, and right above it. */
    private static final int[][] HORIZONTAL = { { 0, -1 }, { -1, 0 }, { 0, 1 }, { 1, 0 }, { -1, -1 }, { 1, -1 },
        { -1, 1 }, { 1, 1 } };
    private static final int[][] OFFSETS = new int[HORIZONTAL.length * 3 + 1][];

    static {
        int i = 0;
        for (int dy : new int[] { 0, -1, 1 }) {
            for (int[] h : HORIZONTAL) {
                OFFSETS[i++] = new int[] { h[0], dy, h[1] };
            }
        }
        OFFSETS[i] = new int[] { 0, 1, 0 };
    }

    /** The CLIMBABLE tag's blocks of the mod (vanilla's ladder and vine are checked as blocks). */
    private static final Set<String> CLIMBABLE = new HashSet<>();

    static {
        for (String s : new String[] { "scaffolding", "weeping_vines", "weeping_vines_plant", "twisting_vines",
            "twisting_vines_plant", "cave_vines", "cave_vines_plant" }) {
            CLIMBABLE.add(s);
        }
    }

    private RespawnAnchors() {}

    /** EnvironmentAttributes.RESPAWN_ANCHOR_WORKS: true in the Nether only (the_nether's dimension type). */
    public static boolean canSetSpawn(World world) {
        return world.provider.isHellWorld;
    }

    /** RespawnAnchorBlock.charge: one more charge, its vibration and sound (server). */
    public static void charge(World world, int x, int y, int z, Entity source) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, BlockRespawnAnchor.charge(meta) + 1, 3);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, source);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.respawn_anchor.charge", 1.0F,
            1.0F);
    }

    // ------------------------------------------------------------------ the respawn point

    private static NBTTagCompound persisted(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    /** The player's anchor point {dimension, x, y, z}, or null. */
    public static int[] point(EntityPlayer player) {
        NBTTagCompound p = persisted(player);
        if (!p.hasKey(KEY)) {
            return null;
        }
        NBTTagCompound t = p.getCompoundTag(KEY);
        return new int[] { t.getInteger("Dim"), t.getInteger("X"), t.getInteger("Y"), t.getInteger("Z") };
    }

    /** Forgets the anchor point (a bed spawn set, or the anchor missing on respawn). */
    public static void forget(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (data.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) {
            data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG)
                .removeTag(KEY);
        }
    }

    /** Sets the player's respawn point to this anchor with its message and sound. */
    static void setSpawn(EntityPlayerMP player, int x, int y, int z) {
        int dim = player.worldObj.provider.dimensionId;
        int[] old = point(player);
        if (old != null && old[0] == dim && old[1] == x && old[2] == y && old[3] == z) {
            return;
        }
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("Dim", dim);
        t.setInteger("X", x);
        t.setInteger("Y", y);
        t.setInteger("Z", z);
        persisted(player).setTag(KEY, t);
        // One respawn point, as 26.3's: the Overworld's bed is no more it (null keeps the anchor: MixinEntityPlayer)
        player.setSpawnChunk(null, false, 0);
        player.setSpawnChunk(null, false, dim);
        player.addChatMessage(new ChatComponentTranslation("block.minecraft.set_spawn"));
        player.worldObj.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.respawn_anchor.set_spawn",
            1.0F,
            1.0F);
    }

    /** Where a dead player respawns by the anchor: in a dimension at a place, facing a way. */
    public static final class Spot {

        public final int dimension;
        public final double x, y, z;
        public final float yaw;
        final int ax, ay, az;

        Spot(int dimension, double x, double y, double z, float yaw, int ax, int ay, int az) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.ax = ax;
            this.ay = ay;
            this.az = az;
        }
    }

    /** Spot to respawn at the anchor, using a charge; null and forgets the point if it fails. */
    public static Spot respawn(EntityPlayerMP player, boolean consume) {
        int[] p = point(player);
        if (p == null) {
            return null;
        }
        Spot spot = find(p[0], p[1], p[2], p[3], consume);
        if (spot == null) {
            forget(player);
            player.addChatMessage(new ChatComponentTranslation("block.minecraft.spawn.not_valid"));
        }
        return spot;
    }

    private static Spot find(int dim, int x, int y, int z, boolean consume) {
        if (!DimensionManager.isDimensionRegistered(dim)) {
            return null;
        }
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(dim);
        if (world == null || world.provider.dimensionId != dim) {
            return null;
        }
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!(b instanceof BlockRespawnAnchor) || BlockRespawnAnchor.charge(meta) <= 0 || !canSetSpawn(world)) {
            return null;
        }
        double[] at = findStandUpPosition(world, x, y, z);
        if (at == null) {
            return null;
        }
        if (consume) {
            world.setBlockMetadataWithNotify(x, y, z, BlockRespawnAnchor.charge(meta) - 1, 3);
        }
        return new Spot(dim, at[0], at[1], at[2], lookAtYaw(at, x, y, z), x, y, z);
    }

    /** RespawnPosAngle.calculateLookAtYaw: toward the bottom middle of the anchor. */
    private static float lookAtYaw(double[] at, int x, int y, int z) {
        double dx = x + 0.5D - at[0];
        double dy = y - at[1];
        double dz = z + 0.5D - at[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4D) {
            return 0.0F;
        }
        return MathHelper.wrapAngleTo180_float((float) (Math.atan2(dz / len, dx / len) * 180.0D / Math.PI - 90.0D));
    }

    /** Plays the deplete sound at the anchor to the respawned player. */
    public static void depleteSound(EntityPlayerMP player, Spot spot) {
        player.playerNetServerHandler.sendPacket(
            new S29PacketSoundEffect(
                FutureOld.MOD_ID + ":block.respawn_anchor.deplete",
                spot.ax,
                spot.ay,
                spot.az,
                1.0F,
                1.0F));
    }

    // ------------------------------------------------------------------ standing up

    /** RespawnAnchorBlock.findStandUpPosition: a safe place about it, else one that is only free. */
    static double[] findStandUpPosition(World world, int x, int y, int z) {
        double[] at = findStandUpPosition(world, x, y, z, true);
        return at != null ? at : findStandUpPosition(world, x, y, z, false);
    }

    private static double[] findStandUpPosition(World world, int x, int y, int z, boolean checkDangerous) {
        for (int[] o : OFFSETS) {
            double[] at = findSafeDismountLocation(world, x + o[0], y + o[1], z + o[2], checkDangerous);
            if (at != null) {
                return at;
            }
        }
        return null;
    }

    /** DismountHelper.findSafeDismountLocation for a player (0.6 by 1.8; no world border in 1.7.10). */
    private static double[] findSafeDismountLocation(World world, int x, int y, int z, boolean checkDangerous) {
        if (checkDangerous && isBlockDangerous(world, x, y, z)) {
            return null;
        }
        double floor = floorHeight(world, x, y, z);
        // DismountHelper.isBlockFloorValid
        if (Double.isInfinite(floor) || floor >= 1.0D) {
            return null;
        }
        if (checkDangerous && floor <= 0.0D && isBlockDangerous(world, x, y - 1, z)) {
            return null;
        }
        double px = x + 0.5D;
        double py = y + floor;
        double pz = z + 0.5D;
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(px - 0.3D, py, pz - 0.3D, px + 0.3D, py + 1.8D, pz + 0.3D);
        if (!world.func_147461_a(box)
            .isEmpty()) {
            return null;
        }
        // INVALID_SPAWN_INSIDE: the end portal and gateway
        if (invalidSpawnInside(world, x, y, z) || invalidSpawnInside(world, x, y + 1, z)) {
            return null;
        }
        return new double[] { px, py, pz };
    }

    private static boolean invalidSpawnInside(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) == Blocks.end_portal || "end_gateway".equals(ModBlocks.idAt(world, x, y, z));
    }

    /** Whether the block hurts a player standing in it: fire, lava, magma, berry bush, cactus and such. */
    private static boolean isBlockDangerous(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        String id = ModBlocks.idAt(world, x, y, z);
        return PathTypes.isBurning(world, x, y, z, b, id) || b == Blocks.cactus
            || "wither_rose".equals(id)
            || "sweet_berry_bush".equals(id)
            || "powder_snow".equals(id);
    }

    /** Top of the collision here, or of the block below minus 1. */
    private static double floorHeight(World world, int x, int y, int z) {
        double top = collisionTop(world, x, y, z);
        if (!Double.isNaN(top)) {
            return top;
        }
        double below = collisionTop(world, x, y - 1, z);
        return !Double.isNaN(below) && below >= 1.0D ? below - 1.0D : Double.NEGATIVE_INFINITY;
    }

    /** The highest point of a block's collision above its own bottom, NaN when it has none or is climbable. */
    private static double collisionTop(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.ladder || b == Blocks.vine || CLIMBABLE.contains(ModBlocks.idAt(world, x, y, z))
            || b instanceof BlockTrapDoor && BlockTrapDoor.func_150118_d(world.getBlockMetadata(x, y, z))) {
            return Double.NaN;
        }
        List<AxisAlignedBB> boxes = new ArrayList<>();
        b.addCollisionBoxesToList(
            world,
            x,
            y,
            z,
            AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1),
            boxes,
            null);
        double top = Double.NaN;
        for (AxisAlignedBB box : boxes) {
            if (Double.isNaN(top) || box.maxY - y > top) {
                top = box.maxY - y;
            }
        }
        return top;
    }

    // ------------------------------------------------------------------ the explosion

    /** Removes the anchor and explodes with fire; water beside or above keeps blocks from breaking. */
    static void explode(World world, int x, int y, int z) {
        world.setBlockToAir(x, y, z);
        boolean inWater = isWater(world, x, y + 1, z);
        for (EnumFacing f : new EnumFacing[] { EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST,
            EnumFacing.EAST }) {
            inWater |= isWaterThatWouldFlow(world, x + f.getFrontOffsetX(), y, z + f.getFrontOffsetZ());
        }
        double cx = x + 0.5D, cy = y + 0.5D, cz = z + 0.5D;
        AnchorExplosion explosion = new AnchorExplosion(world, cx, cy, cz, 5.0F, inWater);
        explosion.isFlaming = true;
        explosion.isSmoking = true;
        // WorldServer.newExplosion with this explosion
        if (ForgeEventFactory.onExplosionStart(world, explosion)) {
            return;
        }
        explosion.doExplosionA();
        explosion.doExplosionB(false);
        for (Object o : world.playerEntities) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getDistanceSq(cx, cy, cz) < 4096.0D) {
                p.playerNetServerHandler.sendPacket(
                    new S27PacketExplosion(
                        cx,
                        cy,
                        cz,
                        5.0F,
                        explosion.affectedBlockPositions,
                        (Vec3) explosion.func_77277_b()
                            .get(p)));
            }
        }
    }

    private static boolean isWater(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == Material.water;
    }

    /** Water that would flow: a source, or flowing water of amount 2+ with no water under it. */
    private static boolean isWaterThatWouldFlow(World world, int x, int y, int z) {
        if (!isWater(world, x, y, z)) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (meta == 0) {
            return true;
        }
        int amount = meta >= 8 ? 8 : 8 - meta;
        return amount >= 2 && !isWater(world, x, y - 1, z);
    }

    /** DamageSources.badRespawnPointExplosion: an explosion, scaled by difficulty, its death message a joke's. */
    static final class BadRespawnPoint extends DamageSource {

        BadRespawnPoint() {
            super("badRespawnPoint");
            setDifficultyScaled();
            setExplosion();
        }

        /** CombatTracker.getDeathMessage, DeathMessageType.INTENTIONAL_GAME_DESIGN: the link in brackets. */
        @Override
        public IChatComponent func_151519_b(EntityLivingBase victim) {
            IChatComponent link = new ChatComponentText("[");
            link.appendSibling(new ChatComponentTranslation("death.attack.badRespawnPoint.link"));
            link.appendText("]");
            link.setChatStyle(
                new ChatStyle()
                    .setChatClickEvent(
                        new ClickEvent(ClickEvent.Action.OPEN_URL, "https://bugs.mojang.com/browse/MCPE-28723"))
                    .setChatHoverEvent(
                        new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("MCPE-28723"))));
            return new ChatComponentTranslation("death.attack.badRespawnPoint.message", victim.func_145748_c_(), link);
        }
    }

    /** Explosion with the anchor's damage source that breaks no blocks when in water. */
    static final class AnchorExplosion extends Explosion {

        private final World world;
        private final boolean inWater;
        private final DamageSource source = new BadRespawnPoint();

        AnchorExplosion(World world, double x, double y, double z, float size, boolean inWater) {
            super(world, null, x, y, z, size);
            this.world = world;
            this.inWater = inWater;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void doExplosionA() {
            float size = this.explosionSize;
            if (!this.inWater) {
                rays();
            }
            this.explosionSize *= 2.0F;
            int x0 = MathHelper.floor_double(this.explosionX - this.explosionSize - 1.0D);
            int x1 = MathHelper.floor_double(this.explosionX + this.explosionSize + 1.0D);
            int y0 = MathHelper.floor_double(this.explosionY - this.explosionSize - 1.0D);
            int y1 = MathHelper.floor_double(this.explosionY + this.explosionSize + 1.0D);
            int z0 = MathHelper.floor_double(this.explosionZ - this.explosionSize - 1.0D);
            int z1 = MathHelper.floor_double(this.explosionZ + this.explosionSize + 1.0D);
            List<Entity> list = this.world
                .getEntitiesWithinAABBExcludingEntity(null, AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1));
            ForgeEventFactory.onExplosionDetonate(this.world, this, list, this.explosionSize);
            Vec3 center = Vec3.createVectorHelper(this.explosionX, this.explosionY, this.explosionZ);
            for (Entity entity : list) {
                double dist = entity.getDistance(this.explosionX, this.explosionY, this.explosionZ)
                    / this.explosionSize;
                if (dist > 1.0D) {
                    continue;
                }
                double dx = entity.posX - this.explosionX;
                double dy = entity.posY + entity.getEyeHeight() - this.explosionY;
                double dz = entity.posZ - this.explosionZ;
                double len = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
                if (len == 0.0D) {
                    continue;
                }
                dx /= len;
                dy /= len;
                dz /= len;
                double seen = this.world.getBlockDensity(center, entity.boundingBox);
                double impact = (1.0D - dist) * seen;
                entity.attackEntityFrom(
                    this.source,
                    (float) (int) ((impact * impact + impact) / 2.0D * 8.0D * this.explosionSize + 1.0D));
                double knock = EnchantmentProtection.func_92092_a(entity, impact);
                entity.motionX += dx * knock;
                entity.motionY += dy * knock;
                entity.motionZ += dz * knock;
                if (entity instanceof EntityPlayer) {
                    this.func_77277_b()
                        .put((EntityPlayer) entity, Vec3.createVectorHelper(dx * impact, dy * impact, dz * impact));
                }
            }
            this.explosionSize = size;
        }

        /** 1.7.10's rays of 16 by 16 by 16 points: the blocks they reach. */
        @SuppressWarnings("unchecked")
        private void rays() {
            Set<ChunkPosition> hit = new HashSet<>();
            int n = 16;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    for (int k = 0; k < n; k++) {
                        if (i != 0 && i != n - 1 && j != 0 && j != n - 1 && k != 0 && k != n - 1) {
                            continue;
                        }
                        double dx = i / (n - 1.0F) * 2.0F - 1.0F;
                        double dy = j / (n - 1.0F) * 2.0F - 1.0F;
                        double dz = k / (n - 1.0F) * 2.0F - 1.0F;
                        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        dx /= len;
                        dy /= len;
                        dz /= len;
                        float power = this.explosionSize * (0.7F + this.world.rand.nextFloat() * 0.6F);
                        double x = this.explosionX, y = this.explosionY, z = this.explosionZ;
                        for (float step = 0.3F; power > 0.0F; power -= step * 0.75F) {
                            int bx = MathHelper.floor_double(x);
                            int by = MathHelper.floor_double(y);
                            int bz = MathHelper.floor_double(z);
                            Block block = this.world.getBlock(bx, by, bz);
                            if (block.getMaterial() != Material.air) {
                                float resistance = block
                                    .getExplosionResistance(null, this.world, bx, by, bz, this.explosionX,
                                        this.explosionY, this.explosionZ);
                                power -= (resistance + 0.3F) * step;
                            }
                            if (power > 0.0F) {
                                hit.add(new ChunkPosition(bx, by, bz));
                            }
                            x += dx * step;
                            y += dy * step;
                            z += dz * step;
                        }
                    }
                }
            }
            this.affectedBlockPositions.addAll(hit);
        }
    }

    // ------------------------------------------------------------------ dispensers

    /** DispenseItemBehavior for glowstone: charges an anchor before it (fails when full); else what it did before. */
    public static void registerDispensing() {
        Item glowstone = Item.getItemFromBlock(Blocks.glowstone);
        IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(glowstone);
        BlockDispenser.dispenseBehaviorRegistry.putObject(glowstone, new Dispense(old));
    }

    private static final class Dispense implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem fallback;

        Dispense(IBehaviorDispenseItem fallback) {
            this.fallback = fallback != null ? fallback : new BehaviorDefaultDispenseItem();
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            World world = source.getWorld();
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            if (!(world.getBlock(x, y, z) instanceof BlockRespawnAnchor)) {
                return this.fallback.dispense(source, stack);
            }
            // OptionalDispenseItemBehavior: the click on success, the fail click when full
            if (BlockRespawnAnchor.charge(world.getBlockMetadata(x, y, z)) != BlockRespawnAnchor.MAX_CHARGES) {
                charge(world, x, y, z, null);
                stack.splitStack(1);
                world.playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
            } else {
                world.playAuxSFX(1001, source.getXInt(), source.getYInt(), source.getZInt(), 0);
            }
            world.playAuxSFX(
                2000,
                source.getXInt(),
                source.getYInt(),
                source.getZInt(),
                facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
            return stack;
        }
    }
}
