package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCake;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockRedstoneDiode;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWorkbench;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Poured milk (not in 26.3): flows like water but apart from it, clears effects and cannot be breathed in. */
public class BlockMilk extends BlockFluidClassic {

    /** A liquid that blocks the vanilla fluids' flow (they only enter what does not block movement). */
    public static final Material MATERIAL = new MaterialLiquid(MapColor.snowColor) {

        @Override
        public boolean blocksMovement() {
            return true;
        }
    };

    /** The milk and its cauldron, once registered. */
    public static BlockMilk instance;
    public static BlockMilkCauldron cauldron;

    @SideOnly(Side.CLIENT)
    private IIcon still;
    @SideOnly(Side.CLIENT)
    private IIcon flow;

    private BlockMilk(Fluid fluid) {
        super(fluid, MATERIAL);
        setRenderPass(0);
        setLightOpacity(3);
        setBlockName(FutureOld.MOD_ID + ".milk");
        for (Block b : new Block[] { Blocks.water, Blocks.flowing_water, Blocks.lava, Blocks.flowing_lava }) {
            this.displacements.put(b, false);
        }
    }

    /** The fluid (another mod's milk if there is one), the block, the bucket and the event handler. */
    public static void register() {
        Fluid milk = FluidRegistry.getFluid("milk");
        if (milk == null) {
            milk = new Fluid("milk");
            FluidRegistry.registerFluid(milk);
        }
        BlockMilk block = new BlockMilk(milk);
        GameRegistry.registerBlock(block, null, "milk");
        instance = block;
        cauldron = new BlockMilkCauldron();
        GameRegistry.registerBlock(cauldron, null, "milk_cauldron");
        if (FluidContainerRegistry.getFluidForFilledItem(new ItemStack(Items.milk_bucket)) == null) {
            FluidContainerRegistry.registerFluidContainer(
                new FluidStack(milk, FluidContainerRegistry.BUCKET_VOLUME),
                new ItemStack(Items.milk_bucket),
                new ItemStack(Items.bucket));
        }
        MinecraftForge.EVENT_BUS.register(block);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.still = register.registerIcon(FutureOld.MOD_ID + ":milk_still");
        this.flow = register.registerIcon(FutureOld.MOD_ID + ":milk_flow");
        if (getFluid().getStillIcon() == null) {
            getFluid().setIcons(this.still, this.flow);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side <= 1 ? this.still : this.flow;
    }

    // ------------------------------------------------------------------ buckets

    /** The client's click on a block that poured: the use of the bucket in the air that follows is not a drink. */
    private static boolean poured;

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() != Items.milk_bucket) {
            return;
        }
        World world = event.world;
        // Into an empty cauldron: a cauldron of milk
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
            && world.getBlock(event.x, event.y, event.z) == Blocks.cauldron
            && world.getBlockMetadata(event.x, event.y, event.z) == 0) {
            event.setCanceled(true);
            if (world.isRemote) {
                poured = true;
                FutureOld.proxy.sendClick(event);
                return;
            }
            world.setBlock(event.x, event.y, event.z, cauldron, 0, 3);
            world.playSoundEffect(
                event.x + 0.5D,
                event.y + 0.5D,
                event.z + 0.5D,
                FutureOld.MOD_ID + ":item.bucket.empty",
                1.0F,
                1.0F);
            if (!player.capabilities.isCreativeMode) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
            }
            return;
        }
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR) {
            if (world.isRemote && poured) {
                poured = false;
                event.setCanceled(true);
            }
            return;
        }
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        int x = event.x;
        int y = event.y;
        int z = event.z;
        if (!player.isSneaking() && usable(world, x, y, z)) {
            // The block's own use comes first, as with vanilla's buckets
            return;
        }
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[event.face];
            y += Facing.offsetsYForSide[event.face];
            z += Facing.offsetsZForSide[event.face];
        }
        Block at = world.getBlock(x, y, z);
        if (!at.isReplaceable(world, x, y, z) || at == this && world.getBlockMetadata(x, y, z) == 0
            || !player.canPlayerEdit(x, y, z, event.face, held)) {
            return;
        }
        event.setCanceled(true);
        if (world.isRemote) {
            poured = true;
            FutureOld.proxy.sendClick(event);
            return;
        }
        world.setBlock(x, y, z, this, 0, 3);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.bucket.empty", 1.0F, 1.0F);
        if (!player.capabilities.isCreativeMode) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
        }
    }

    /** Blocks used by a click (containers and machines, doors, switches, beds...). */
    private static boolean usable(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return world.getTileEntity(x, y, z) != null || b instanceof BlockDoor
            || b instanceof BlockTrapDoor
            || b instanceof BlockFenceGate
            || b instanceof BlockLever
            || b instanceof BlockButton
            || b instanceof BlockWorkbench
            || b instanceof BlockBed
            || b instanceof BlockCake
            || b instanceof BlockRedstoneDiode
            || b instanceof BlockAnvil;
    }

    /** Whether the entity's eyes are under milk (as isInsideOfMaterial does for water). */
    public static boolean eyesIn(EntityLivingBase e) {
        // As vanilla's isInsideOfMaterial: a client's own player has its posY at the eyes already
        double eyes = e.posY + e.getEyeHeight();
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(eyes);
        int z = MathHelper.floor_double(e.posZ);
        Block b = e.worldObj.getBlock(x, y, z);
        return b instanceof BlockMilk && eyes < y + ((BlockMilk) b).getFilledPercentage(e.worldObj, x, y, z);
    }

    /** Under milk to the eyes, what drinking milk cures is cured (curePotionEffects with the milk bucket). */
    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.entityLiving;
        if (e.worldObj.isRemote || e.getActivePotionEffects()
            .isEmpty()) {
            return;
        }
        if (eyesIn(e)) {
            e.curePotionEffects(new ItemStack(Items.milk_bucket));
        }
    }

    @SubscribeEvent
    public void onFillBucket(FillBucketEvent event) {
        MovingObjectPosition t = event.target;
        if (t == null || t.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || event.current.getItem() != Items.bucket) {
            return;
        }
        World world = event.world;
        if (world.getBlock(t.blockX, t.blockY, t.blockZ) != this
            || world.getBlockMetadata(t.blockX, t.blockY, t.blockZ) != 0) {
            return;
        }
        world.setBlockToAir(t.blockX, t.blockY, t.blockZ);
        world.playSoundEffect(
            t.blockX + 0.5D,
            t.blockY + 0.5D,
            t.blockZ + 0.5D,
            FutureOld.MOD_ID + ":item.bucket.fill",
            1.0F,
            1.0F);
        event.result = new ItemStack(Items.milk_bucket);
        event.setResult(Event.Result.ALLOW);
    }

}
