package com.futureold.worldgen.world.entity;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.nbt.DoubleTag;
import com.futureold.worldgen.nbt.FloatTag;
import com.futureold.worldgen.nbt.ListTag;
import com.futureold.worldgen.util.Mth;
import com.futureold.worldgen.world.level.block.Mirror;
import com.futureold.worldgen.world.level.block.Rotation;

/** Generation shim of a structure mob, kept as its tag until the chunk is in the world. */
public class Entity {

    private final EntityType<?> type;
    private final CompoundTag tag;
    private double x;
    private double y;
    private double z;
    private float yRot;
    private float xRot;

    protected Entity(final EntityType<?> type, final CompoundTag tag) {
        this.type = type;
        this.tag = tag;
        ListTag pos = tag.getListOrEmpty("Pos");
        this.x = pos.getDoubleOr(0, 0.0);
        this.y = pos.getDoubleOr(1, 0.0);
        this.z = pos.getDoubleOr(2, 0.0);
        ListTag rotation = tag.getListOrEmpty("Rotation");
        this.yRot = rotation.getFloatOr(0, 0.0F);
        this.xRot = rotation.getFloatOr(1, 0.0F);
    }

    public EntityType<?> getType() {
        return this.type;
    }

    public float getYRot() {
        return this.yRot;
    }

    public float getXRot() {
        return this.xRot;
    }

    public void setYRot(final float yRot) {
        this.yRot = yRot;
    }

    public void setXRot(final float xRot) {
        this.xRot = xRot;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getZ() {
        return this.z;
    }

    public int getBlockX() {
        return Mth.floor(this.x);
    }

    public int getBlockZ() {
        return Mth.floor(this.z);
    }

    public boolean isPassenger() {
        return false;
    }

    public float rotate(final Rotation rotation) {
        float angle = Mth.wrapDegrees(this.getYRot());

        return switch (rotation) {
            case CLOCKWISE_180 -> angle + 180.0F;
            case COUNTERCLOCKWISE_90 -> angle + 270.0F;
            case CLOCKWISE_90 -> angle + 90.0F;
            default -> angle;
        };
    }

    public float mirror(final Mirror mirror) {
        float angle = Mth.wrapDegrees(this.getYRot());

        return switch (mirror) {
            case FRONT_BACK -> -angle;
            case LEFT_RIGHT -> 180.0F - angle;
            default -> angle;
        };
    }

    public void setPos(final double x, final double y, final double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void snapTo(final double x, final double y, final double z, final float yRot, final float xRot) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.setYRot(yRot);
        this.setXRot(xRot);
    }

    /** 26.3's: at the bottom centre of the block (an ocean ruin's drowned). */
    public void snapTo(final com.futureold.worldgen.core.BlockPos spawnPos, final float yRot, final float xRot) {
        this.snapTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, yRot, xRot);
    }

    /** 26.3's: the block it stands in (a woodland mansion's mob, for its local difficulty). */
    public com.futureold.worldgen.core.BlockPos blockPosition() {
        return com.futureold.worldgen.core.BlockPos.containing(this.getX(), this.getY(), this.getZ());
    }

    /** A living entity's body; the game's mob turns its body with its yaw. */
    public void setYBodyRot(final float yBodyRot) {}

    public void setYHeadRot(final float yHeadRot) {}

    /** 26.3's Entity.save: the tag, with the position and rotation placing gave. */
    public CompoundTag save() {
        CompoundTag out = this.tag.copy();
        out.putString("id", this.type.id());
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(this.x));
        pos.add(DoubleTag.valueOf(this.y));
        pos.add(DoubleTag.valueOf(this.z));
        out.put("Pos", pos);
        ListTag rotation = new ListTag();
        rotation.add(FloatTag.valueOf(this.yRot));
        rotation.add(FloatTag.valueOf(this.xRot));
        out.put("Rotation", rotation);
        return out;
    }
}
