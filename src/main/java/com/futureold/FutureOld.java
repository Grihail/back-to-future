package com.futureold;

import net.minecraft.item.Item;
import net.minecraftforge.common.MinecraftForge;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.block.BlockDragonHead;
import com.futureold.block.BlockEvents;
import com.futureold.block.BlockMilk;
import com.futureold.block.Copper;
import com.futureold.block.Drips;
import com.futureold.block.ModBlocks;
import com.futureold.block.TileAge;
import com.futureold.block.WaterEvents;
import com.futureold.compat.Waterlog;
import com.futureold.entity.EntityArmorStand;
import com.futureold.entity.EntityFallingSpike;
import com.futureold.entity.EntityModBoat;
import com.futureold.item.CreativeOrder;
import com.futureold.item.ItemModBoat;
import com.futureold.item.ModItems;
import com.futureold.recipe.ModRecipes;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;

/** Blocks, items, recipes and simple mechanics of Minecraft 26.3 in Minecraft 1.7.10. */
@Mod(
    modid = Tags.MOD_ID,
    name = Tags.MOD_NAME,
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "after:extendedheight;required-after:modernposes@[1.3.3,)")
public class FutureOld {

    public static final String MOD_ID = Tags.MOD_ID;
    public static final Logger LOGGER = LogManager.getLogger(Tags.MOD_NAME);

    @Mod.Instance(MOD_ID)
    public static FutureOld instance;

    @SidedProxy(clientSide = "com.futureold.client.ClientProxy", serverSide = "com.futureold.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ModConfig.load(event.getSuggestedConfigurationFile());
        CreativeOrder.init();
        ModBlocks.TAB = CreativeOrder.modTab();
        ModBlocks.register();
        ModItems.register();
        BlockMilk.register();
        com.futureold.entity.Levitation.register();
        com.futureold.entity.Darkness.register();
        com.futureold.entity.BreathOfTheNautilus.register();
        com.futureold.entity.DolphinsGrace.register();
        com.futureold.entity.ConduitPower.register();
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.ConduitPower.BreakSpeed());
        com.futureold.entity.Glowing.register();
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.Glowing.Ticks());
        FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.entity.DolphinsGrace.Ticks());
        com.futureold.block.WaterLook.load();
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.WaterLook());
        GameRegistry.registerTileEntity(TileAge.class, MOD_ID + ":age");
        GameRegistry.registerTileEntity(BlockDragonHead.Tile.class, MOD_ID + ":dragon_head");
        GameRegistry.registerTileEntity(com.futureold.block.TileModSign.class, MOD_ID + ":sign");
        GameRegistry.registerTileEntity(com.futureold.block.BlockBarrel.Tile.class, MOD_ID + ":barrel");
        GameRegistry.registerTileEntity(com.futureold.block.BlockCrafter.Tile.class, MOD_ID + ":crafter");
        GameRegistry.registerTileEntity(com.futureold.block.BlockCopperChest.Tile.class, MOD_ID + ":copper_chest");
        GameRegistry.registerTileEntity(com.futureold.block.BlockShulkerBox.Tile.class, MOD_ID + ":shulker_box");
        GameRegistry.registerTileEntity(com.futureold.block.BlockBanner.Tile.class, MOD_ID + ":banner");
        GameRegistry.registerTileEntity(com.futureold.block.BlockItemShelf.Tile.class, MOD_ID + ":shelf");
        GameRegistry.registerTileEntity(com.futureold.block.BlockLightningRod.Tile.class, MOD_ID + ":lightning_rod");
        GameRegistry.registerTileEntity(com.futureold.block.BlockSculkSensor.Tile.class, MOD_ID + ":sculk_sensor");
        GameRegistry.registerTileEntity(com.futureold.block.BlockSculkShrieker.Tile.class, MOD_ID + ":sculk_shrieker");
        GameRegistry.registerTileEntity(com.futureold.block.BlockSculkCatalyst.Tile.class, MOD_ID + ":sculk_catalyst");
        GameRegistry.registerTileEntity(com.futureold.block.BlockCampfire.Tile.class, MOD_ID + ":campfire");
        GameRegistry.registerTileEntity(com.futureold.block.BlockModFurnace.Tile.class, MOD_ID + ":furnace");
        GameRegistry.registerTileEntity(com.futureold.block.BlockComposter.Tile.class, MOD_ID + ":composter");
        GameRegistry
            .registerTileEntity(com.futureold.block.BlockChiseledBookshelf.Tile.class, MOD_ID + ":chiseled_bookshelf");
        GameRegistry.registerTileEntity(com.futureold.block.BlockBrushable.Tile.class, MOD_ID + ":brushable_block");
        GameRegistry.registerTileEntity(com.futureold.block.BlockDecoratedPot.Tile.class, MOD_ID + ":decorated_pot");
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.BlockDecoratedPot.Events());
        com.futureold.network.SignNet.register();
        EntityFallingSpike.register(this);
        com.futureold.entity.EntityBee.register(this);
        com.futureold.entity.Stingers stingers = new com.futureold.entity.Stingers();
        MinecraftForge.EVENT_BUS.register(stingers);
        FMLCommonHandler.instance()
            .bus()
            .register(stingers);
        GameRegistry.registerTileEntity(com.futureold.block.BlockBeehive.Tile.class, MOD_ID + ":beehive");
        GameRegistry.registerTileEntity(com.futureold.block.BlockCreakingHeart.Tile.class, MOD_ID + ":creaking_heart");
        GameRegistry.registerTileEntity(com.futureold.block.BlockConduit.Tile.class, MOD_ID + ":conduit");
        com.futureold.entity.EntityCat.register(this);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityCat.CreeperFear());
        MinecraftForge.EVENT_BUS.register(new com.futureold.item.ItemModSpawnEgg.OnMob());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityTags());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.DuplicateGuard());
        FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.entity.CatSpawner());
        com.futureold.entity.EntityRabbit.register(this);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityRabbit.WolfPrey());
        com.futureold.item.RabbitFoot.register();
        com.futureold.entity.EntityFrog.register(this);
        com.futureold.entity.EntityTadpole.register(this);
        com.futureold.entity.EntityCod.register(this);
        com.futureold.entity.EntitySalmon.register(this);
        com.futureold.entity.EntityTropicalFish.register(this);
        com.futureold.entity.EntityPufferfish.register(this);
        com.futureold.entity.EntityWarden.register(this);
        com.futureold.entity.EntityFenceRope.register(this);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityFenceRope.Tying());
        com.futureold.entity.WardenSpawnTracker.Events wardenTracker = new com.futureold.entity.WardenSpawnTracker.Events();
        MinecraftForge.EVENT_BUS.register(wardenTracker);
        FMLCommonHandler.instance()
            .bus()
            .register(wardenTracker);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityFrog.Food());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.SheepMutton());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.AgeLock());
        com.futureold.entity.EntityLingeringPotion.register(this);
        EntityRegistry.registerModEntity(
            com.futureold.entity.EntityAreaEffectCloud.class,
            "area_effect_cloud",
            11,
            this,
            160,
            Integer.MAX_VALUE,
            false);
        com.futureold.entity.EntityDragonFireball.register(this);
        com.futureold.entity.EntityShulker.register(this);
        com.futureold.entity.EntityEndermite.register(this);
        com.futureold.entity.EntityPhantom.register(this);
        com.futureold.entity.EntityLlama.register(this);
        com.futureold.entity.EntityTraderLlama.register(this);
        com.futureold.entity.EntityLlamaSpit.register(this);
        com.futureold.entity.EntityNautilus.register(this);
        com.futureold.entity.EntityZombieNautilus.register(this);
        com.futureold.entity.EntityDolphin.register(this);
        com.futureold.entity.EntityHoglin.register(this);
        com.futureold.entity.EntityZoglin.register(this);
        com.futureold.entity.EntitySpectralArrow.register(this);
        com.futureold.entity.EntityHusk.register(this);
        com.futureold.entity.EntityParched.register(this);
        com.futureold.entity.EntityCreaking.register(this);
        com.futureold.entity.EntityHappyGhast.register(this);
        com.futureold.entity.EntityAxolotl.register(this);
        com.futureold.entity.EntityGuardian.register(this);
        com.futureold.entity.EntityElderGuardian.register(this);
        com.futureold.entity.EntityWindCharge.register(this);
        com.futureold.entity.EntityBreezeWindCharge.register(this);
        com.futureold.entity.EntityBreeze.register(this);
        com.futureold.entity.EntityCamel.register(this);
        com.futureold.entity.EntityCamelHusk.register(this);
        com.futureold.entity.EntityStray.register(this);
        com.futureold.entity.EntityBogged.register(this);
        com.futureold.entity.EntityDrowned.register(this);
        com.futureold.entity.EntityPiglin.register(this);
        com.futureold.entity.EntityPiglinBrute.register(this);
        com.futureold.entity.EntityGoat.register(this);
        com.futureold.entity.EntityArmadillo.register(this);
        com.futureold.entity.EntitySniffer.register(this);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.PiglinAi.Events());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.VanillaConversions());
        com.futureold.entity.WindCharges windCharges = new com.futureold.entity.WindCharges();
        MinecraftForge.EVENT_BUS.register(windCharges);
        FMLCommonHandler.instance()
            .bus()
            .register(windCharges);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.MiningFatigue());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.Leashes());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityModMonster.SpawnRules());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityModSkeleton.WolfPrey());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.MonsterSpawns.VillagerFear());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityLlama.WolfFear());
        com.futureold.entity.EntityBoatSeat.register(this);
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityModBoat.PassengerClick());
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityModBoat.RiderSync());
        com.futureold.entity.PhantomSpawner phantoms = new com.futureold.entity.PhantomSpawner();
        MinecraftForge.EVENT_BUS.register(phantoms);
        FMLCommonHandler.instance()
            .bus()
            .register(phantoms);
        FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.entity.DragonFight.Ticker());
        com.futureold.entity.EntityModFirework.register(this);
        com.futureold.item.EnchantmentLunge.register();
        com.futureold.item.Tridents.register();
        com.futureold.item.Crossbows.register();
        com.futureold.item.SoulSpeed.register();
        MinecraftForge.EVENT_BUS.register(new com.futureold.item.SoulSpeed.Events());
        com.futureold.entity.EntityThrownTrident.register(this);
        com.futureold.entity.Riptide riptide = new com.futureold.entity.Riptide();
        MinecraftForge.EVENT_BUS.register(riptide);
        FMLCommonHandler.instance()
            .bus()
            .register(riptide);
        com.futureold.entity.Spears spears = new com.futureold.entity.Spears();
        MinecraftForge.EVENT_BUS.register(spears);
        FMLCommonHandler.instance()
            .bus()
            .register(spears);
        com.futureold.entity.Shields shields = new com.futureold.entity.Shields();
        MinecraftForge.EVENT_BUS.register(shields);
        FMLCommonHandler.instance()
            .bus()
            .register(shields);
        FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.entity.Elytra.Ticks());
        FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.item.ItemModArmor.Sounds());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.SmithingTable.Opener());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.BlockCandleCake.Placer());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.Pots.BambooPotter());
        EntityRegistry.registerModEntity(EntityArmorStand.class, "armor_stand", 1, this, 160, 3, true);
        EntityRegistry.registerModEntity(EntityModBoat.class, "boat", 2, this, 80, 3, true);
        com.futureold.entity.EntityFlatFrame.register(this);
        EntityRegistry.registerModEntity(
            com.futureold.entity.EntityCushion.class,
            "cushion",
            4,
            this,
            160,
            Integer.MAX_VALUE,
            false);
        // Vanilla's pressure plates under 26.3's names (1.7.10's stone and wooden ones share one)
        net.minecraft.init.Blocks.stone_pressure_plate.setBlockName(MOD_ID + ".stone_pressure_plate");
        net.minecraft.init.Blocks.wooden_pressure_plate.setBlockName(MOD_ID + ".oak_pressure_plate");
        net.minecraft.init.Blocks.light_weighted_pressure_plate.setBlockName(MOD_ID + ".light_weighted_pressure_plate");
        net.minecraft.init.Blocks.heavy_weighted_pressure_plate.setBlockName(MOD_ID + ".heavy_weighted_pressure_plate");
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.EntityFlatFrame.Placer());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.BlockModButton.Placer());
        com.futureold.block.Vibrations vibrations = new com.futureold.block.Vibrations();
        MinecraftForge.EVENT_BUS.register(vibrations);
        FMLCommonHandler.instance()
            .bus()
            .register(vibrations);
        ItemModBoat.Replacer boats = new ItemModBoat.Replacer();
        MinecraftForge.EVENT_BUS.register(boats);
        FMLCommonHandler.instance()
            .bus()
            .register(boats);
        WaterEvents water = new WaterEvents();
        MinecraftForge.EVENT_BUS.register(water);
        Drips drips = new Drips();
        FMLCommonHandler.instance()
            .bus()
            .register(drips);
        MinecraftForge.EVENT_BUS.register(ModBlocks.get("lava_cauldron"));
        MinecraftForge.EVENT_BUS.register(new BlockEvents());
        Copper copper = new Copper();
        MinecraftForge.EVENT_BUS.register(copper);
        FMLCommonHandler.instance()
            .bus()
            .register(copper);
        FMLCommonHandler.instance()
            .bus()
            .register(water);
        MinecraftForge.EVENT_BUS.register(ModBlocks.get("powder_snow"));
        MinecraftForge.EVENT_BUS.register(Item.itemRegistry.getObject(MOD_ID + ":powder_snow_bucket"));
        proxy.init();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ModRecipes.register();
        com.futureold.item.Fireworks.register();
        com.futureold.entity.EntityLlama.registerDispensing();
        com.futureold.entity.EntityModNautilus.registerDispensing();
        com.futureold.entity.EntityCamel.registerDispensing();
        com.futureold.entity.EntityArmadillo.registerDispensing(com.futureold.item.ModItems.stack("brush", 1).getItem());
        com.futureold.entity.EntityHappyGhast.registerDispensing();
        com.futureold.block.RespawnAnchors.registerDispensing();
        com.futureold.entity.Arrows.registerDispensing();
        com.futureold.entity.ShearsDispensing.register();
        com.futureold.item.ItemWindCharge
            .registerDispensing((Item) Item.itemRegistry.getObject(MOD_ID + ":wind_charge"));
        // fishing's treasure (gameplay/fishing/treasure: the nautilus shell among its equal entries)
        net.minecraftforge.common.FishingHooks.addTreasure(
            new net.minecraft.util.WeightedRandomFishable(ModItems.stack("nautilus_shell", 1), 1));
        com.futureold.item.ArmorTrims.register();
        MinecraftForge.EVENT_BUS.register(new com.futureold.item.ItemModRecord.Drops());
        com.futureold.item.ItemModRecord.addLoot();
        MinecraftForge.EVENT_BUS.register(new com.futureold.entity.WolfArmor.Events());
        cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.registerGuiHandler(this, new Guis());
        Waterlog.register();
        com.futureold.compat.Poses.register();
        com.futureold.compat.Nei.register();
        com.futureold.compat.MobsInfo.register();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        com.futureold.entity.EntityRabbit.addSpawns();
        com.futureold.entity.EntityFrog.addSpawns();
        com.futureold.entity.EntityLlama.addSpawns();
        com.futureold.entity.EntityCamel.addSpawns();
        com.futureold.entity.EntityNautilus.addSpawns();
        com.futureold.entity.EntityDolphin.addSpawns();
        com.futureold.entity.EntityHoglin.addSpawns();
        com.futureold.entity.MonsterSpawns.addSpawns();
        // 26.3's copper horse armor in the chests (vanilla's tables are filled by now)
        // (the nether fortress's: MixinNetherBridgePiece)
        com.futureold.item.ItemModHorseArmor.addLoot(
            ModItems.stack("copper_horse_armor", 1)
                .getItem());
    }

}
