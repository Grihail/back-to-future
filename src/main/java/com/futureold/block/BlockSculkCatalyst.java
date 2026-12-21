package com.futureold.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.ReflectionHelper;

/** Sculk catalyst: absorbs XP of nearby deaths and spreads sculk, veins and sometimes sensors from there. */
public class BlockSculkCatalyst extends Block implements BakedModels.Holder, ITileEntityProvider {

    /** 26.3's catalyst spreader: growth cost, no-growth radius, charge decay, additional decay, cursors. */
    static final int GROWTH_COST = 10;
    static final int NO_GROWTH_RADIUS = 4;
    static final int CHARGE_DECAY = 10;
    static final int ADDITIONAL_DECAY = 5;
    static final int MAX_CURSORS = 32;
    static final int MAX_CHARGE = 1000;

    private final String name;

    BlockSculkCatalyst(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerBlockIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public net.minecraft.util.IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 1) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~1, 3);
        }
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int data) {
        if (id == 1) {
            if (world.isRemote) {
                FutureOld.proxy.sculkSoul(world, x + 0.5D, y + 1.15D, z + 0.5D);
            }
            return true;
        }
        return super.onBlockEventReceived(world, x, y, z, id, data);
    }

    // ------------------------------------------------------------------ drops: silk touch only, 5 experience

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    public int getExpDrop(IBlockAccess world, int meta, int fortune) {
        return 5;
    }

    // ------------------------------------------------------------------ deaths

    private static java.lang.reflect.Method xpOf;
    private static java.lang.reflect.Field recentlyHit;
    private static java.lang.reflect.Field attackingPlayer;

    /** A creature died: the nearest catalyst within 8 blocks takes its experience (which it then does not drop). */
    static void onDeath(EntityLivingBase e) {
        World world = e.worldObj;
        if (world.isRemote) {
            return;
        }
        Tile best = null;
        double dist = 64.0D;
        for (Object o : new ArrayList<Object>(world.loadedTileEntityList)) {
            if (o instanceof Tile) {
                Tile t = (Tile) o;
                double d = e.getDistanceSq(t.xCoord + 0.5D, t.yCoord + 0.5D, t.zCoord + 0.5D);
                if (d <= dist) {
                    dist = d;
                    best = t;
                }
            }
        }
        if (best == null) {
            return;
        }
        int xp = experience(e);
        if (xp <= 0) {
            return;
        }
        best.bloom(
            MathHelper.floor_double(e.posX),
            MathHelper.floor_double(e.posY + 0.5D),
            MathHelper.floor_double(e.posZ),
            xp);
        // tryAwardItSpreadsAdvancement: to the player who last hurt it
        if (e.getAITarget() instanceof net.minecraft.entity.player.EntityPlayer) {
            net.minecraft.entity.player.EntityPlayer p = (net.minecraft.entity.player.EntityPlayer) e.getAITarget();
            com.futureold.advancement.Triggers.killedEntity(
                p,
                "kill_mob_near_sculk_catalyst",
                e,
                net.minecraft.util.DamageSource.causePlayerDamage(p));
        }
    }

    /** What 1.7.10 would drop: only for a player's kill (recentlyHit), its getExperiencePoints; that drop undone. */
    private static int experience(EntityLivingBase e) {
        try {
            if (xpOf == null) {
                xpOf = ReflectionHelper.findMethod(
                    EntityLivingBase.class,
                    e,
                    new String[] { "getExperiencePoints", "func_70693_a" },
                    EntityPlayer.class);
                recentlyHit = ReflectionHelper.findField(EntityLivingBase.class, "recentlyHit", "field_70718_bc");
                attackingPlayer = ReflectionHelper
                    .findField(EntityLivingBase.class, "attackingPlayer", "field_70717_bb");
            }
            EntityPlayer killer = (EntityPlayer) attackingPlayer.get(e);
            boolean player = e instanceof EntityPlayer;
            if (!player && (recentlyHit.getInt(e) <= 0 || killer == null)) {
                return 0;
            }
            int xp = (Integer) xpOf.invoke(e, killer);
            if (xp > 0 && !player) {
                // The experience goes to the sculk, not to the ground
                recentlyHit.setInt(e, 0);
            }
            return xp;
        } catch (Exception ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ the spreader

    /** One charge on its way (26.3's ChargeCursor). */
    static final class Cursor {

        int x;
        int y;
        int z;
        int charge;
        int updateDelay = 1;
        int decayDelay = 1;
    }

    /** The catalyst's spreader and bloom. */
    public static class Tile extends TileEntity {

        final List<Cursor> cursors = new ArrayList<>();

        void bloom(int x, int y, int z, int charge) {
            Block b = this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord);
            int meta = getBlockMetadata();
            this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, meta | 1, 3);
            this.worldObj.scheduleBlockUpdate(this.xCoord, this.yCoord, this.zCoord, b, 8);
            this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, b, 1, 0);
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.sculk_catalyst.bloom",
                2.0F,
                0.6F + this.worldObj.rand.nextFloat() * 0.4F);
            add(x, y, z, Math.min(charge, MAX_CHARGE));
        }

        /** 26.3's addCursor: merged into one at the same place, at most 32. */
        private void add(int x, int y, int z, int charge) {
            for (Cursor c : this.cursors) {
                if (c.x == x && c.y == y && c.z == z) {
                    c.charge = Math.min(MAX_CHARGE, c.charge + charge);
                    return;
                }
            }
            if (this.cursors.size() < MAX_CURSORS) {
                Cursor c = new Cursor();
                c.x = x;
                c.y = y;
                c.z = z;
                c.charge = charge;
                this.cursors.add(c);
            }
        }

        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote || this.cursors.isEmpty()) {
                return;
            }
            Random r = this.worldObj.rand;
            List<Cursor> done = new ArrayList<>();
            for (Cursor c : new ArrayList<>(this.cursors)) {
                if (c.updateDelay > 0) {
                    c.updateDelay--;
                    continue;
                }
                SculkSpread.update(this.worldObj, this, c, r);
                if (c.charge <= 0) {
                    done.add(c);
                }
            }
            this.cursors.removeAll(done);
            // Cursors that met merge (26.3's)
            for (int i = 0; i < this.cursors.size(); i++) {
                for (int j = this.cursors.size() - 1; j > i; j--) {
                    Cursor a = this.cursors.get(i);
                    Cursor b = this.cursors.get(j);
                    if (a.x == b.x && a.y == b.y && a.z == b.z) {
                        a.charge = Math.min(MAX_CHARGE, a.charge + b.charge);
                        this.cursors.remove(j);
                    }
                }
            }
            Collections.shuffle(this.cursors, r);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            NBTTagList list = new NBTTagList();
            for (Cursor c : this.cursors) {
                NBTTagCompound t = new NBTTagCompound();
                t.setIntArray("Pos", new int[] { c.x, c.y, c.z });
                t.setInteger("Charge", c.charge);
                list.appendTag(t);
            }
            tag.setTag("Cursors", list);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.cursors.clear();
            NBTTagList list = tag.getTagList("Cursors", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                int[] p = t.getIntArray("Pos");
                if (p.length == 3) {
                    Cursor c = new Cursor();
                    c.x = p[0];
                    c.y = p[1];
                    c.z = p[2];
                    c.charge = t.getInteger("Charge");
                    this.cursors.add(c);
                }
            }
        }
    }

    static boolean isAir(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .isAir(world, x, y, z) || world.getBlock(x, y, z) == Blocks.water && world.getBlockMetadata(x, y, z) == 0;
    }

}
