package com.futureold.network;

import java.util.Queue;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import com.futureold.FutureOld;
import com.futureold.block.TileModSign;
import com.futureold.spectator.GameModeChoice;
import com.futureold.spectator.Spectators;
import com.futureold.waterlog.MsgCell;
import com.futureold.waterlog.MsgChunk;
import com.futureold.waterlog.WaterlogState;
import com.futureold.waterlog.data.ChunkMask;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/**
 * The signs' text over the network: the server opens a side's editor on a client, the client sends the text back.
 * Vanilla's own sign packet would cut lines to 15 characters; 26.3 limits them by width (90 or 60 pixels), which the
 * editor checks. The messages arrive on the network thread: their work is done on the next tick.
 */
public final class SignNet {

    /** A line's length at most: what fits 90 pixels of the narrowest letters. */
    /** EnumChatFormatting.getTextWithoutFormattingCodes's pattern (that method is client-only). */
    private static final Pattern FORMATTING = Pattern.compile("(?i)\u00a7[0-9A-FK-OR]");

    private static final int MAX_LINE = 90;

    private static SimpleNetworkWrapper net;
    private static final Queue<Runnable> SERVER = new ConcurrentLinkedQueue<>();

    private SignNet() {}

    /** Runs on the server's thread at the end of its next tick (the integrated server's, from its client too). */
    public static void onServer(Runnable task) {
        SERVER.add(task);
    }

    public static void register() {
        net = NetworkRegistry.INSTANCE.newSimpleChannel(FutureOld.MOD_ID);
        net.registerMessage(OpenHandler.class, Open.class, 0, Side.CLIENT);
        net.registerMessage(EditHandler.class, Edit.class, 1, Side.SERVER);
        net.registerMessage(VibrationHandler.class, Vibration.class, 2, Side.CLIENT);
        net.registerMessage(StingersHandler.class, StingerCount.class, 3, Side.CLIENT);
        net.registerMessage(AgeLockHandler.class, AgeLock.class, 4, Side.CLIENT);
        net.registerMessage(GlideHandler.class, Glide.class, 5, Side.SERVER);
        net.registerMessage(WallHandler.class, Wall.class, 6, Side.SERVER);
        net.registerMessage(ShieldDownHandler.class, ShieldDown.class, 7, Side.CLIENT);
        net.registerMessage(StabHandler.class, Stab.class, 8, Side.SERVER);
        net.registerMessage(ImpulseHandler.class, Impulse.class, 9, Side.CLIENT);
        net.registerMessage(KineticHitHandler.class, KineticHit.class, 10, Side.CLIENT);
        net.registerMessage(MoveVehicleHandler.class, MoveVehicle.class, 11, Side.SERVER);
        net.registerMessage(CreakingFxHandler.class, CreakingFx.class, 12, Side.CLIENT);
        net.registerMessage(ElderCurseHandler.class, ElderCurse.class, 13, Side.CLIENT);
        net.registerMessage(WindBurstHandler.class, WindBurst.class, 14, Side.CLIENT);
        net.registerMessage(MerchantOffersHandler.class, MerchantOffersMsg.class, 15, Side.CLIENT);
        net.registerMessage(SelectTradeHandler.class, SelectTrade.class, 16, Side.SERVER);
        net.registerMessage(ShouldersHandler.class, Shoulders.class, 17, Side.CLIENT);
        net.registerMessage(DeathLocationHandler.class, DeathLocation.class, 18, Side.CLIENT);
        net.registerMessage(OverlayHandler.class, Overlay.class, 19, Side.CLIENT);
        net.registerMessage(TridentStateHandler.class, TridentState.class, 20, Side.CLIENT);
        net.registerMessage(FlightRollHandler.class, FlightRoll.class, 21, Side.SERVER);
        net.registerMessage(RollOfHandler.class, RollOf.class, 22, Side.CLIENT);
        net.registerMessage(AdvancementsHandler.class, AdvancementsMsg.class, 23, Side.CLIENT);
        net.registerMessage(Biomes3DHandler.class, Biomes3DMsg.class, 24, Side.CLIENT);
        net.registerMessage(RaidBarHandler.class, RaidBar.class, 25, Side.CLIENT);
        net.registerMessage(SnowyLeavesHandler.class, SnowyLeavesMsg.class, 26, Side.CLIENT);
        net.registerMessage(WaterlogChunkHandler.class, MsgChunk.class, 27, Side.CLIENT);
        net.registerMessage(WaterlogCellHandler.class, MsgCell.class, 28, Side.CLIENT);
        net.registerMessage(SpectatorHandler.class, SpectatorMsg.class, 29, Side.CLIENT);
        net.registerMessage(SwitchModeHandler.class, SwitchMode.class, 30, Side.SERVER);
        net.registerMessage(IdsHandler.class, IdsMsg.class, 31, Side.CLIENT);
        net.registerMessage(SetDifficultyHandler.class, SetDifficulty.class, 32, Side.SERVER);
        FMLCommonHandler.instance()
            .bus()
            .register(new SignNet.Ticks());
    }

    // ------------------------------------------------------------------ the numbers of effects, enchantments and
    // biomes (FixedIds): the server's, at the login

    public static void sendIds(EntityPlayerMP player) {
        IdsMsg msg = new IdsMsg();
        msg.ids.putAll(com.futureold.FixedIds.all());
        net.sendTo(msg, player);
    }

    public static final class IdsMsg implements IMessage {

        public final java.util.Map<String, Integer> ids = new java.util.TreeMap<>();

        @Override
        public void fromBytes(ByteBuf buf) {
            for (int n = buf.readShort(); n > 0; n--) {
                String name = ByteBufUtils.readUTF8String(buf);
                this.ids.put(name, buf.readInt());
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeShort(this.ids.size());
            for (java.util.Map.Entry<String, Integer> e : this.ids.entrySet()) {
                ByteBufUtils.writeUTF8String(buf, e.getKey());
                buf.writeInt(e.getValue());
            }
        }
    }

    public static final class IdsHandler implements IMessageHandler<IdsMsg, IMessage> {

        @Override
        public IMessage onMessage(IdsMsg m, MessageContext ctx) {
            String differences = com.futureold.FixedIds.differences(m.ids);
            if (!differences.isEmpty()) {
                FutureOld.LOGGER.error("The server's ids are not this game's:{}", differences);
                FutureOld.proxy.wrongIds(differences);
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ waterlogging (waterlog/): the cells holding a
    // fluid, a chunk's after the chunk itself, then each change

    /** The chunk was just sent to the player: its waterlogged cells, if any. */
    public static void sendWaterlogChunk(EntityPlayerMP player, Chunk chunk) {
        ChunkMask mask = WaterlogState.maskOrNull(chunk);
        if (mask != null && !mask.isEmpty()) {
            net.sendTo(new MsgChunk(chunk.xPosition, chunk.zPosition, mask), player);
        }
    }

    /** One cell changed: to the players that already have its chunk (the others get it with the chunk). */
    public static void sendWaterlogCell(World world, int x, int y, int z, int key) {
        if (!(world instanceof WorldServer)) {
            return;
        }
        MsgCell msg = null;
        for (Object o : world.playerEntities) {
            if (o instanceof EntityPlayerMP && ((WorldServer) world).getPlayerManager()
                .isPlayerWatchingChunk((EntityPlayerMP) o, x >> 4, z >> 4)) {
                if (msg == null) {
                    msg = new MsgCell(x, y, z, key);
                }
                net.sendTo(msg, (EntityPlayerMP) o);
            }
        }
    }

    public static final class WaterlogChunkHandler implements IMessageHandler<MsgChunk, IMessage> {

        @Override
        public IMessage onMessage(MsgChunk m, MessageContext ctx) {
            FutureOld.proxy.waterlogChunk(m);
            return null;
        }
    }

    public static final class WaterlogCellHandler implements IMessageHandler<MsgCell, IMessage> {

        @Override
        public IMessage onMessage(MsgCell m, MessageContext ctx) {
            FutureOld.proxy.waterlogCell(m);
            return null;
        }
    }

    // ------------------------------------------------------------------ spectator mode (spectator/)

    /** Whether the player is a spectator, and its game type (server). */
    public static void sendSpectator(EntityPlayerMP player, boolean spectator, int gameType) {
        if (player.playerNetServerHandler != null) {
            net.sendTo(new SpectatorMsg(spectator, gameType), player);
        }
    }

    // ------------------------------------------------------------------ the world's own difficulty, from the options
    // screen in the world (26.4's ServerboundChangeDifficultyPacket; com.futureold.WorldDifficulty)

    /** The own player changed the world's difficulty (client). */
    public static void setDifficulty(EnumDifficulty difficulty) {
        net.sendToServer(new SetDifficulty(difficulty.getDifficultyId()));
    }

    public static final class SetDifficulty implements IMessage {

        public int difficulty;

        public SetDifficulty() {}

        SetDifficulty(int difficulty) {
            this.difficulty = difficulty;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.difficulty = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.difficulty);
        }
    }

    public static final class SetDifficultyHandler implements IMessageHandler<SetDifficulty, IMessage> {

        @Override
        public IMessage onMessage(SetDifficulty m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            EnumDifficulty d = EnumDifficulty.getDifficultyEnum(m.difficulty & 3);
            SERVER.add(() -> com.futureold.WorldDifficulty.change(player, d));
            return null;
        }
    }

    /** The own player picked a game mode with F3 + F4 or F3 + N (client). */
    public static void switchMode(GameModeChoice mode) {
        net.sendToServer(new SwitchMode(mode.ordinal()));
    }

    public static final class SpectatorMsg implements IMessage {

        public boolean spectator;
        public int gameType;

        public SpectatorMsg() {}

        SpectatorMsg(boolean spectator, int gameType) {
            this.spectator = spectator;
            this.gameType = gameType;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.spectator = buf.readBoolean();
            this.gameType = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.spectator);
            buf.writeByte(this.gameType);
        }
    }

    public static final class SpectatorHandler implements IMessageHandler<SpectatorMsg, IMessage> {

        @Override
        public IMessage onMessage(SpectatorMsg m, MessageContext ctx) {
            boolean changed = Spectators.clientSpectator != m.spectator;
            Spectators.clientGameType = m.gameType;
            Spectators.clientSpectator = m.spectator;
            // a respawn rewrites the client's game type: set anew while spectating
            if (changed || m.spectator) {
                Spectators.clientApplyGameType = true;
            }
            return null;
        }
    }

    public static final class SwitchMode implements IMessage {

        public int mode;

        public SwitchMode() {}

        SwitchMode(int mode) {
            this.mode = mode;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.mode = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.mode);
        }
    }

    public static final class SwitchModeHandler implements IMessageHandler<SwitchMode, IMessage> {

        @Override
        public IMessage onMessage(SwitchMode m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> Spectators.switchMode(player, m.mode));
            return null;
        }
    }

    // ------------------------------------------------------------------ Bedrock's snowy leaves: the phase of the
    // dimension's frost (block/SnowyLeaves, client/SnowyLeaves)

    /** The frost of the player's dimension's leaves, 0..8 (server). */
    public static void sendSnowyLeaves(EntityPlayerMP player, int step) {
        if (player.playerNetServerHandler != null) {
            net.sendTo(new SnowyLeavesMsg(step), player);
        }
    }

    public static final class SnowyLeavesMsg implements IMessage {

        public int step;

        public SnowyLeavesMsg() {}

        SnowyLeavesMsg(int step) {
            this.step = step;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.step = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.step);
        }
    }

    public static final class SnowyLeavesHandler implements IMessageHandler<SnowyLeavesMsg, IMessage> {

        @Override
        public IMessage onMessage(SnowyLeavesMsg m, MessageContext ctx) {
            FutureOld.proxy.snowyLeaves(m.step);
            return null;
        }
    }

    // ------------------------------------------------------------------ the raid's boss bar (26.3's
    // ClientboundBossEventPacket of a raid: 1.7.10 has one boss bar, a boss entity's; client/RaidBars)

    /** An operation on a raid's bar (entity/Raid.Bar) to a player: add, remove, its progress or its name (server). */
    public static void sendRaidBar(EntityPlayerMP player, int op, java.util.UUID id, IChatComponent name,
        float progress) {
        if (player.playerNetServerHandler != null) {
            net.sendTo(
                new RaidBar(op, id, op == RaidBar.REMOVE ? "" : IChatComponent.Serializer.func_150696_a(name), progress),
                player);
        }
    }

    public static final class RaidBar implements IMessage {

        public static final int ADD = 0, REMOVE = 1, PROGRESS = 2, NAME = 3;

        public int op;
        public long most;
        public long least;
        public String name;
        public float progress;

        public RaidBar() {}

        RaidBar(int op, java.util.UUID id, String name, float progress) {
            this.op = op;
            this.most = id.getMostSignificantBits();
            this.least = id.getLeastSignificantBits();
            this.name = name;
            this.progress = progress;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.op = buf.readByte();
            this.most = buf.readLong();
            this.least = buf.readLong();
            this.name = ByteBufUtils.readUTF8String(buf);
            this.progress = buf.readFloat();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.op);
            buf.writeLong(this.most);
            buf.writeLong(this.least);
            ByteBufUtils.writeUTF8String(buf, this.name);
            buf.writeFloat(this.progress);
        }
    }

    public static final class RaidBarHandler implements IMessageHandler<RaidBar, IMessage> {

        @Override
        public IMessage onMessage(RaidBar m, MessageContext ctx) {
            FutureOld.proxy.raidBar(m);
            return null;
        }
    }

    // ------------------------------------------------------------------ biomes by quarts (26.3's chunk packet carries
    // its biomes: worldgen/platform/Biomes3D)

    /** A chunk's biomes by quarts, to a player who now watches it (server). */
    public static void sendBiomes3D(EntityPlayerMP player, int cx, int cz, byte[] quarts) {
        net.sendTo(new Biomes3DMsg(cx, cz, quarts), player);
    }

    public static final class Biomes3DMsg implements IMessage {

        public int cx, cz;
        public byte[] quarts;

        public Biomes3DMsg() {}

        Biomes3DMsg(int cx, int cz, byte[] quarts) {
            this.cx = cx;
            this.cz = cz;
            this.quarts = quarts;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.cx = buf.readInt();
            this.cz = buf.readInt();
            this.quarts = new byte[buf.readUnsignedShort()];
            buf.readBytes(this.quarts);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.cx);
            buf.writeInt(this.cz);
            buf.writeShort(this.quarts.length);
            buf.writeBytes(this.quarts);
        }
    }

    public static final class Biomes3DHandler implements IMessageHandler<Biomes3DMsg, IMessage> {

        @Override
        public IMessage onMessage(Biomes3DMsg m, MessageContext ctx) {
            FutureOld.proxy.biomes3D(m.cx, m.cz, m.quarts);
            return null;
        }
    }

    // ------------------------------------------------------------------ advancements (26.3's
    // ClientboundUpdateAdvancementsPacket: the client has the advancements themselves, advancement/Advancements)

    /**
     * The advancements a player now sees and no longer sees, and the criteria done of those whose progress changed
     * (with when; the others are not); reset: all anew; show: toasts for those done now (server).
     */
    public static void sendAdvancements(EntityPlayerMP player, boolean reset, java.util.List<String> added,
        java.util.List<String> removed, java.util.Map<String, java.util.Map<String, Long>> progress, boolean show) {
        net.sendTo(new AdvancementsMsg(reset, added, removed, progress, show), player);
    }

    public static final class AdvancementsMsg implements IMessage {

        public boolean reset;
        public boolean show;
        public java.util.List<String> added = new java.util.ArrayList<>();
        public java.util.List<String> removed = new java.util.ArrayList<>();
        public java.util.Map<String, java.util.Map<String, Long>> progress = new java.util.HashMap<>();

        public AdvancementsMsg() {}

        AdvancementsMsg(boolean reset, java.util.List<String> added, java.util.List<String> removed,
            java.util.Map<String, java.util.Map<String, Long>> progress, boolean show) {
            this.reset = reset;
            this.added = added;
            this.removed = removed;
            this.progress = progress;
            this.show = show;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.reset = buf.readBoolean();
            this.show = buf.readBoolean();
            for (int i = buf.readInt(); i > 0; i--) {
                this.added.add(ByteBufUtils.readUTF8String(buf));
            }
            for (int i = buf.readInt(); i > 0; i--) {
                this.removed.add(ByteBufUtils.readUTF8String(buf));
            }
            for (int i = buf.readInt(); i > 0; i--) {
                String id = ByteBufUtils.readUTF8String(buf);
                java.util.Map<String, Long> criteria = new java.util.HashMap<>();
                for (int j = buf.readInt(); j > 0; j--) {
                    String name = ByteBufUtils.readUTF8String(buf);
                    criteria.put(name, buf.readLong());
                }
                this.progress.put(id, criteria);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.reset);
            buf.writeBoolean(this.show);
            buf.writeInt(this.added.size());
            for (String s : this.added) {
                ByteBufUtils.writeUTF8String(buf, s);
            }
            buf.writeInt(this.removed.size());
            for (String s : this.removed) {
                ByteBufUtils.writeUTF8String(buf, s);
            }
            buf.writeInt(this.progress.size());
            for (java.util.Map.Entry<String, java.util.Map<String, Long>> e : this.progress.entrySet()) {
                ByteBufUtils.writeUTF8String(buf, e.getKey());
                buf.writeInt(e.getValue()
                    .size());
                for (java.util.Map.Entry<String, Long> c : e.getValue()
                    .entrySet()) {
                    ByteBufUtils.writeUTF8String(buf, c.getKey());
                    buf.writeLong(c.getValue());
                }
            }
        }
    }

    public static final class AdvancementsHandler implements IMessageHandler<AdvancementsMsg, IMessage> {

        @Override
        public IMessage onMessage(AdvancementsMsg m, MessageContext ctx) {
            FutureOld.proxy.advancements(m);
            return null;
        }
    }

    // ------------------------------------------------------------------ trading (26.3's ClientboundMerchantOffersPacket,
    // ServerboundSelectTradePacket)

    /** sendMerchantOffers: a trading screen's offers, the merchant's level and experience (server). */
    public static void sendMerchantOffers(EntityPlayerMP player, int windowId, com.futureold.trade.MerchantOffers offers,
        int level, int xp, boolean showProgress, boolean canRestock) {
        net.sendTo(new MerchantOffersMsg(windowId, offers, level, xp, showProgress, canRestock), player);
    }

    /** The trade the player selected (client). */
    public static void selectTrade(int index) {
        net.sendToServer(new SelectTrade(index));
    }

    public static final class MerchantOffersMsg implements IMessage {

        public int windowId;
        public com.futureold.trade.MerchantOffers offers;
        public int level;
        public int xp;
        public boolean showProgress;
        public boolean canRestock;

        public MerchantOffersMsg() {}

        MerchantOffersMsg(int windowId, com.futureold.trade.MerchantOffers offers, int level, int xp,
            boolean showProgress, boolean canRestock) {
            this.windowId = windowId;
            this.offers = offers;
            this.level = level;
            this.xp = xp;
            this.showProgress = showProgress;
            this.canRestock = canRestock;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.windowId = buf.readInt();
            this.offers = com.futureold.trade.MerchantOffers.read(buf);
            this.level = buf.readInt();
            this.xp = buf.readInt();
            this.showProgress = buf.readBoolean();
            this.canRestock = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.windowId);
            this.offers.write(buf);
            buf.writeInt(this.level);
            buf.writeInt(this.xp);
            buf.writeBoolean(this.showProgress);
            buf.writeBoolean(this.canRestock);
        }
    }

    public static final class MerchantOffersHandler implements IMessageHandler<MerchantOffersMsg, IMessage> {

        @Override
        public IMessage onMessage(MerchantOffersMsg m, MessageContext ctx) {
            FutureOld.proxy.merchantOffers(m);
            return null;
        }
    }

    public static final class SelectTrade implements IMessage {

        int index;

        public SelectTrade() {}

        SelectTrade(int index) {
            this.index = index;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.index = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.index);
        }
    }

    /** handleSelectTrade: the screen's selection, its payment moved into the slots. */
    public static final class SelectTradeHandler implements IMessageHandler<SelectTrade, IMessage> {

        @Override
        public IMessage onMessage(SelectTrade m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> {
                if (player.openContainer instanceof com.futureold.trade.ContainerMerchant) {
                    com.futureold.trade.ContainerMerchant menu = (com.futureold.trade.ContainerMerchant) player.openContainer;
                    if (menu.canInteractWith(player)) {
                        menu.setSelectionHint(m.index);
                        menu.tryMoveItems(m.index);
                        menu.detectAndSendChanges();
                    }
                }
            });
            return null;
        }
    }

    /** Opens the editor of a sign's side on the player's client (server). */
    public static void openEditor(EntityPlayer player, int x, int y, int z, boolean front) {
        if (player instanceof EntityPlayerMP) {
            net.sendTo(new Open(x, y, z, front), (EntityPlayerMP) player);
        }
    }

    /** Sends the text of the side being edited (client). */
    public static void sendText(int x, int y, int z, boolean front, String[] lines) {
        net.sendToServer(new Edit(x, y, z, front, lines));
    }

    /** A vibration's way to a sculk sensor, for the clients near it to draw (server). */
    public static void sendVibration(net.minecraft.world.World world, double fx, double fy, double fz, double tx,
        double ty, double tz, int ticks) {
        net.sendToAllAround(
            new Vibration(fx, fy, fz, tx, ty, tz, ticks),
            new NetworkRegistry.TargetPoint(world.provider.dimensionId, tx, ty, tz, 64.0D));
    }

    /** How many bee stingers a player has in it, for the clients that see it (server). */
    public static void sendStingers(EntityPlayer player, int count, EntityPlayerMP only) {
        StingerCount m = new StingerCount(player.getEntityId(), count);
        if (only != null) {
            net.sendTo(m, only);
            return;
        }
        if (player instanceof EntityPlayerMP) {
            net.sendTo(m, (EntityPlayerMP) player);
        }
        for (Object o : ((net.minecraft.world.WorldServer) player.worldObj).getEntityTracker()
            .getTrackingPlayers(player)) {
            net.sendTo(m, (EntityPlayerMP) o);
        }
    }

    /**
     * The parrots on a player's shoulders (26.3's DATA_SHOULDER_PARROT_LEFT/RIGHT), for the clients that see it and its
     * own, or only one (server): their variants, -1 for none.
     */
    public static void sendShoulders(EntityPlayer player, int left, int right, EntityPlayerMP only) {
        Shoulders m = new Shoulders(player.getEntityId(), left, right);
        if (only != null) {
            net.sendTo(m, only);
            return;
        }
        if (player instanceof EntityPlayerMP) {
            net.sendTo(m, (EntityPlayerMP) player);
        }
        for (Object o : ((net.minecraft.world.WorldServer) player.worldObj).getEntityTracker()
            .getTrackingPlayers(player)) {
            net.sendTo(m, (EntityPlayerMP) o);
        }
    }

    public static final class Shoulders implements IMessage {

        int entity;
        int left;
        int right;

        public Shoulders() {}

        Shoulders(int entity, int left, int right) {
            this.entity = entity;
            this.left = left;
            this.right = right;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
            this.left = buf.readByte();
            this.right = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
            buf.writeByte(this.left);
            buf.writeByte(this.right);
        }
    }

    public static final class ShouldersHandler implements IMessageHandler<Shoulders, IMessage> {

        @Override
        public IMessage onMessage(Shoulders m, MessageContext ctx) {
            if (m.left < 0 && m.right < 0) {
                com.futureold.entity.ShoulderParrots.CLIENT.remove(m.entity);
            } else {
                com.futureold.entity.ShoulderParrots.CLIENT.put(m.entity, new int[] { m.left, m.right });
            }
            return null;
        }
    }

    /** ServerPlayer.sendOverlayMessage: a message above the player's hotbar (server). */
    public static void overlay(EntityPlayerMP player, IChatComponent message) {
        net.sendTo(new Overlay(IChatComponent.Serializer.func_150696_a(message)), player);
    }

    public static final class Overlay implements IMessage {

        String json;

        public Overlay() {}

        Overlay(String json) {
            this.json = json;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.json = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, this.json);
        }
    }

    public static final class OverlayHandler implements IMessageHandler<Overlay, IMessage> {

        @Override
        public IMessage onMessage(Overlay m, MessageContext ctx) {
            FutureOld.proxy.overlayMessage(IChatComponent.Serializer.func_150699_a(m.json));
            return null;
        }
    }

    /** The player's last death location {dimension, x, y, z} or null, for its own client (server). */
    public static void sendDeathLocation(EntityPlayerMP player, int[] location) {
        net.sendTo(new DeathLocation(location), player);
    }

    public static final class DeathLocation implements IMessage {

        int[] location;

        public DeathLocation() {}

        DeathLocation(int[] location) {
            this.location = location;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.location = buf.readBoolean()
                ? new int[] { buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt() }
                : null;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.location != null);
            if (this.location != null) {
                for (int v : this.location) {
                    buf.writeInt(v);
                }
            }
        }
    }

    public static final class DeathLocationHandler implements IMessageHandler<DeathLocation, IMessage> {

        @Override
        public IMessage onMessage(DeathLocation m, MessageContext ctx) {
            com.futureold.entity.DeathLocations.client = m.location;
            return null;
        }
    }

    /** ServerboundMoveVehiclePacket: where the rider's client has its boat, and its paddles (client). */
    public static void moveVehicle(com.futureold.entity.EntityModBoat boat, boolean left, boolean right) {
        net.sendToServer(
            new MoveVehicle(boat.getEntityId(), boat.posX, boat.posY, boat.posZ, boat.rotationYaw, left, right));
    }

    public static final class MoveVehicle implements IMessage {

        int id;
        double x, y, z;
        float yaw;
        boolean left, right;

        public MoveVehicle() {}

        MoveVehicle(int id, double x, double y, double z, float yaw, boolean left, boolean right) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.left = left;
            this.right = right;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.id = buf.readInt();
            this.x = buf.readDouble();
            this.y = buf.readDouble();
            this.z = buf.readDouble();
            this.yaw = buf.readFloat();
            this.left = buf.readBoolean();
            this.right = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.id);
            buf.writeDouble(this.x);
            buf.writeDouble(this.y);
            buf.writeDouble(this.z);
            buf.writeFloat(this.yaw);
            buf.writeBoolean(this.left);
            buf.writeBoolean(this.right);
        }
    }

    public static final class MoveVehicleHandler implements IMessageHandler<MoveVehicle, IMessage> {

        @Override
        public IMessage onMessage(MoveVehicle m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> {
                net.minecraft.entity.Entity e = player.worldObj.getEntityByID(m.id);
                if (e instanceof com.futureold.entity.EntityModBoat) {
                    ((com.futureold.entity.EntityModBoat) e).moveFromRider(player, m.x, m.y, m.z, m.yaw, m.left, m.right);
                }
            });
            return null;
        }
    }

    /** The own player jabbed with a spear (client). */
    public static void stab() {
        net.sendToServer(new Stab());
    }

    /** Lunge's push of the own player, which only its client moves (server). */
    public static void sendImpulse(EntityPlayerMP player, double x, double z) {
        net.sendTo(new Impulse(x, z), player);
    }

    /** A charged spear hit something: its sound and jolt where the player is seen (server). */
    public static void sendKineticHit(EntityPlayer player) {
        KineticHit m = new KineticHit(player.getEntityId());
        for (EntityPlayerMP to : com.futureold.entity.Spears.watchers(player)) {
            net.sendTo(m, to);
        }
    }

    public static final class Stab implements IMessage {

        public Stab() {}

        @Override
        public void fromBytes(ByteBuf buf) {}

        @Override
        public void toBytes(ByteBuf buf) {}
    }

    public static final class StabHandler implements IMessageHandler<Stab, IMessage> {

        @Override
        public IMessage onMessage(Stab m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> com.futureold.entity.Spears.jab(player));
            return null;
        }
    }

    /**
     * The trails between a creaking heart and its creaking (26.3's TrailParticleOption sent with sendParticles, forced:
     * seen within 512): from and to of each (six numbers), its lifetime, one color (server).
     */
    public static void sendTrails(net.minecraft.world.World world, double x, double y, double z, int color,
        double[] trails, int[] lifetimes) {
        net.sendToAllAround(
            new CreakingFx(color, trails, lifetimes),
            new NetworkRegistry.TargetPoint(world.provider.dimensionId, x, y, z, 512.0D));
    }

    /**
     * A tearing creaking's crumbs (26.3's BLOCK_CRUMBLE sent with sendParticles: seen within 32): the count about the
     * middle, spread by the three, of pale oak wood or (heart) the awake creaking heart (server).
     */
    public static void sendCrumble(net.minecraft.world.World world, double x, double y, double z, double xs, double ys,
        double zs, int count, boolean heart) {
        net.sendToAllAround(
            new CreakingFx(new double[] { x, y, z, xs, ys, zs }, count, heart),
            new NetworkRegistry.TargetPoint(world.provider.dimensionId, x, y, z, 32.0D));
    }

    public static final class CreakingFx implements IMessage {

        /** 0 trails, 1 crumbs of wood, 2 crumbs of the heart. */
        int kind;
        int color;
        double[] values;
        int[] ints;

        public CreakingFx() {}

        CreakingFx(int color, double[] trails, int[] lifetimes) {
            this.kind = 0;
            this.color = color;
            this.values = trails;
            this.ints = lifetimes;
        }

        CreakingFx(double[] place, int count, boolean heart) {
            this.kind = heart ? 2 : 1;
            this.values = place;
            this.ints = new int[] { count };
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.kind = buf.readByte();
            this.color = buf.readInt();
            this.values = new double[buf.readShort()];
            for (int i = 0; i < this.values.length; i++) {
                this.values[i] = buf.readDouble();
            }
            this.ints = new int[buf.readShort()];
            for (int i = 0; i < this.ints.length; i++) {
                this.ints[i] = buf.readInt();
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.kind);
            buf.writeInt(this.color);
            buf.writeShort(this.values.length);
            for (double v : this.values) {
                buf.writeDouble(v);
            }
            buf.writeShort(this.ints.length);
            for (int v : this.ints) {
                buf.writeInt(v);
            }
        }
    }

    public static final class CreakingFxHandler implements IMessageHandler<CreakingFx, IMessage> {

        @Override
        public IMessage onMessage(CreakingFx m, MessageContext ctx) {
            if (m.kind == 0) {
                FutureOld.proxy.creakingTrails(m.color, m.values, m.ints);
            } else {
                double[] v = m.values;
                FutureOld.proxy.creakingCrumble(v[0], v[1], v[2], v[3], v[4], v[5], m.ints[0], m.kind == 2);
            }
            return null;
        }
    }

    /**
     * ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT: the elder guardian's ghost before the player's eyes, with its
     * curse's sound unless the guardian is silent (server).
     */
    public static void sendElderCurse(EntityPlayerMP player, boolean sound) {
        net.sendTo(new ElderCurse(sound), player);
    }

    public static final class ElderCurse implements IMessage {

        boolean sound;

        public ElderCurse() {}

        ElderCurse(boolean sound) {
            this.sound = sound;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.sound = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.sound);
        }
    }

    public static final class ElderCurseHandler implements IMessageHandler<ElderCurse, IMessage> {

        @Override
        public IMessage onMessage(ElderCurse m, MessageContext ctx) {
            FutureOld.proxy.elderCurse(m.sound);
            return null;
        }
    }

    /**
     * ClientboundExplodePacket of a wind burst: where, whether large (its gusts), whose (the sound), and the push the
     * player took, or null (server).
     */
    public static void sendWindBurst(EntityPlayerMP player, double x, double y, double z, boolean large,
        boolean breeze, double[] knockback) {
        net.sendTo(new WindBurst(x, y, z, large, breeze, knockback), player);
    }

    public static final class WindBurst implements IMessage {

        double x, y, z;
        boolean large, breeze;
        double[] knockback;

        public WindBurst() {}

        WindBurst(double x, double y, double z, boolean large, boolean breeze, double[] knockback) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.large = large;
            this.breeze = breeze;
            this.knockback = knockback;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.x = buf.readDouble();
            this.y = buf.readDouble();
            this.z = buf.readDouble();
            this.large = buf.readBoolean();
            this.breeze = buf.readBoolean();
            if (buf.readBoolean()) {
                this.knockback = new double[] { buf.readDouble(), buf.readDouble(), buf.readDouble() };
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeDouble(this.x);
            buf.writeDouble(this.y);
            buf.writeDouble(this.z);
            buf.writeBoolean(this.large);
            buf.writeBoolean(this.breeze);
            buf.writeBoolean(this.knockback != null);
            if (this.knockback != null) {
                for (double v : this.knockback) {
                    buf.writeDouble(v);
                }
            }
        }
    }

    public static final class WindBurstHandler implements IMessageHandler<WindBurst, IMessage> {

        @Override
        public IMessage onMessage(WindBurst m, MessageContext ctx) {
            FutureOld.proxy.windBurst(m.x, m.y, m.z, m.large, m.breeze, m.knockback);
            return null;
        }
    }

    public static final class Impulse implements IMessage {

        double x, z;

        public Impulse() {}

        Impulse(double x, double z) {
            this.x = x;
            this.z = z;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.x = buf.readDouble();
            this.z = buf.readDouble();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeDouble(this.x);
            buf.writeDouble(this.z);
        }
    }

    public static final class ImpulseHandler implements IMessageHandler<Impulse, IMessage> {

        @Override
        public IMessage onMessage(Impulse m, MessageContext ctx) {
            FutureOld.proxy.impulse(m.x, m.z);
            return null;
        }
    }

    public static final class KineticHit implements IMessage {

        int entity;

        public KineticHit() {}

        KineticHit(int entity) {
            this.entity = entity;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
        }
    }

    public static final class KineticHitHandler implements IMessageHandler<KineticHit, IMessage> {

        @Override
        public IMessage onMessage(KineticHit m, MessageContext ctx) {
            FutureOld.proxy.kineticHit(m.entity);
            return null;
        }
    }

    /** The own shield was knocked down by an axe, for so many ticks (server). */
    public static void sendShieldDown(EntityPlayerMP player, int ticks) {
        net.sendTo(new ShieldDown(ticks), player);
    }

    public static final class ShieldDown implements IMessage {

        int ticks;

        public ShieldDown() {}

        ShieldDown(int ticks) {
            this.ticks = ticks;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.ticks = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.ticks);
        }
    }

    public static final class ShieldDownHandler implements IMessageHandler<ShieldDown, IMessage> {

        @Override
        public IMessage onMessage(ShieldDown m, MessageContext ctx) {
            com.futureold.entity.Shields.clientDisabled = m.ticks;
            return null;
        }
    }

    /** The own player starts gliding on elytra, the server is asked to agree (client). */
    public static void startGliding() {
        net.sendToServer(new Glide());
    }

    /** The own player, gliding, flew into a wall: the damage (client; only it moves its player). */
    public static void flewIntoWall(float damage) {
        net.sendToServer(new Wall(damage));
    }

    public static final class Glide implements IMessage {

        public Glide() {}

        @Override
        public void fromBytes(ByteBuf buf) {}

        @Override
        public void toBytes(ByteBuf buf) {}
    }

    public static final class GlideHandler implements IMessageHandler<Glide, IMessage> {

        @Override
        public IMessage onMessage(Glide m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> com.futureold.entity.Elytra.serverStart(player));
            return null;
        }
    }

    public static final class Wall implements IMessage {

        float damage;

        public Wall() {}

        Wall(float damage) {
            this.damage = damage;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.damage = buf.readFloat();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeFloat(this.damage);
        }
    }

    public static final class WallHandler implements IMessageHandler<Wall, IMessage> {

        @Override
        public IMessage onMessage(Wall m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> com.futureold.entity.Elytra.serverWallHit(player, m.damage));
            return null;
        }
    }

    /**
     * A thrown trident's exact state when it changed (a hit, a bounce, a fall, its way back), to the clients that track
     * it (server): 1.7.10's tracker sends a position every 20 ticks in 1/32 steps, and the clients find no entity hits.
     */
    public static void sendTridentState(com.futureold.entity.EntityThrownTrident trident) {
        TridentState m = new TridentState(trident);
        for (Object o : ((net.minecraft.world.WorldServer) trident.worldObj).getEntityTracker()
            .getTrackingPlayers(trident)) {
            net.sendTo(m, (EntityPlayerMP) o);
        }
    }

    public static final class TridentState implements IMessage {

        int entity;
        double x, y, z, mx, my, mz;
        float yaw, pitch;
        boolean inGround, dealtDamage;
        byte shake;

        public TridentState() {}

        TridentState(com.futureold.entity.EntityThrownTrident t) {
            this.entity = t.getEntityId();
            this.x = t.posX;
            this.y = t.posY;
            this.z = t.posZ;
            this.mx = t.motionX;
            this.my = t.motionY;
            this.mz = t.motionZ;
            this.yaw = t.rotationYaw;
            this.pitch = t.rotationPitch;
            this.inGround = t.isInGround();
            this.dealtDamage = t.hasDealtDamage();
            this.shake = (byte) t.shakeTime;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
            this.x = buf.readDouble();
            this.y = buf.readDouble();
            this.z = buf.readDouble();
            this.mx = buf.readDouble();
            this.my = buf.readDouble();
            this.mz = buf.readDouble();
            this.yaw = buf.readFloat();
            this.pitch = buf.readFloat();
            this.inGround = buf.readBoolean();
            this.dealtDamage = buf.readBoolean();
            this.shake = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
            buf.writeDouble(this.x);
            buf.writeDouble(this.y);
            buf.writeDouble(this.z);
            buf.writeDouble(this.mx);
            buf.writeDouble(this.my);
            buf.writeDouble(this.mz);
            buf.writeFloat(this.yaw);
            buf.writeFloat(this.pitch);
            buf.writeBoolean(this.inGround);
            buf.writeBoolean(this.dealtDamage);
            buf.writeByte(this.shake);
        }
    }

    public static final class TridentStateHandler implements IMessageHandler<TridentState, IMessage> {

        @Override
        public IMessage onMessage(TridentState m, MessageContext ctx) {
            net.minecraft.entity.Entity e = FutureOld.proxy.clientEntity(m.entity);
            if (e instanceof com.futureold.entity.EntityThrownTrident) {
                ((com.futureold.entity.EntityThrownTrident) e)
                    .applyState(m.x, m.y, m.z, m.mx, m.my, m.mz, m.yaw, m.pitch, m.inGround, m.dealtDamage, m.shake);
            }
            return null;
        }
    }

    /** A baby's growing up stopped (locked) or started again, for the clients that see it to show (server). */
    public static void sendAgeLock(net.minecraft.entity.Entity mob, boolean locked) {
        AgeLock m = new AgeLock(mob.getEntityId(), locked);
        for (Object o : ((net.minecraft.world.WorldServer) mob.worldObj).getEntityTracker()
            .getTrackingPlayers(mob)) {
            net.sendTo(m, (EntityPlayerMP) o);
        }
    }

    public static final class AgeLock implements IMessage {

        int entity;
        boolean locked;

        public AgeLock() {}

        AgeLock(int entity, boolean locked) {
            this.entity = entity;
            this.locked = locked;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
            this.locked = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
            buf.writeBoolean(this.locked);
        }
    }

    public static final class AgeLockHandler implements IMessageHandler<AgeLock, IMessage> {

        @Override
        public IMessage onMessage(AgeLock m, MessageContext ctx) {
            FutureOld.proxy.ageLockParticles(m.entity, m.locked);
            return null;
        }
    }

    public static final class StingerCount implements IMessage {

        int entity;
        int count;

        public StingerCount() {}

        StingerCount(int entity, int count) {
            this.entity = entity;
            this.count = count;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
            this.count = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
            buf.writeByte(this.count);
        }
    }

    public static final class StingersHandler implements IMessageHandler<StingerCount, IMessage> {

        @Override
        public IMessage onMessage(StingerCount m, MessageContext ctx) {
            com.futureold.entity.Stingers.CLIENT.put(m.entity, m.count);
            return null;
        }
    }

    public static final class Vibration implements IMessage {

        double[] p = new double[6];
        int ticks;

        public Vibration() {}

        Vibration(double fx, double fy, double fz, double tx, double ty, double tz, int ticks) {
            this.p = new double[] { fx, fy, fz, tx, ty, tz };
            this.ticks = ticks;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            for (int i = 0; i < 6; i++) {
                this.p[i] = buf.readFloat();
            }
            this.ticks = buf.readShort();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            for (int i = 0; i < 6; i++) {
                buf.writeFloat((float) this.p[i]);
            }
            buf.writeShort(this.ticks);
        }
    }

    public static final class VibrationHandler implements IMessageHandler<Vibration, IMessage> {

        @Override
        public IMessage onMessage(Vibration m, MessageContext ctx) {
            FutureOld.proxy.vibrationParticle(m.p[0], m.p[1], m.p[2], m.p[3], m.p[4], m.p[5], m.ticks);
            return null;
        }
    }

    public static final class Ticks {

        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                for (Runnable r; (r = SERVER.poll()) != null;) {
                    r.run();
                }
            }
        }
    }

    // ------------------------------------------------------------------ server -> client: open the editor

    public static final class Open implements IMessage {

        int x;
        int y;
        int z;
        boolean front;

        public Open() {}

        Open(int x, int y, int z, boolean front) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.front = front;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.x = buf.readInt();
            this.y = buf.readInt();
            this.z = buf.readInt();
            this.front = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.x);
            buf.writeInt(this.y);
            buf.writeInt(this.z);
            buf.writeBoolean(this.front);
        }
    }

    public static final class OpenHandler implements IMessageHandler<Open, IMessage> {

        @Override
        public IMessage onMessage(Open m, MessageContext ctx) {
            FutureOld.proxy.openSignEditor(m.x, m.y, m.z, m.front);
            return null;
        }
    }

    // ------------------------------------------------------------------ client -> server: the text

    public static final class Edit implements IMessage {

        int x;
        int y;
        int z;
        boolean front;
        String[] lines = new String[4];

        public Edit() {}

        Edit(int x, int y, int z, boolean front, String[] lines) {
            this(x, y, z, front);
            this.lines = lines;
        }

        private Edit(int x, int y, int z, boolean front) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.front = front;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.x = buf.readInt();
            this.y = buf.readInt();
            this.z = buf.readInt();
            this.front = buf.readBoolean();
            for (int i = 0; i < 4; i++) {
                this.lines[i] = ByteBufUtils.readUTF8String(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.x);
            buf.writeInt(this.y);
            buf.writeInt(this.z);
            buf.writeBoolean(this.front);
            for (int i = 0; i < 4; i++) {
                ByteBufUtils.writeUTF8String(buf, this.lines[i] == null ? "" : this.lines[i]);
            }
        }
    }

    public static final class EditHandler implements IMessageHandler<Edit, IMessage> {

        @Override
        public IMessage onMessage(Edit m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> apply(player, m));
            return null;
        }
    }

    /** Only the player the sign was opened for, near it, on an unwaxed sign; plain text only. */
    private static void apply(EntityPlayerMP player, Edit m) {
        TileEntity te = player.worldObj.getTileEntity(m.x, m.y, m.z);
        if (!(te instanceof TileModSign)) {
            return;
        }
        TileModSign sign = (TileModSign) te;
        if (sign.editor != player || sign.waxed || player.getDistanceSq(m.x + 0.5D, m.y + 0.5D, m.z + 0.5D) > 64.0D) {
            return;
        }
        TileModSign.Side side = sign.side(m.front);
        for (int i = 0; i < 4; i++) {
            // EnumChatFormatting.getTextWithoutFormattingCodes is client-only: its pattern
            String plain = m.lines[i] == null ? "" : FORMATTING.matcher(m.lines[i]).replaceAll("");
            StringBuilder b = new StringBuilder();
            for (char c : plain.toCharArray()) {
                if (ChatAllowedCharacters.isAllowedCharacter(c) && b.length() < MAX_LINE) {
                    b.append(c);
                }
            }
            side.lines[i] = b.toString();
        }
        sign.editor = null;
        sign.changed();
    }


    // ------------------------------------------------------------------ free flight's roll (not 26.3's)

    /** The own player's roll in free flight on elytra, in degrees, 0 when it ends (client, client/FreeFlight). */
    public static void sendFlightRoll(float roll) {
        net.sendToServer(new FlightRoll(0, roll));
    }

    /** A player's free-flight roll, from its client: to the clients that see it, while it glides (else 0). */
    private static void relayRoll(EntityPlayerMP player, float roll) {
        if (Float.isNaN(roll) || !com.futureold.entity.Elytra.isFlying(player)) {
            roll = 0.0F;
        }
        RollOf m = new RollOf(player.getEntityId(), MathHelper.wrapAngleTo180_float(roll));
        for (Object o : ((net.minecraft.world.WorldServer) player.worldObj).getEntityTracker()
            .getTrackingPlayers(player)) {
            net.sendTo(m, (EntityPlayerMP) o);
        }
    }

    public static class FlightRoll implements IMessage {

        int entity;
        float roll;

        public FlightRoll() {}

        FlightRoll(int entity, float roll) {
            this.entity = entity;
            this.roll = roll;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entity = buf.readInt();
            this.roll = buf.readFloat();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entity);
            buf.writeFloat(this.roll);
        }
    }

    public static final class FlightRollHandler implements IMessageHandler<FlightRoll, IMessage> {

        @Override
        public IMessage onMessage(FlightRoll m, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            SERVER.add(() -> relayRoll(player, m.roll));
            return null;
        }
    }

    public static final class RollOf extends FlightRoll {

        public RollOf() {}

        RollOf(int entity, float roll) {
            super(entity, roll);
        }
    }

    public static final class RollOfHandler implements IMessageHandler<RollOf, IMessage> {

        @Override
        public IMessage onMessage(RollOf m, MessageContext ctx) {
            com.futureold.client.FlightRolls.received(m.entity, m.roll);
            return null;
        }
    }
}
