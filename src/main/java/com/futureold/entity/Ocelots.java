package com.futureold.entity;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;

/** 26.3 ocelot on vanilla's: trusts instead of being tamed, 26.3 goals, sizes and sounds. */
public final class Ocelots {

    /** The ocelot's watcher slot (1.7.10's tamable takes 16 and 17, its skin 18): trusting. */
    public static final int DATA_TRUSTING = 19;
    public static final double CROUCH_SPEED_MOD = 0.6D;
    public static final double WALK_SPEED_MOD = 0.8D;
    public static final double SPRINT_SPEED_MOD = 1.33D;
    /** EntityTypes.OCELOT and Ocelot.BABY_DIMENSIONS (its size the half of the adult's: 1.7.10's setScaleForAge). */
    public static final float WIDTH = 0.6F;
    public static final float HEIGHT = 0.7F;
    private static final float BABY_EYE_HEIGHT = 0.34375F;

    private Ocelots() {}

    /** 1.7.10's ocelot as MixinEntityOcelot makes it. */
    public interface Ocelot {

        MobAi futureold$ai();

        /** The tempt goal is running (Ocelot.temptGoal.isRunning). */
        boolean futureold$tempted();

        /** reassessTrustingGoals. */
        void futureold$reassessTrustingGoals();
    }

    /** ocelot_food: raw cod and salmon (1.7.10's fish 0 and 1). */
    public static boolean isFood(ItemStack stack) {
        return stack != null && stack.getItem() == Items.fish && stack.getItemDamage() <= 1;
    }

    public static boolean isTrusting(EntityOcelot o) {
        return o.getDataWatcher()
            .getWatchableObjectByte(DATA_TRUSTING) != 0;
    }

    public static void setTrusting(EntityOcelot o, boolean trusting) {
        o.getDataWatcher()
            .updateObject(DATA_TRUSTING, (byte) (trusting ? 1 : 0));
        ((Ocelot) o).futureold$reassessTrustingGoals();
    }

    // ------------------------------------------------------------------ the AI

    /** Its controls and navigation (a plain Mob's), and Ocelot.registerGoals. */
    public static MobAi createAi(EntityOcelot o, com.futureold.entity.ai.AiMob owner, Goals.Tempt[] tempt) {
        MobAi ai = new MobAi(owner);
        ai.moveControl = new MoveControl(ai);
        ai.lookControl = new LookControl(ai);
        ai.navigation = new GroundPathNavigation(ai);
        Goals.Tempt temptGoal = new Goals.Tempt(ai, CROUCH_SPEED_MOD, Ocelots::isFood, true) {

            @Override
            protected boolean canScare() {
                return super.canScare() && !isTrusting(o);
            }
        };
        tempt[0] = temptGoal;
        ai.goalSelector.addGoal(1, new Goals.Float(ai));
        ai.goalSelector.addGoal(3, temptGoal);
        ai.goalSelector.addGoal(7, new Goals.LeapAtTarget(ai, 0.3F));
        ai.goalSelector.addGoal(8, new Goals.OcelotAttack(ai));
        ai.goalSelector.addGoal(9, new Goals.Breed(ai, 0.8D));
        ai.goalSelector.addGoal(10, new Goals.WaterAvoidingRandomStroll(ai, 0.8D, 1.0000001E-5F));
        ai.goalSelector.addGoal(11, new Goals.LookAtPlayer(ai, 10.0F));
        ai.targetSelector.addGoal(1, new Goals.NearestAttackableTarget(ai, EntityChicken.class, false));
        ai.targetSelector.addGoal(
            1,
            new Goals.NearestAttackableTarget(ai, EntityTurtle.class, 10, false, EntityTurtle.BABY_ON_LAND));
        return ai;
    }

    /** OcelotAvoidEntityGoal: players (not creative), while it does not trust. */
    public static Goals.AvoidEntity avoidPlayersGoal(EntityOcelot o, MobAi ai) {
        return new Goals.AvoidEntity(ai, EntityPlayer.class, 16.0F, WALK_SPEED_MOD, SPRINT_SPEED_MOD) {

            @Override
            public boolean canUse() {
                return !isTrusting(o) && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !isTrusting(o) && super.canContinueToUse();
            }
        };
    }

    /** customServerAiStep: walking at the crouching speed it crouches, at the sprinting one it runs. */
    public static void customServerAiStep(EntityOcelot o, MobAi ai) {
        if (ai.moveControl.hasWanted()) {
            double speed = ai.moveControl.getSpeedModifier();
            o.setSneaking(speed == CROUCH_SPEED_MOD);
            o.setSprinting(speed == SPRINT_SPEED_MOD);
        } else {
            o.setSneaking(false);
            o.setSprinting(false);
        }
    }

    /** Animal.getWalkTargetValue: grass is worth 10, else the light less a half. */
    public static float walkTargetValue(EntityOcelot o, int x, int y, int z) {
        return o.worldObj.getBlock(x, y - 1, z) == Blocks.grass ? 10.0F : o.worldObj.getLightBrightness(x, y, z) - 0.5F;
    }

    // ------------------------------------------------------------------ interaction

    /** Feeding it while tempted makes it trust the player 1 in 3; returns whether handled. */
    public static boolean interact(EntityOcelot o, EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (isTrusting(o) || !isFood(held) || player.getDistanceSqToEntity(o) >= 9.0D) {
            return false;
        }
        if (o.worldObj.isRemote) {
            // the client knows nothing of its goals: the server decides, the client only takes the click
            return true;
        }
        if (!((Ocelot) o).futureold$tempted()) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
        if (o.getRNG()
            .nextInt(3) == 0) {
            setTrusting(o, true);
            o.worldObj.setEntityState(o, (byte) 7);
        } else {
            o.worldObj.setEntityState(o, (byte) 6);
        }
        return true;
    }

    /** Animal.canMateWith: another ocelot, both in love (1.7.10's only mated tame ones). */
    public static boolean canMateWith(EntityOcelot o, Object partner) {
        return partner != o && partner instanceof EntityOcelot && o.isInLove() && ((EntityOcelot) partner).isInLove();
    }

    // ------------------------------------------------------------------ sounds, size

    public static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.ocelot." + event;
    }

    /** A kitten's eyes (BABY_DIMENSIONS); an adult's 0.85 of its height (EntityType's default). */
    public static float eyeHeight(EntityOcelot o) {
        return o.isChild() ? BABY_EYE_HEIGHT : o.height * 0.85F;
    }

    // ------------------------------------------------------------------ saving

    public static void write(EntityOcelot o, NBTTagCompound tag) {
        tag.setBoolean("Trusting", isTrusting(o));
    }

    /** Reads Trusting; an old tamed ocelot becomes a trusting one. */
    public static void read(EntityOcelot o, NBTTagCompound tag) {
        boolean trusting = tag.getBoolean("Trusting");
        if (o.isTamed()) {
            o.setTamed(false);
            o.func_152115_b("");
            o.setSitting(false);
            trusting = true;
        }
        setTrusting(o, trusting);
    }

    /** Converts an old tamed ocelot with a cat type into the mod's cat. */
    public static void convertTag(NBTTagCompound tag) {
        if (!"Ozelot".equals(tag.getString("id"))) {
            return;
        }
        int type = tag.getInteger("CatType");
        if (type < 1 || type > 3) {
            return;
        }
        String id = (String) EntityList.classToStringMapping.get(EntityCat.class);
        if (id == null) {
            return;
        }
        tag.setString("id", id);
        tag.setString("variant", "minecraft:" + EntityCat.VARIANTS[type]);
        tag.removeTag("CatType");
    }
}
