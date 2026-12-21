package com.futureold.advancement;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile;
import net.minecraftforge.event.entity.player.PlayerUseItemEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Fires advancement triggers from Forge events and the player's tick, and syncs changes to clients. */
public final class AdvancementEvents {

    /** Where the player entered the nether (26.3's entered_nether_pos), in its persisted data. */
    private static final String ENTERED_NETHER = "futureold:EnteredNether";

    private AdvancementEvents() {}

    public static void register() {
        Object handler = new AdvancementEvents();
        MinecraftForge.EVENT_BUS.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
    }

    // ------------------------------------------------------------------ the player's progress

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            PlayerAdvancements.of((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            PlayerAdvancements.remove((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onSave(SaveToFile event) {
        if (event.entityPlayer instanceof EntityPlayerMP) {
            PlayerAdvancements a = PlayerAdvancements.loaded((EntityPlayerMP) event.entityPlayer);
            if (a != null) {
                a.save();
            }
        }
    }

    /** The announceAdvancements game rule, on by default, in a world that has it not. */
    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        GameRules rules = event.world.getGameRules();
        if (!event.world.isRemote && !rules.hasRule(PlayerAdvancements.ANNOUNCE_RULE)) {
            rules.addGameRule(PlayerAdvancements.ANNOUNCE_RULE, "true");
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            for (PlayerAdvancements a : PlayerAdvancements.online()) {
                a.flushDirty();
            }
        }
    }

    // ------------------------------------------------------------------ dimensions

    /** changed_dimension, and nether_travel from where the player entered the nether. */
    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        EntityPlayer p = event.player;
        if (!(p instanceof EntityPlayerMP)) {
            return;
        }
        NBTTagCompound data = persisted(p);
        if (event.fromDim == 0 && event.toDim == -1) {
            // in the nether now: remember the overworld spot it came from
            data.setTag(ENTERED_NETHER, doubles(lastOverworld(p)));
        }
        Triggers.changedDimension(p, dimensionName(event.fromDim), dimensionName(event.toDim));
        if (event.fromDim == -1 && event.toDim == 0 && data.hasKey(ENTERED_NETHER)) {
            NBTTagList l = data.getTagList(ENTERED_NETHER, 6);
            Triggers.distance(p, "nether_travel", new double[] { l.func_150309_d(0), l.func_150309_d(1),
                l.func_150309_d(2) });
        }
        if (event.toDim != -1) {
            data.removeTag(ENTERED_NETHER);
        }
    }

    /** The player's place before it went through the nether portal (where it stood in the overworld). */
    private static double[] lastOverworld(EntityPlayer p) {
        double[] at = LAST_OVERWORLD.get(p.getUniqueID());
        return at != null ? at : new double[] { p.posX, p.boundingBox.minY, p.posZ };
    }

    private static final java.util.Map<java.util.UUID, double[]> LAST_OVERWORLD = new java.util.HashMap<>();

    static String dimensionName(int dim) {
        switch (dim) {
            case 0:
                return "overworld";
            case -1:
                return "the_nether";
            case 1:
                return "the_end";
            default:
                return "futureold:dimension_" + dim;
        }
    }

    private static NBTTagCompound persisted(EntityPlayer p) {
        NBTTagCompound data = p.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    private static NBTTagList doubles(double[] v) {
        NBTTagList l = new NBTTagList();
        for (double d : v) {
            l.appendTag(new net.minecraft.nbt.NBTTagDouble(d));
        }
        return l;
    }

    // ------------------------------------------------------------------ the player's tick

    private static final java.util.Set<java.util.UUID> SLEEPING = new java.util.HashSet<>();

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)
            || event.player.worldObj.isRemote) {
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) event.player;
        PlayerAdvancements a = Triggers.advancements(p);
        if (a == null) {
            return;
        }
        if (p.dimension == 0) {
            LAST_OVERWORLD.put(p.getUniqueID(), new double[] { p.posX, p.boundingBox.minY, p.posZ });
        }
        // levitation: each tick it levitates, from where it began
        if (a.levitationStart != null) {
            Triggers.levitation(p, a.levitationStart, p.ticksExisted - a.levitationStartTick);
        }
        trackFalling(p, a);
        trackLavaVehicle(p, a);
        if (Triggers.listening(p, "enter_block")) {
            insideBlocks(p);
        }
        // slept_in_bed: once it lies down (startSleepInBed succeeded)
        boolean sleeping = p.isPlayerSleeping();
        if (sleeping && SLEEPING.add(p.getUniqueID())) {
            Triggers.player(p, "slept_in_bed");
        } else if (!sleeping) {
            SLEEPING.remove(p.getUniqueID());
        }
        if (p.ticksExisted % 20 == 0) {
            Triggers.player(p, "location");
        }
    }

    /** Tracks where a fall began for fall_after_explosion and fires fall_from_height when it ends. */
    private static void trackFalling(EntityPlayerMP p, PlayerAdvancements a) {
        if (p.fallDistance > 0.0F && a.fallStart == null) {
            a.fallStart = new double[] { p.posX, p.boundingBox.minY, p.posZ };
            if (a.explosionImpact != null && a.explosionImpact[1] <= a.fallStart[1]) {
                Triggers.fallAfterExplosion(p, a.explosionImpact, a.explosionCause);
            }
            a.explosionImpact = null;
            a.explosionCause = null;
        } else if (p.fallDistance == 0.0F && a.fallStart != null) {
            if (p.getHealth() > 0.0F) {
                Triggers.distance(p, "fall_from_height", a.fallStart);
            }
            a.fallStart = null;
        }
    }

    /** trackEnteredOrExitedLavaOnVehicle: riding something in lava, from where it entered. */
    private static void trackLavaVehicle(EntityPlayerMP p, PlayerAdvancements a) {
        Entity v = Predicates.vehicleOf(p);
        if (v != null && v.handleLavaMovement()) {
            if (a.lavaVehicleStart == null) {
                a.lavaVehicleStart = new double[] { p.posX, p.boundingBox.minY, p.posZ };
            } else {
                Triggers.distance(p, "ride_entity_in_lava", a.lavaVehicleStart);
            }
        }
        if (a.lavaVehicleStart != null && (v == null || !v.handleLavaMovement())) {
            a.lavaVehicleStart = null;
        }
    }

    /** checkInsideBlocks: each block its box is in (enter_block). */
    private static void insideBlocks(EntityPlayerMP p) {
        int x0 = MathHelper.floor_double(p.boundingBox.minX + 1.0E-5),
            y0 = MathHelper.floor_double(p.boundingBox.minY + 1.0E-5),
            z0 = MathHelper.floor_double(p.boundingBox.minZ + 1.0E-5);
        int x1 = MathHelper.floor_double(p.boundingBox.maxX - 1.0E-5),
            y1 = MathHelper.floor_double(p.boundingBox.maxY - 1.0E-5),
            z1 = MathHelper.floor_double(p.boundingBox.maxZ - 1.0E-5);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    Block b = p.worldObj.getBlock(x, y, z);
                    if (b.getMaterial() != net.minecraft.block.material.Material.air) {
                        Triggers.block(p, "enter_block", p.worldObj, x, y, z);
                    }
                }
            }
        }
    }

    /** Source of the effect being added, set around addPotionEffect for effects_changed. */
    public static Entity effectSource;

    /** effects_changed and levitation: an effect of a player added, changed or ended (MixinEntityLivingBaseEffects). */
    public static void effectChanged(EntityLivingBase e, net.minecraft.potion.PotionEffect effect, int change) {
        if (!(e instanceof EntityPlayer) || e.worldObj.isRemote) {
            return;
        }
        EntityPlayer p = (EntityPlayer) e;
        if (com.futureold.entity.Levitation.LEVITATION != null
            && effect.getPotionID() == com.futureold.entity.Levitation.LEVITATION.id) {
            if (change == 0) {
                levitationStarted(p);
            } else if (change == 2) {
                levitationEnded(p);
            }
        }
        Triggers.effectsChanged(p, change == 2 ? null : effectSource);
    }

    /** onEffectAdded of levitation: where and when it began (the effect's end forgets it: effectRemoved). */
    public static void levitationStarted(EntityPlayer p) {
        PlayerAdvancements a = Triggers.advancements(p);
        if (a != null) {
            a.levitationStart = new double[] { p.posX, p.boundingBox.minY, p.posZ };
            a.levitationStartTick = p.ticksExisted;
        }
    }

    public static void levitationEnded(EntityPlayer p) {
        PlayerAdvancements a = Triggers.advancements(p);
        if (a != null) {
            a.levitationStart = null;
        }
    }

    /** onExplosionHit: an explosion (or a wind charge's burst) pushed the player; what caused it. */
    public static void explosionHit(EntityPlayer p, Entity cause) {
        PlayerAdvancements a = Triggers.advancements(p);
        if (a != null) {
            a.explosionImpact = new double[] { p.posX, p.boundingBox.minY, p.posZ };
            a.explosionCause = cause;
        }
    }

    // ------------------------------------------------------------------ deaths and hurts

    /** player_killed_entity for whoever gets the kill credit, entity_killed_player for a killed player. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public void onDeath(LivingDeathEvent event) {
        EntityLivingBase victim = event.entityLiving;
        if (victim.worldObj.isRemote) {
            return;
        }
        Entity killer = event.source.getEntity();
        if (killer == null) {
            killer = victim.func_94060_bK();
        }
        if (killer instanceof EntityPlayerMP && killer != victim) {
            Triggers.killedEntity((EntityPlayer) killer, "player_killed_entity", victim, event.source);
        }
        if (victim instanceof EntityPlayerMP && killer != null) {
            Triggers.entityKilledPlayer((EntityPlayer) victim, killer, event.source);
        }
    }

    /** hurtServer: player_hurt_entity for a player's damage, entity_hurt_player for one taken (not blocked). */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public void onHurt(LivingHurtEvent event) {
        EntityLivingBase target = event.entityLiving;
        if (target.worldObj.isRemote || event.ammount <= 0.0F) {
            return;
        }
        Entity by = event.source.getEntity();
        if (by instanceof EntityPlayerMP) {
            Triggers.playerHurtEntity((EntityPlayer) by, target, event.source, event.ammount, event.ammount, false);
        }
        if (target instanceof EntityPlayerMP) {
            Triggers.entityHurtPlayer((EntityPlayer) target, event.source, event.ammount, event.ammount, false);
        }
    }

    // ------------------------------------------------------------------ items

    /** completeUsingItem of what is eaten or drunk: consume_item. */
    @SubscribeEvent
    public void onFinishUsing(PlayerUseItemEvent.Finish event) {
        ItemStack s = event.item;
        if (s != null && !event.entityPlayer.worldObj.isRemote) {
            EnumAction a = s.getItemUseAction();
            if (a == EnumAction.eat || a == EnumAction.drink) {
                Triggers.consumeItem(event.entityPlayer, s);
            }
        }
    }

    /** updateUsingItem: using_item each tick of using it. */
    @SubscribeEvent
    public void onUsing(PlayerUseItemEvent.Tick event) {
        if (!event.entityPlayer.worldObj.isRemote && Triggers.listening(event.entityPlayer, "using_item")) {
            Triggers.item(event.entityPlayer, "using_item", event.item);
        }
    }

    /** placed_block: the block placed, with the item (its stack before the placing). */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (event.player != null && !event.world.isRemote) {
            placed(event.player, event.world, event.x, event.y, event.z, event.itemInHand);
        }
    }

    /** A block placed by a player (also where Forge tells nothing: the mod's own placing). */
    public static void placed(EntityPlayer p, World w, int x, int y, int z, ItemStack stack) {
        Triggers.itemOnBlock(p, "placed_block", w, x, y, z, stack);
    }

    /** Fires the trigger for picking up an item another entity threw. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public void onPickup(EntityItemPickupEvent event) {
        EntityItem item = event.item;
        Entity thrower = THROWERS.get(item);
        if (thrower != null && thrower != event.entityPlayer && !item.worldObj.isRemote) {
            Triggers.thrownItemPickedUpByPlayer(event.entityPlayer, item.getEntityItem(), thrower);
        }
    }

    private static final java.util.Map<EntityItem, Entity> THROWERS = new java.util.WeakHashMap<>();

    /** The entity that threw an item (ItemEntity.setThrown), for thrown_item_picked_up_by_player. */
    public static void setThrower(EntityItem item, Entity thrower) {
        THROWERS.put(item, thrower);
    }

    /** thrown_item_picked_up_by_entity: a mob picked up an item a player threw. */
    public static void pickedUpByMob(EntityItem item, Entity mob) {
        String name = item.func_145800_j();
        if (name == null || mob.worldObj.isRemote) {
            return;
        }
        EntityPlayer p = mob.worldObj.getPlayerEntityByName(name);
        if (p != null) {
            Triggers.thrownItemPickedUpByEntity(p, item.getEntityItem(), mob);
        }
    }

    private static final java.util.Map<net.minecraft.entity.effect.EntityLightningBolt, EntityPlayer> LIGHTNING_CAUSES = new java.util.WeakHashMap<>();

    /** LightningBolt.setCause: the player whose trident called it. */
    public static void setLightningCause(net.minecraft.entity.effect.EntityLightningBolt bolt, Entity cause) {
        if (cause instanceof EntityPlayer) {
            LIGHTNING_CAUSES.put(bolt, (EntityPlayer) cause);
        }
    }

    /** LightningBolt.spawnFire: a fire it set (lightning_fire). */
    public static void lightningFire(net.minecraft.entity.effect.EntityLightningBolt bolt) {
        Predicates.LIGHTNING_FIRES.merge(bolt, 1, Integer::sum);
    }

    /** channeled_lightning: the entities a tick of the bolt struck, to its cause. */
    public static void lightningHit(net.minecraft.entity.effect.EntityLightningBolt bolt, List<Entity> struck) {
        EntityPlayer cause = LIGHTNING_CAUSES.get(bolt);
        if (cause != null && !struck.isEmpty()) {
            Triggers.channeledLightning(cause, struck);
        }
    }

    /** lightning_strike for players within 256, with the living entities it missed nearby. */
    @SuppressWarnings("unchecked")
    public static void lightningEnded(net.minecraft.entity.effect.EntityLightningBolt bolt) {
        World w = bolt.worldObj;
        if (w.isRemote) {
            return;
        }
        Predicates.LIGHTNING_FIRES.putIfAbsent(bolt, 0);
        net.minecraft.util.AxisAlignedBB struck = net.minecraft.util.AxisAlignedBB.getBoundingBox(
            bolt.posX - 3.0, bolt.posY - 3.0, bolt.posZ - 3.0, bolt.posX + 3.0, bolt.posY + 6.0 + 3.0, bolt.posZ + 3.0);
        List<Entity> viewers = new ArrayList<>();
        for (Object o : w.getEntitiesWithinAABBExcludingEntity(bolt, net.minecraft.util.AxisAlignedBB.getBoundingBox(
            bolt.posX - 15.0, bolt.posY - 15.0, bolt.posZ - 15.0, bolt.posX + 15.0, bolt.posY + 6.0 + 15.0, bolt.posZ + 15.0))) {
            Entity e = (Entity) o;
            if (e.isEntityAlive() && !e.boundingBox.intersectsWith(struck)) {
                viewers.add(e);
            }
        }
        for (EntityPlayerMP p : playersNear(w, bolt.posX, bolt.posY, bolt.posZ, 256.0)) {
            Triggers.lightningStrike(p, bolt, viewers);
        }
    }

    /** recipe_crafted of the smithing table: an armor trim's recipe (26.3's id), with its template, base, addition. */
    public static void smithed(EntityPlayer p, ItemStack template, ItemStack base, ItemStack addition) {
        String pattern = com.futureold.item.ArmorTrims.patternOf(template);
        String id = pattern != null ? pattern + "_armor_trim_smithing_template_smithing_trim" : "smithing_transform";
        List<ItemStack> ingredients = new ArrayList<>();
        for (ItemStack s : new ItemStack[] { template, base, addition }) {
            if (s != null) {
                ingredients.add(s.copy());
            }
        }
        Triggers.recipeCrafted(p, "recipe_crafted", id, ingredients);
    }

    /** recipe_crafted of the crafting grid: the decorated pot (the one recipe of the grid an advancement names). */
    @SubscribeEvent
    public void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.player.worldObj.isRemote || !(event.craftMatrix instanceof net.minecraft.inventory.InventoryCrafting)
            || !new com.futureold.recipe.DecoratedPotRecipe()
                .matches((net.minecraft.inventory.InventoryCrafting) event.craftMatrix, event.player.worldObj)) {
            return;
        }
        Triggers.recipeCrafted(event.player, "recipe_crafted", "decorated_pot", ingredients(event.craftMatrix));
    }

    private static List<ItemStack> ingredients(net.minecraft.inventory.IInventory grid) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            ItemStack s = grid.getStackInSlot(i);
            if (s != null) {
                out.add(s.copy());
            }
        }
        return out;
    }

    /** crafter_recipe_crafted for players near a crafter that just crafted. */
    public static void crafterCrafted(World w, int x, int y, int z, net.minecraft.inventory.IInventory grid,
        ItemStack result) {
        if (w.isRemote) {
            return;
        }
        String id = com.futureold.block.ModBlocks.idOf(result);
        if (id == null) {
            id = "";
        }
        List<ItemStack> in = ingredients(grid);
        net.minecraft.util.AxisAlignedBB box = net.minecraft.util.AxisAlignedBB
            .getBoundingBox(x - 8.0, y - 8.0, z - 8.0, x + 9.0, y + 9.0, z + 9.0);
        for (Object o : w.getEntitiesWithinAABB(EntityPlayerMP.class, box)) {
            Triggers.recipeCrafted((EntityPlayerMP) o, "crafter_recipe_crafted", id, in);
        }
    }

    /** Projectile.getOwner: a projectile's shooter. */
    public static Entity ownerOf(Entity projectile) {
        if (projectile instanceof net.minecraft.entity.projectile.EntityArrow) {
            return ((net.minecraft.entity.projectile.EntityArrow) projectile).shootingEntity;
        }
        if (projectile instanceof net.minecraft.entity.projectile.EntityThrowable) {
            return ((net.minecraft.entity.projectile.EntityThrowable) projectile).getThrower();
        }
        if (projectile instanceof net.minecraft.entity.projectile.EntityFireball) {
            return ((net.minecraft.entity.projectile.EntityFireball) projectile).shootingEntity;
        }
        if (projectile instanceof com.futureold.entity.EntityThrownTrident) {
            return ((com.futureold.entity.EntityThrownTrident) projectile).getOwner();
        }
        if (projectile instanceof com.futureold.entity.EntityLlamaSpit) {
            return ((com.futureold.entity.EntityLlamaSpit) projectile).getOwner();
        }
        if (projectile instanceof com.futureold.entity.EntityModFirework) {
            return ((com.futureold.entity.EntityModFirework) projectile).owner();
        }
        return null;
    }

    /** The players within a distance of a place (for the triggers of all near a thing). */
    public static List<EntityPlayerMP> playersNear(World w, double x, double y, double z, double r) {
        List<EntityPlayerMP> out = new ArrayList<>();
        for (Object o : w.playerEntities) {
            if (o instanceof EntityPlayerMP && ((EntityPlayerMP) o).getDistanceSq(x, y, z) <= r * r
                && !com.futureold.spectator.Spectators.is((EntityPlayerMP) o)) {
                out.add((EntityPlayerMP) o);
            }
        }
        return out;
    }
}
