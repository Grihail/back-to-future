package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.compat.BreakData;
import com.futureold.compat.Height;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/** Falling stalactite or suspicious block: hurts what it lands on, then breaks. */
public class EntityFallingSpike extends Entity implements IEntityAdditionalSpawnData {

    public static final DamageSource FALLING_STALACTITE = new DamageSource("fallingStalactite");

    public Block block;
    public int meta;
    private float damagePerDistance;
    private int maxDamage;
    private int ticks;
    /** FallingBlockEntity.cancelDrop: it breaks into nothing on landing. */
    private boolean cancelDrop;

    public EntityFallingSpike(World world) {
        super(world);
        this.preventEntitySpawning = true;
        setSize(0.98F, 0.98F);
        this.yOffset = this.height / 2.0F;
    }

    public EntityFallingSpike(World world, int x, int y, int z, Block block, int meta) {
        this(world);
        this.block = block;
        this.meta = meta;
        setPosition(x + 0.5D, y + 0.5D, z + 0.5D);
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
    }

    /** FallingBlockEntity.disableDrop. */
    public void disableDrop() {
        this.cancelDrop = true;
    }

    public void hurtEntities(float perDistance, int max) {
        this.damagePerDistance = perDistance;
        this.maxDamage = max;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    protected void entityInit() {}

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;
    }

    @Override
    public void onUpdate() {
        if (this.block == null) {
            setDead();
            return;
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.ticks++;
        this.motionY -= 0.04D;
        moveEntity(this.motionX, this.motionY, this.motionZ);
        this.motionX *= 0.98D;
        this.motionY *= 0.98D;
        this.motionZ *= 0.98D;
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.onGround) {
            land();
        } else if (this.ticks > 100 && (this.posY < Height.minY(this.worldObj) + 1 || this.ticks > 600)) {
            drop();
        }
    }

    /** 26.3's FallingBlockEntity.causeFallDamage, then the stalactite breaks. */
    private void land() {
        if (this.cancelDrop) {
            setDead();
            this.worldObj.playAuxSFX(
                2001,
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ),
                BreakData.of(this.block, this.meta));
            return;
        }
        if (this.damagePerDistance > 0) {
            int fallen = MathHelper.ceiling_float_int(this.fallDistance - 1.0F);
            if (fallen >= 0) {
                float damage = Math.min(MathHelper.floor_float(fallen * this.damagePerDistance), this.maxDamage);
                @SuppressWarnings("unchecked")
                List<Entity> hit = new ArrayList<>(
                    this.worldObj.getEntitiesWithinAABBExcludingEntity(this, this.boundingBox));
                for (Entity e : hit) {
                    e.attackEntityFrom(FALLING_STALACTITE, damage);
                }
            }
        }
        String type = this.block.stepSound.soundName;
        int at = type.indexOf(':');
        this.worldObj.playSoundEffect(
            this.posX,
            this.posY,
            this.posZ,
            type.substring(0, at + 1) + "block." + type.substring(at + 1) + ".land",
            1.0F,
            1.0F);
        drop();
    }

    private void drop() {
        setDead();
        this.worldObj.spawnEntityInWorld(
            new EntityItem(
                this.worldObj,
                this.posX,
                this.posY,
                this.posZ,
                new ItemStack(Item.getItemFromBlock(this.block))));
    }

    @Override
    protected void updateFallState(double dy, boolean onGround) {
        if (!onGround && dy < 0.0D) {
            this.fallDistance -= (float) dy;
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setString("Block", Block.blockRegistry.getNameForObject(this.block));
        tag.setByte("Meta", (byte) this.meta);
        tag.setFloat("FallHurtAmount", this.damagePerDistance);
        tag.setInteger("FallHurtMax", this.maxDamage);
        tag.setInteger("Time", this.ticks);
        tag.setBoolean("CancelDrop", this.cancelDrop);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.block = Block.getBlockFromName(tag.getString("Block"));
        this.meta = tag.getByte("Meta");
        this.damagePerDistance = tag.getFloat("FallHurtAmount");
        this.maxDamage = tag.getInteger("FallHurtMax");
        this.ticks = tag.getInteger("Time");
        this.cancelDrop = tag.getBoolean("CancelDrop");
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(Block.getIdFromBlock(this.block));
        buf.writeByte(this.meta);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.block = Block.getBlockById(buf.readInt());
        this.meta = buf.readByte();
    }

    @Override
    public float getShadowSize() {
        return 0.0F;
    }

    /** Registers the entity; call in pre-init. */
    public static void register(Object mod) {
        cpw.mods.fml.common.registry.EntityRegistry
            .registerModEntity(EntityFallingSpike.class, "falling_spike", 0, mod, 160, 20, true);
    }

}
