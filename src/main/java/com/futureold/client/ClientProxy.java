package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.CommonProxy;
import com.futureold.block.BlockDragonHead;
import com.futureold.block.ModBlocks;
import com.futureold.entity.EntityArmorStand;
import com.futureold.entity.EntityFallingSpike;
import com.futureold.entity.EntityModBoat;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;

/**
 * Client set-up: the renderers of the blocks 1.7.10 cannot draw, of falling stalactites, armor stands and the
 * dragon's head, the frost and the bubble columns.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void sendClick(PlayerInteractEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.entityPlayer == mc.thePlayer && mc.getNetHandler() != null) {
            mc.getNetHandler()
                .addToSendQueue(
                    new C08PacketPlayerBlockPlacement(
                        event.x,
                        event.y,
                        event.z,
                        event.face,
                        mc.thePlayer.inventory.getCurrentItem(),
                        0.5F,
                        0.5F,
                        0.5F));
        }
    }

    @Override
    public void sporeBlossom(World world, int x, int y, int z, Random random) {
        SporeParticles.spawn(world, x, y, z, random);
    }

    @Override
    public void drip(World world, double x, double y, double z, boolean lava) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new DripParticle(world, x, y, z, lava));
    }

    @Override
    public void dripKind(World world, double x, double y, double z, int kind) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new DripParticle(world, x, y, z, kind));
    }

    @Override
    public void creakingTrails(int color, double[] trails, int[] lifetimes) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                World world = Minecraft.getMinecraft().theWorld;
                if (world == null) {
                    return;
                }
                for (int i = 0; i < lifetimes.length; i++) {
                    double[] t = trails;
                    int k = i * 6;
                    Minecraft.getMinecraft().effectRenderer.addEffect(
                        TrailParticle.of(world, t[k], t[k + 1], t[k + 2], t[k + 3], t[k + 4], t[k + 5], color, lifetimes[i]));
                }
            });
    }

    /**
     * BLOCK_CRUMBLE (TerrainParticle.CrumblingProvider): terrain particles of the block, still, falling, living 1 to
     * 10 ticks, about the middle by the gaussian spread.
     */
    @Override
    public void creakingCrumble(double x, double y, double z, double xs, double ys, double zs, int count,
        boolean heart) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                World world = Minecraft.getMinecraft().theWorld;
                net.minecraft.block.Block block = com.futureold.block.ModBlocks.get(heart ? "creaking_heart" : "pale_oak_wood");
                if (world == null || block == null) {
                    return;
                }
                int meta = heart ? com.futureold.block.BlockCreakingHeart.AWAKE
                    : com.futureold.block.ModBlocks.metaOf("pale_oak_wood");
                java.util.Random r = world.rand;
                for (int i = 0; i < count; i++) {
                    final int lifetime = r.nextInt(10) + 1;
                    net.minecraft.client.particle.EntityDiggingFX fx = new net.minecraft.client.particle.EntityDiggingFX(
                        world,
                        x + r.nextGaussian() * xs,
                        y + r.nextGaussian() * ys,
                        z + r.nextGaussian() * zs,
                        0.0D,
                        0.0D,
                        0.0D,
                        block,
                        meta) {

                        {
                            this.motionX = this.motionY = this.motionZ = 0.0D;
                            this.particleMaxAge = lifetime;
                        }
                    };
                    Minecraft.getMinecraft().effectRenderer.addEffect(fx);
                }
            });
    }

    @Override
    public void eyeblossomTrail(World world, int x, int y, int z, boolean open) {
        Minecraft.getMinecraft().effectRenderer.addEffect(TrailParticle.eyeblossom(world, x, y, z, open));
    }

    /** Signs to open the editor of, with the ticks left to wait for their tile (it may come a little later). */
    private static final java.util.Queue<int[]> SIGNS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    @Override
    public void openSignEditor(int x, int y, int z, boolean front) {
        SIGNS.add(new int[] { x, y, z, front ? 1 : 0, 20 });
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void onClientTick(cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent event) {
        if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.END || SIGNS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int[] s = SIGNS.poll();
        if (mc.theWorld == null) {
            return;
        }
        net.minecraft.tileentity.TileEntity te = mc.theWorld.getTileEntity(s[0], s[1], s[2]);
        net.minecraft.block.Block b = mc.theWorld.getBlock(s[0], s[1], s[2]);
        if (te instanceof com.futureold.block.TileModSign && b instanceof com.futureold.block.BlockModSign) {
            mc.displayGuiScreen(
                new GuiSignEdit((com.futureold.block.TileModSign) te, (com.futureold.block.BlockModSign) b, s[3] == 1));
        } else if (--s[4] > 0) {
            SIGNS.add(s);
        }
    }

    @Override
    public Object shulkerGui(net.minecraft.entity.player.EntityPlayer player,
        com.futureold.block.BlockShulkerBox.Tile box) {
        return new ContainerRenders.ShulkerGui(player.inventory, box);
    }

    @Override
    public Object stationGui(int id, net.minecraft.entity.player.EntityPlayer player, World world, int x, int y,
        int z) {
        if (id == com.futureold.block.BlockModFurnace.GUI
            && world.getTileEntity(x, y, z) instanceof com.futureold.block.BlockModFurnace.Tile) {
            return new net.minecraft.client.gui.inventory.GuiFurnace(
                player.inventory,
                (com.futureold.block.BlockModFurnace.Tile) world.getTileEntity(x, y, z));
        }
        if (id == com.futureold.block.BlockLectern.GUI) {
            return new LecternGui(player);
        }
        if (id == com.futureold.block.BlockStonecutter.GUI) {
            return new WorkstationGuis.Cutter(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.BlockLoom.GUI) {
            return new LoomGui(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.SmithingTable.GUI) {
            return new SmithingGui(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.BlockGrindstone.GUI) {
            return new WorkstationGuis.Grind(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.BlockCrafter.GUI
            && world.getTileEntity(x, y, z) instanceof com.futureold.block.BlockCrafter.Tile) {
            return new CrafterGui(
                player.inventory,
                (com.futureold.block.BlockCrafter.Tile) world.getTileEntity(x, y, z));
        }
        return null;
    }

    @Override
    public Object llamaGui(net.minecraft.entity.player.EntityPlayer player, com.futureold.entity.EntityLlama llama) {
        return new LlamaGui(player.inventory, llama);
    }

    @Override
    public Object merchantGui(net.minecraft.entity.player.EntityPlayer player, net.minecraft.entity.Entity merchant) {
        return MerchantGui.open(player, merchant);
    }

    @Override
    public void merchantOffers(com.futureold.network.SignNet.MerchantOffersMsg msg) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> MerchantGui.offers(msg));
    }

    @Override
    public Object nautilusGui(net.minecraft.entity.player.EntityPlayer player,
        com.futureold.entity.EntityModNautilus nautilus) {
        return new NautilusGui(player.inventory, nautilus);
    }

    @Override
    public Object camelGui(net.minecraft.entity.player.EntityPlayer player, com.futureold.entity.EntityCamel camel) {
        return new CamelGui(player.inventory, camel);
    }

    @Override
    public void glowSquidGlow(World world, double x, double y, double z) {
        EffectParticles.glowSquidGlow(world, x, y, z);
    }

    @Override
    public void dolphinSpeed(World world, double x, double y, double z) {
        net.minecraft.client.Minecraft.getMinecraft().effectRenderer
            .addEffect(new DolphinSpeedParticle(world, x, y, z));
    }

    @Override
    public void pandaSneeze(World world, double x, double y, double z, double vx, double vy, double vz) {
        EffectParticles.sneeze(world, x, y, z, vx, vy, vz);
    }

    /** Gui.setOverlayMessage: 1.7.10's line of the record playing, white (not animated). */
    @Override
    public void overlayMessage(net.minecraft.util.IChatComponent message) {
        net.minecraft.client.Minecraft.getMinecraft().ingameGUI.func_110326_a(message.getFormattedText(), false);
    }

    @Override
    public void llamaSpit(World world, double x, double y, double z, double vx, double vy, double vz) {
        net.minecraft.client.Minecraft.getMinecraft().effectRenderer
            .addEffect(new SpitParticle(world, x, y, z, vx, vy, vz));
    }

    @Override
    public void honeyDrip(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(HoneyParticle.hang(world, x, y, z));
    }

    @Override
    public void nectar(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(HoneyParticle.nectar(world, x, y, z));
    }

    @Override
    public void impulse(double x, double z) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                net.minecraft.client.entity.EntityClientPlayerMP p = Minecraft.getMinecraft().thePlayer;
                if (p != null) {
                    p.addVelocity(x, 0.0D, z);
                }
            });
    }

    /**
     * ClientPacketListener.handleExplosion of a wind burst: its sound (4 loud, pitched 0.7 times 0.9 to 1.1), its gust
     * emitter (GUST_EMITTER_SMALL or LARGE), the player pushed (pushFromExplosion).
     */
    @Override
    public void windBurst(double x, double y, double z, boolean large, boolean breeze, double[] knockback) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                World world = Minecraft.getMinecraft().theWorld;
                if (world == null) {
                    return;
                }
                java.util.Random r = world.rand;
                world.playSound(
                    x,
                    y,
                    z,
                    com.futureold.FutureOld.MOD_ID
                        + (breeze ? ":entity.breeze.wind_burst" : ":entity.wind_charge.wind_burst"),
                    4.0F,
                    (1.0F + (r.nextFloat() - r.nextFloat()) * 0.2F) * 0.7F,
                    false);
                EffectParticles.gustEmitter(world, x, y, z, large);
                net.minecraft.client.entity.EntityClientPlayerMP p = Minecraft.getMinecraft().thePlayer;
                if (p != null && knockback != null) {
                    p.motionX += knockback[0];
                    p.motionY += knockback[1];
                    p.motionZ += knockback[2];
                    p.isAirBorne = true;
                }
            });
    }

    @Override
    public void raidBar(com.futureold.network.SignNet.RaidBar message) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> RaidBars.update(message));
    }

    @Override
    public void snowyLeaves(int step) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> SnowyLeaves.setStep(step));
    }

    @Override
    public void elderCurse(boolean sound) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> ElderGuardianCurse.start(sound));
    }

    @Override
    public void guardianAttackSound(com.futureold.entity.EntityGuardian guardian) {
        GuardianAttackSound.play(guardian);
    }

    @Override
    public void snifferDiggingSound(com.futureold.entity.EntitySniffer sniffer) {
        SnifferSound.play(sniffer);
    }

    @Override
    public void kineticHit(int entityId) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> SpearRender.onKineticHit(entityId));
    }

    @Override
    public boolean isOwnPlayer(net.minecraft.entity.Entity e) {
        return e instanceof net.minecraft.client.entity.EntityPlayerSP;
    }

    @Override
    public String elytraTexture(net.minecraft.entity.Entity e) {
        return ElytraEvents.texture(e);
    }

    @Override
    public boolean isParticle(net.minecraft.entity.Entity e) {
        return e instanceof net.minecraft.client.particle.EntityFX;
    }

    @Override
    public void vibrationParticle(double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {
        World world = Minecraft.getMinecraft().theWorld;
        if (world != null) {
            SculkParticles.vibration(world, fx, fy, fz, tx, ty, tz, ticks);
        }
    }

    @Override
    public void shriek(World world, int x, int y, int z) {
        SculkParticles.shriek(world, x, y, z);
    }

    @Override
    public void sculkSoul(World world, double x, double y, double z) {
        SculkParticles.soul(world, x, y, z);
    }

    @Override
    public void soulParticle(World world, double x, double y, double z, double xa, double ya, double za) {
        SculkParticles.soulSpeed(world, x, y, z, xa, ya, za);
    }

    @Override
    public void campfireSmoke(World world, int x, int y, int z, boolean signal, boolean douse) {
        CampfireRender.smoke(world, x, y, z, signal, douse);
    }

    @Override
    public void dragonBreath(World world, double x, double y, double z, double vx, double vy, double vz, float power) {
        EffectParticles.dragonBreath(world, x, y, z, vx, vy, vz, power);
    }

    @Override
    public void firefly(World world, double x, double y, double z) {
        EffectParticles.firefly(world, x, y, z);
    }

    @Override
    public void nautilus(World world, double x, double y, double z, double dx, double dy, double dz) {
        EffectParticles.nautilus(world, x, y, z, dx, dy, dz);
    }

    @Override
    public void endRod(World world, double x, double y, double z, double vx, double vy, double vz) {
        EffectParticles.endRod(world, x, y, z, vx, vy, vz);
    }

    @Override
    public void reversePortal(World world, double x, double y, double z, double vx, double vy, double vz) {
        EffectParticles.reversePortal(world, x, y, z, vx, vy, vz);
    }

    @Override
    public void ageLockParticles(int entity, boolean locked) {
        EffectParticles.ageLock(entity, locked);
    }

    @Override
    public net.minecraft.entity.Entity clientEntity(int id) {
        World world = Minecraft.getMinecraft().theWorld;
        return world == null ? null : world.getEntityByID(id);
    }

    @Override
    public void trialParticle(World world, int kind, double x, double y, double z, double vx, double vy, double vz) {
        TrialSpawnerParticles.particle(world, kind, x, y, z, vx, vy, vz);
    }

    @Override
    public void smallFlame(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new SmallFlame(world, x, y, z));
    }

    /** LevelEventHandler.shootParticles with 26.3's white smoke (vanilla's smoke, its colour). */
    @Override
    public void whiteSmoke(World world, int x, int y, int z, int side) {
        int nx = net.minecraft.util.Facing.offsetsXForSide[side];
        int ny = net.minecraft.util.Facing.offsetsYForSide[side];
        int nz = net.minecraft.util.Facing.offsetsZForSide[side];
        java.util.Random r = world.rand;
        for (int i = 0; i < 10; i++) {
            double pow = r.nextDouble() * 0.2D + 0.01D;
            double px = x + nx * 0.6D + 0.5D + nx * 0.01D + (r.nextDouble() - 0.5D) * nz * 0.5D;
            double py = y + ny * 0.6D + 0.5D + ny * 0.01D + (r.nextDouble() - 0.5D) * ny * 0.5D;
            double pz = z + nz * 0.6D + 0.5D + nz * 0.01D + (r.nextDouble() - 0.5D) * nx * 0.5D;
            net.minecraft.client.particle.EntitySmokeFX fx = new net.minecraft.client.particle.EntitySmokeFX(
                world,
                px,
                py,
                pz,
                nx * pow + r.nextGaussian() * 0.01D,
                ny * pow + r.nextGaussian() * 0.01D,
                nz * pow + r.nextGaussian() * 0.01D);
            fx.setRBGColorF(0.7294118F, 0.69411767F, 0.7607843F);
            Minecraft.getMinecraft().effectRenderer.addEffect(fx);
        }
    }

    @Override
    public void sulfurBubble(World world, double x, double y, double z) {
        SulfurParticles.bubble(world, x, y, z);
    }

    @Override
    public void noxiousGasCloud(World world, double x, double y, double z) {
        SulfurParticles.gasCloud(world, x, y, z);
    }

    @Override
    public void geyser(World world, double x, double y, double z, int waterBlocks) {
        SulfurParticles.geyser(world, x, y, z, waterBlocks);
    }

    /**
     * BreakingItemParticle.SulfurCubeProvider: an item particle (1.7.10's breaking one: gravity 1, half size, a bit of
     * the sprite) of the sulfur_cube_goo sprite (an item icon, item/ItemSulfurCubeBucket's).
     */
    @Override
    public void sulfurCubeGoo(World world, double x, double y, double z) {
        if (com.futureold.item.ItemSulfurCubeBucket.goo == null) {
            return;
        }
        net.minecraft.client.particle.EntityBreakingFX fx = new net.minecraft.client.particle.EntityBreakingFX(
            world,
            x,
            y,
            z,
            net.minecraft.init.Items.slime_ball);
        fx.setParticleIcon(com.futureold.item.ItemSulfurCubeBucket.goo);
        Minecraft.getMinecraft().effectRenderer.addEffect(fx);
    }

    @Override
    public void freezingParticle(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new FreezingParticle(world, x, y, z));
    }

    @Override
    public void torchFlame(World world, double x, double y, double z, IIcon icon) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new TorchFlame(world, x, y, z, icon));
    }

    @Override
    public void wrongIds(String differences) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                net.minecraft.client.network.NetHandlerPlayClient handler = Minecraft.getMinecraft()
                    .getNetHandler();
                if (handler != null) {
                    // the screen holds a few: the log has all
                    String[] lines = differences.trim()
                        .split("\n");
                    String shown = "\n" + String.join("\n", java.util.Arrays.copyOf(lines, Math.min(lines.length, 6)))
                        + (lines.length > 6 ? "\n…" : "");
                    handler.getNetworkManager()
                        .closeChannel(
                            new net.minecraft.util.ChatComponentTranslation("futureold.ids.mismatch", shown));
                }
            });
    }

    @Override
    public void waterlogChunk(com.futureold.waterlog.MsgChunk message) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> com.futureold.waterlog.client.WaterlogClient.applyChunk(message));
    }

    @Override
    public void waterlogCell(com.futureold.waterlog.MsgCell message) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> com.futureold.waterlog.client.WaterlogClient.applyCell(message));
    }

    @Override
    public com.futureold.waterlog.data.ChunkMask waterlogMask(int cx, int cz, boolean create) {
        return com.futureold.waterlog.client.ClientIndex.get(cx, cz, create);
    }

    @Override
    public void waterlogChanged(World world, int x, int y, int z) {
        com.futureold.waterlog.client.WaterlogClient.refresh(world, x, y, z);
    }

    @Override
    public void biomes3D(int cx, int cz, byte[] quarts) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> com.futureold.worldgen.platform.Biomes3D.received(mc.theWorld, cx, cz, quarts));
    }

    @Override
    public void advancements(com.futureold.network.SignNet.AdvancementsMsg msg) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> com.futureold.client.advancement.ClientAdvancements.update(msg));
    }

    @Override
    public java.io.InputStream soundFile(net.minecraft.util.ResourceLocation event) throws java.io.IOException {
        Minecraft mc = Minecraft.getMinecraft();
        net.minecraft.client.audio.SoundEventAccessorComposite sound = mc.getSoundHandler()
            .getSound(event);
        return sound == null ? null
            : mc.getResourceManager()
                .getResource(
                    sound.func_148720_g()
                        .getSoundPoolEntryLocation())
                .getInputStream();
    }

    @Override
    public void init() {
        BlockRenderers.register();
        com.futureold.client.advancement.ClientAdvancementEvents.register();
        com.futureold.client.menu.WorldOptions26.Events.register();
        RenderingRegistry.registerEntityRenderingHandler(EntityFallingSpike.class, new RenderFallingSpike());
        RenderingRegistry.registerEntityRenderingHandler(EntityArmorStand.class, new RenderArmorStand());
        SpearRender spear = new SpearRender();
        for (String s : new String[] { "wooden_spear", "stone_spear", "copper_spear", "iron_spear", "golden_spear",
            "diamond_spear", "netherite_spear" }) {
            com.grihail.modernposes.api.ModernHands.registerHeldModel(
                com.futureold.item.ModItems.stack(s, 1)
                    .getItem(),
                spear);
        }
        MinecraftForge.EVENT_BUS.register(new com.futureold.waterlog.client.WaterlogClient());
        com.futureold.spectator.client.SpectatorClient spectator = new com.futureold.spectator.client.SpectatorClient();
        MinecraftForge.EVENT_BUS.register(spectator);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(spectator);
        MinecraftForge.EVENT_BUS.register(new CompassNeedles.Sprites());
        MinecraftForge.EVENT_BUS.register(new JukeboxTooltip());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.BlockBarrier.Overlay());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new BlockMarkers());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new FallingLeaves.Far());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new AmbientParticles());
        SpyglassClient spyglass = new SpyglassClient();
        MinecraftForge.EVENT_BUS.register(spyglass);
        com.grihail.modernposes.api.ModernHands.registerHeldModel(
            com.futureold.item.ModItems.stack("spyglass", 1)
                .getItem(),
            spyglass);
        ShieldRender shield = new ShieldRender();
        net.minecraft.item.Item shieldItem = com.futureold.item.ModItems.stack("shield", 1)
            .getItem();
        net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(shieldItem, shield);
        com.grihail.modernposes.api.ModernHands.registerHeldModel(shieldItem, shield);
        com.grihail.modernposes.api.ModernHands.registerHeldModel(
            com.futureold.item.ModItems.stack("crossbow", 1)
                .getItem(),
            new CrossbowRender());
        // the open bundle with its selected item (client/BundleClient)
        BundleClient.OpenRender openBundle = new BundleClient.OpenRender();
        for (String color : com.futureold.item.ItemBundle.COLORS) {
            net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(
                com.futureold.item.ModItems.stack(color + "_bundle", 1)
                    .getItem(),
                openBundle);
        }
        net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(
            com.futureold.item.ModItems.stack("bundle", 1)
                .getItem(),
            openBundle);
        // explorer maps' marks in the hand (client/ExplorerMapRender; in a frame: MixinRenderItemFrame)
        ExplorerMapRender.register();
        TridentRender trident = new TridentRender();
        net.minecraft.item.Item tridentItem = com.futureold.item.ModItems.stack("trident", 1)
            .getItem();
        net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(tridentItem, trident);
        com.grihail.modernposes.api.ModernHands.registerHeldModel(tridentItem, trident);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(trident);
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityThrownTrident.class, new TridentRender.Thrown());
        ElytraSpeedProbe probe = new ElytraSpeedProbe();
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(probe);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(probe);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new RiddenPortalEffect());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new FreeFlight());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new FlightRolls());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new FlightWind());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new com.futureold.client.menu.Cursors26());
        ElytraEvents elytra = new ElytraEvents();
        MinecraftForge.EVENT_BUS.register(elytra);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(elytra);
        RenderingRegistry.registerEntityRenderingHandler(EntityModBoat.class, new RenderModBoat());
        RenderBee bee = new RenderBee();
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityBee.class, bee);
        MinecraftForge.EVENT_BUS.register(bee);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new BeeSound.Queue());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCat.class, new RenderCat());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityRabbit.class, new RenderRabbit());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityFrog.class, new RenderFrog());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityTadpole.class, new RenderTadpole());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCod.class, RenderFish.cod());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntitySalmon.class, new RenderFish.Salmon());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityTropicalFish.class, new RenderFish.Tropical());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityPufferfish.class, new RenderFish.Puffer());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityWarden.class, new RenderWarden());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityFenceRope.class, new LeashRender.RopeRender());
        DarknessClient darkness = new DarknessClient();
        MinecraftForge.EVENT_BUS.register(darkness);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(darkness);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityShulker.class, new RenderShulker());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityEndermite.class, new RenderEndermite());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityPhantom.class, new RenderPhantom());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityLlama.class, new RenderLlama());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityDolphin.class, new RenderDolphin());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityHoglin.class, new RenderHoglin("hoglin"));
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityZoglin.class, new RenderHoglin("zoglin"));
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCreaking.class, new RenderCreaking());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityHappyGhast.class, new RenderHappyGhast());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityAxolotl.class, new RenderAxolotl());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityGuardian.class, new RenderGuardian(false));
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityElderGuardian.class, new RenderGuardian(true));
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityBreeze.class, new RenderBreeze());
        RenderWindCharge windCharge = new RenderWindCharge();
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityWindCharge.class, windCharge);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityBreezeWindCharge.class, windCharge);
        // 26.4's ice ball: its item's sprite facing the camera (ThrownItemRenderer)
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityIceBall.class,
            new net.minecraft.client.renderer.entity.RenderSnowball(
                (net.minecraft.item.Item) net.minecraft.item.Item.itemRegistry
                    .getObject(com.futureold.FutureOld.MOD_ID + ":ice_ball")));
        ElderGuardianCurse.Ticks curse = new ElderGuardianCurse.Ticks();
        MinecraftForge.EVENT_BUS.register(curse);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(curse);
        TotemActivation.Events totem = new TotemActivation.Events();
        MinecraftForge.EVENT_BUS.register(totem);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(totem);
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntitySpectralArrow.class,
            new net.minecraft.client.renderer.entity.RenderArrow() {

                private final net.minecraft.util.ResourceLocation texture = new net.minecraft.util.ResourceLocation(
                    com.futureold.FutureOld.MOD_ID,
                    "textures/entity/projectiles/arrow_spectral.png");

                /** SpectralArrowRenderer: 26.3's arrow model with its own texture. */
                @Override
                protected net.minecraft.util.ResourceLocation getEntityTexture(
                    net.minecraft.entity.projectile.EntityArrow arrow) {
                    return this.texture;
                }
            });
        MinecraftForge.EVENT_BUS.register(new GlowingOutline());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityHusk.class,
            new RenderModMonster(
                new ModelHumanoid26(ModelHumanoid26.Kind.ZOMBIE, 0.0F, 64),
                ModelHumanoid26.babyZombie(),
                ModelHumanoid26.Kind.ZOMBIE,
                "textures/entity/zombie/husk.png",
                "textures/entity/zombie/husk_baby.png",
                1.0625F));
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityParched.class,
            new RenderModMonster(
                ModelHumanoid26.parched(),
                null,
                ModelHumanoid26.Kind.SKELETON,
                "textures/entity/skeleton/parched.png",
                null,
                1.0F));
        // StrayRenderer, BoggedRenderer (SkeletonModel with its clothing layer), DrownedRenderer (its outer layers)
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityStray.class,
            new RenderModMonster(
                ModelHumanoid26.skeleton(),
                null,
                ModelHumanoid26.Kind.SKELETON,
                "textures/entity/skeleton/stray.png",
                null,
                1.0F).withOuterLayer(
                    new ModelHumanoid26(ModelHumanoid26.Kind.SKELETON, 0.25F, 32),
                    null,
                    "textures/entity/skeleton/stray_overlay.png",
                    null));
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityBogged.class,
            new RenderModMonster(
                ModelHumanoid26.bogged(),
                null,
                ModelHumanoid26.Kind.SKELETON,
                "textures/entity/skeleton/bogged.png",
                null,
                1.0F).withOuterLayer(
                    new ModelHumanoid26(ModelHumanoid26.Kind.SKELETON, 0.2F, 32),
                    null,
                    "textures/entity/skeleton/bogged_overlay.png",
                    null));
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityDrowned.class,
            new RenderModMonster(
                ModelHumanoid26.drowned(0.0F),
                ModelHumanoid26.babyZombie(),
                ModelHumanoid26.Kind.ZOMBIE,
                "textures/entity/zombie/drowned.png",
                "textures/entity/zombie/drowned_baby.png",
                1.0F).withOuterLayer(
                    ModelHumanoid26.drowned(0.25F),
                    ModelHumanoid26.babyZombie(0.25F),
                    "textures/entity/zombie/drowned_outer_layer.png",
                    "textures/entity/zombie/drowned_outer_layer_baby.png"));
        // FrostbiteRenderer (26.4): HumanoidModel's custom left arm and leg as the drowned's, the baby zombie's model,
        // the outer layer only on adults (FrostbiteOuterLayer)
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityFrostbite.class,
            new RenderModMonster(
                ModelHumanoid26.drowned(0.0F),
                ModelHumanoid26.babyZombie(),
                ModelHumanoid26.Kind.ZOMBIE,
                "textures/entity/zombie/frostbite.png",
                "textures/entity/zombie/frostbite_baby.png",
                1.0F).withOuterLayer(
                    ModelHumanoid26.drowned(0.25F),
                    null,
                    "textures/entity/zombie/frostbite_outer_layer.png",
                    null));
        RenderCamel camel = new RenderCamel();
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityPiglin.class,
            new RenderModMonster(
                ModelHumanoid26.adultPiglin(),
                ModelHumanoid26.babyPiglin(),
                ModelHumanoid26.Kind.PIGLIN,
                "textures/entity/piglin/piglin.png",
                "textures/entity/piglin/piglin_baby.png",
                1.0F));
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityPiglinBrute.class,
            new RenderModMonster(
                ModelHumanoid26.adultPiglin(),
                null,
                ModelHumanoid26.Kind.PIGLIN,
                "textures/entity/piglin/piglin_brute.png",
                null,
                1.0F));
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCamel.class, camel);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCamelHusk.class, camel);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityGoat.class, new RenderGoat());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityPillager.class,
            new RenderIllager(new ModelIllager(), "textures/entity/illager/pillager.png"));
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityVindicator.class,
            new RenderIllager(new ModelIllager(), "textures/entity/illager/vindicator.png").heldOnlyWhenAggressive());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityEvoker.class,
            new RenderIllager(new ModelIllager(), "textures/entity/illager/evoker.png").heldOnlyWhenCasting());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityEvokerFangs.class, new RenderEvokerFangs());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityVex.class, new RenderVex());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityRavager.class, new RenderRavager());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityCopperGolem.class, new RenderCopperGolem());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityAllay.class, new RenderAllay());
        RenderingRegistry.registerEntityRenderingHandler(
            net.minecraft.entity.passive.EntityVillager.class,
            new RenderVillager26());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityWanderingTrader.class, new RenderVillager26());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityZombieVillager.class, new RenderZombieVillager());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityTurtle.class, new RenderTurtle());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityStrider.class, new RenderStrider());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityFox.class, new RenderFox());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityPolarBear.class, new RenderPolarBear());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityParrot.class, new RenderParrot());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityPanda.class, new RenderPanda());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntitySulfurCube.class, new RenderSulfurCube());
        MinecraftForge.EVENT_BUS.register(new RenderParrot.Shoulders());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityArmadillo.class, new RenderArmadillo());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntitySniffer.class, new RenderSniffer());
        RenderNautilus nautilus = new RenderNautilus();
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityNautilus.class, nautilus);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityZombieNautilus.class, nautilus);
        RidingEntitySound.Starter riding = new RidingEntitySound.Starter();
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(riding);
        MinecraftForge.EVENT_BUS.register(riding);
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityLlamaSpit.class, new RenderLlamaSpit());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityBoatSeat.class,
            new net.minecraft.client.renderer.entity.Render() {

                /** The back seat is not seen. */
                @Override
                public void doRender(net.minecraft.entity.Entity e, double x, double y, double z, float yaw,
                    float partial) {}

                @Override
                protected net.minecraft.util.ResourceLocation getEntityTexture(net.minecraft.entity.Entity e) {
                    return null;
                }
            });
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.item.EntityEnderCrystal.class, new RenderEndCrystal());
        // 1.7.10's squid with 26.3's models and textures, and the glow squid (entity/Squids)
        RenderSquid squid = new RenderSquid();
        RenderingRegistry.registerEntityRenderingHandler(net.minecraft.entity.passive.EntitySquid.class, squid);
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityGlowSquid.class, squid);
        // 1.7.10's bat with 26.3's model, keyframes and texture (MixinEntityBat)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityBat.class, new RenderBat26());
        // 1.7.10's chicken with 26.3's variants and models, its egg of the variant's sprite (entity/Chickens)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityChicken.class, new RenderChicken());
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.projectile.EntityEgg.class, new RenderEgg());
        // 1.7.10's wolf with 26.3's variants, models, collar and armor layer (entity/Wolves)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityWolf.class, new RenderWolf26());
        // 1.7.10's pig with 26.3's variants and models (entity/Pigs)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityPig.class, new RenderPig26());
        // 1.7.10's ocelot with 26.3's models (entity/Ocelots)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityOcelot.class, new RenderOcelot26());
        // 1.7.10's cow and mooshroom with 26.3's variants, models and mushrooms (entity/Cows, entity/Mooshrooms)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityCow.class, new RenderCow26());
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntityMooshroom.class, new RenderMooshroom26());
        // 1.7.10's sheep with 26.3's models, wool and undercoat layers (entity/Sheeps)
        RenderingRegistry
            .registerEntityRenderingHandler(net.minecraft.entity.passive.EntitySheep.class, new RenderSheep26());
        RenderingRegistry
            .registerEntityRenderingHandler(com.futureold.entity.EntityShulkerBullet.class, new RenderShulkerBullet());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityLingeringPotion.class,
            new RenderPotions.Lingering());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityAreaEffectCloud.class,
            new RenderPotions.Cloud());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityDragonFireball.class,
            new RenderPotions.Fireball());
        FMLCommonHandler.instance()
            .bus()
            .register(new EffectParticles.Ticks());
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityCushion.class, new RenderCushion());
        RenderFlatFrame flatFrame = new RenderFlatFrame();
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityFlatFrame.class, flatFrame);
        MinecraftForge.EVENT_BUS.register(flatFrame);
        RenderGlowItemFrame glowFrame = new RenderGlowItemFrame();
        RenderingRegistry.registerEntityRenderingHandler(com.futureold.entity.EntityGlowItemFrame.class, glowFrame);
        MinecraftForge.EVENT_BUS.register(glowFrame);
        MinecraftForge.EVENT_BUS.register(new CandleCakeOutline());
        ClientRegistry
            .bindTileEntitySpecialRenderer(com.futureold.block.BlockCampfire.Tile.class, new CampfireRender());
        ClientRegistry.bindTileEntitySpecialRenderer(
            com.futureold.block.BlockBrushable.Tile.class,
            new ArchaeologyRender.Brushable());
        ClientRegistry
            .bindTileEntitySpecialRenderer(com.futureold.block.BlockDecoratedPot.Tile.class, new ArchaeologyRender.Pot());
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.BlockBell.Tile.class, new BellRender());
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.BlockLectern.Tile.class, new LecternRender());
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.TrialSpawner.class, new TrialSpawnerRender());
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.Vault.class, new VaultRender());
        RenderingRegistry.registerEntityRenderingHandler(
            com.futureold.entity.EntityOminousItemSpawner.class,
            new RenderOminousItemSpawner());
        net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(
            net.minecraft.item.Item.getItemFromBlock(com.futureold.block.ModBlocks.get("decorated_pot")),
            new ArchaeologyRender.PotItem());
        ClientRegistry.bindTileEntitySpecialRenderer(
            com.futureold.block.BlockCopperGolemStatue.Tile.class,
            new CopperGolemStatueRender());
        CopperGolemStatueRender.Item statueItem = new CopperGolemStatueRender.Item();
        for (net.minecraft.block.Block b : ModBlocks.all()
            .keySet()) {
            if (b instanceof com.futureold.block.BlockCopperGolemStatue) {
                MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(b), statueItem);
            }
        }
        ConduitRender conduit = new ConduitRender();
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.BlockConduit.Tile.class, conduit);
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.BlockEndGateway.Tile.class,
            new EndGatewayRender());
        MinecraftForgeClient
            .registerItemRenderer(Item.getItemFromBlock(ModBlocks.get("conduit")), new ConduitRender.ItemShell());
        com.grihail.modernposes.api.ModernHands.registerHeldModel(
            com.futureold.item.ModItems.stack("brush", 1)
                .getItem(),
            new ArchaeologyRender.Brush());
        com.grihail.modernposes.api.ModernHands.registerHeldModel(
            com.futureold.item.ModItems.stack("goat_horn", 1)
                .getItem(),
            new GoatHornRender());
        com.grihail.modernposes.api.ModernHands.registerHeldModel(
            com.futureold.item.ModItems.stack("mace", 1)
                .getItem(),
            new MaceRender());
        DragonHeadRender dragon = new DragonHeadRender();
        ClientRegistry.bindTileEntitySpecialRenderer(BlockDragonHead.Tile.class, dragon);
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(ModBlocks.get("dragon_head")), dragon);
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(ModBlocks.get("piglin_head")), dragon);
        MinecraftForge.EVENT_BUS.register(dragon);
        MinecraftForge.EVENT_BUS.register(new FrostRender());
        MinecraftForge.EVENT_BUS.register(new SnowyLeaves.Sprites());
        MinecraftForge.EVENT_BUS.register(new DebugLines());
        RaidBars raidBars = new RaidBars();
        MinecraftForge.EVENT_BUS.register(raidBars);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(raidBars);
        MinecraftForge.EVENT_BUS.register(new LavaFog());
        FMLCommonHandler.instance()
            .bus()
            .register(new EndFlashes());
        MinecraftForge.EVENT_BUS.register(new WorldFog());
        MinecraftForge.EVENT_BUS.register(new BoatView());
        MinecraftForge.EVENT_BUS.register(new com.futureold.block.ModSounds.Silence());
        FMLCommonHandler.instance()
            .bus()
            .register(new AmbientSounds26());
        MinecraftForge.EVENT_BUS.register(new AirBubbles());
        WaterView water = new WaterView();
        MinecraftForge.EVENT_BUS.register(water);
        FMLCommonHandler.instance()
            .bus()
            .register(water);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ClientRegistry.bindTileEntitySpecialRenderer(com.futureold.block.TileModSign.class, new SignRender());
        ContainerRenders.register();
        MinecraftForgeClient.registerItemRenderer(Items.skull, new SkullItemRender());
        FMLCommonHandler.instance()
            .bus()
            .register(new BubbleEffects());
    }

}
