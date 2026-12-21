package com.futureold.block;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import com.futureold.FutureOld;
import com.futureold.item.ModItems;

/** Vault tile: wakes for nearby players, takes a key once per player and ejects the reward. */
public class Vault extends TileEntity {

    private static final int UNLOCKING_DELAY_TICKS = 14;
    private static final int DISPLAY_CYCLE_TICK_RATE = 20;
    private static final int INSERT_FAIL_SOUND_BUFFER_TICKS = 15;
    private static final int MAX_REWARD_PLAYERS = 128;
    private static final int STATE_TICKS = 20;
    private static final float IDLE_PARTICLE_CHANCE = 0.5F;
    private static final float AMBIENT_SOUND_CHANCE = 0.02F;

    public static final String REWARD = "minecraft:chests/trial_chambers/reward";
    public static final String REWARD_OMINOUS = "minecraft:chests/trial_chambers/reward_ominous";

    /** Level events: LevelEventHandler's 3015 (activate); 26.3's 3016 and 3017 are the mod's teleports here. */
    public static final int ACTIVATE = 3015, DEACTIVATE = 3107, EJECT_PARTICLES = 3108;

    /** VaultState: its light (LightLevel: half lit 6, lit 12). */
    public enum State {

        INACTIVE(6),
        ACTIVE(12),
        UNLOCKING(12),
        EJECTING(12);

        public final int lightLevel;

        State(int lightLevel) {
            this.lightLevel = lightLevel;
        }
    }

    // ------------------------------------------------------------------ config
    String lootTable = REWARD;
    double activationRange = 4.0D;
    double deactivationRange = 4.5D;
    /** The key: 26.3's item id and count (none: it takes nothing). */
    String keyItem = "minecraft:trial_key";
    int keyCount = 1;
    String overrideLootTableToDisplay;
    boolean ominous;

    // ------------------------------------------------------------------ server data
    private final Set<UUID> rewardedPlayers = new LinkedHashSet<>();
    private long stateUpdatingResumesAt;
    private final List<ItemStack> itemsToEject = new ArrayList<>();
    private long lastInsertFailTimestamp;
    private int totalEjectionsNeeded;
    private boolean serverDirty;

    // ------------------------------------------------------------------ shared data
    private ItemStack displayItem;
    private Set<UUID> connectedPlayers = new LinkedHashSet<>();
    private double connectedParticlesRange = 4.5D;
    private boolean sharedDirty;

    // ------------------------------------------------------------------ client data
    public float currentSpin;
    public float previousSpin;

    public static State state(int meta) {
        return State.values()[meta >> 2 & 3];
    }

    public static int facing(int meta) {
        return meta & 3;
    }

    public State getState() {
        return state(this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord));
    }

    public boolean isOminous() {
        return this.ominous;
    }

    public ItemStack displayItem() {
        return this.displayItem;
    }

    /** Makes it an ominous or plain vault with the matching key and loot table. */
    public void setOminous(boolean ominous) {
        this.ominous = ominous;
        this.keyItem = ominous ? "minecraft:ominous_trial_key" : "minecraft:trial_key";
        this.keyCount = 1;
        this.lootTable = ominous ? REWARD_OMINOUS : REWARD;
        this.overrideLootTableToDisplay = null;
        markDirty();
        if (this.worldObj != null) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    private long time() {
        return this.worldObj.getTotalWorldTime();
    }

    // ------------------------------------------------------------------ the server

    @Override
    public void updateEntity() {
        if (this.worldObj.isRemote) {
            tickClient();
            return;
        }
        State current = getState();
        if (time() % DISPLAY_CYCLE_TICK_RATE == 0L && current == State.ACTIVE) {
            cycleDisplayItemFromLootTable(current);
        }
        if (time() >= this.stateUpdatingResumesAt) {
            State next = tickAndGetNext(current);
            if (next != current) {
                setVaultState(current, next);
            }
        }
        if (this.serverDirty || this.sharedDirty) {
            markDirty();
            if (this.sharedDirty) {
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }
            this.serverDirty = false;
            this.sharedDirty = false;
        }
    }

    private State tickAndGetNext(State state) {
        switch (state) {
            case INACTIVE:
                return updateStateForConnectedPlayers(this.activationRange);
            case ACTIVE:
                return updateStateForConnectedPlayers(this.deactivationRange);
            case UNLOCKING:
                pauseStateUpdatingUntil(time() + STATE_TICKS);
                return State.EJECTING;
            case EJECTING:
                if (this.itemsToEject.isEmpty()) {
                    this.totalEjectionsNeeded = 0;
                    this.serverDirty = true;
                    return updateStateForConnectedPlayers(this.deactivationRange);
                }
                float progress = ejectionProgress();
                ejectResultItem(popNextItemToEject(), progress);
                setDisplayItem(nextItemToEject());
                pauseStateUpdatingUntil(time() + STATE_TICKS);
                return State.EJECTING;
            default:
                return state;
        }
    }

    private State updateStateForConnectedPlayers(double range) {
        updateConnectedPlayersWithinRange(range);
        pauseStateUpdatingUntil(time() + STATE_TICKS);
        return this.connectedPlayers.isEmpty() ? State.INACTIVE : State.ACTIVE;
    }

    /** Updates the players in range that it has not rewarded yet. */
    private void updateConnectedPlayersWithinRange(double range) {
        Set<UUID> now = new LinkedHashSet<>();
        for (Object o : this.worldObj.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (com.futureold.spectator.Spectators.is(p)) {
                continue;
            }
            int dx = MathHelper.floor_double(p.posX) - this.xCoord;
            int dy = MathHelper.floor_double(p.boundingBox.minY) - this.yCoord;
            int dz = MathHelper.floor_double(p.posZ) - this.zCoord;
            if (dx * dx + dy * dy + dz * dz < range * range && !this.rewardedPlayers.contains(p.getUniqueID())) {
                now.add(p.getUniqueID());
            }
        }
        if (!this.connectedPlayers.equals(now)) {
            this.connectedPlayers = now;
            this.sharedDirty = true;
        }
    }

    private void pauseStateUpdatingUntil(long t) {
        this.stateUpdatingResumesAt = t;
        this.serverDirty = true;
    }

    /** setVaultState: the meta, and the states' exit and entry. */
    private void setVaultState(State from, State to) {
        int meta = this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
        this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, meta & 3 | to.ordinal() << 2, 3);
        if (from.lightLevel != to.lightLevel) {
            this.worldObj.func_147451_t(this.xCoord, this.yCoord, this.zCoord);
        }
        if (from == State.EJECTING) {
            playSound("close_shutter");
        }
        switch (to) {
            case INACTIVE:
                setDisplayItem(null);
                this.worldObj.playAuxSFX(DEACTIVATE, this.xCoord, this.yCoord, this.zCoord, this.ominous ? 1 : 0);
                break;
            case ACTIVE:
                if (this.displayItem == null) {
                    cycleDisplayItemFromLootTable(to);
                }
                this.worldObj.playAuxSFX(ACTIVATE, this.xCoord, this.yCoord, this.zCoord, this.ominous ? 1 : 0);
                break;
            case UNLOCKING:
                playSound("insert_item");
                break;
            case EJECTING:
                playSound("open_shutter");
                break;
            default:
                break;
        }
    }

    private void playSound(String event) {
        playSound(event, 1.0F);
    }

    private void playSound(String event, float pitch) {
        this.worldObj.playSoundEffect(
            this.xCoord + 0.5D,
            this.yCoord + 0.5D,
            this.zCoord + 0.5D,
            FutureOld.MOD_ID + ":block.vault." + event,
            1.0F,
            pitch);
    }

    private boolean canEjectReward(State state) {
        return key() != null && state != State.INACTIVE;
    }

    /** cycleDisplayItemFromLootTable: one of a roll of its table (its display one's), at random; none asleep. */
    private void cycleDisplayItemFromLootTable(State state) {
        if (!canEjectReward(state)) {
            setDisplayItem(null);
            return;
        }
        String table = this.overrideLootTableToDisplay != null ? this.overrideLootTableToDisplay : this.lootTable;
        List<ItemStack> results = TrialSpawners.roll(table, this.worldObj.rand);
        setDisplayItem(results.isEmpty() ? null : results.get(this.worldObj.rand.nextInt(results.size())));
    }

    private void setDisplayItem(ItemStack stack) {
        if (!ItemStack.areItemStacksEqual(this.displayItem, stack)) {
            this.displayItem = stack == null ? null : stack.copy();
            this.sharedDirty = true;
        }
    }

    /** The key it takes (VaultConfig.keyItem), or null. */
    private ItemStack key() {
        if (this.keyItem == null || this.keyItem.isEmpty() || this.keyCount <= 0) {
            return null;
        }
        String id = this.keyItem;
        ItemStack s = id.startsWith("minecraft:") ? ModItems.stack(id.substring("minecraft:".length()), this.keyCount)
            : null;
        if (s == null) {
            Item item = (Item) Item.itemRegistry.getObject(id);
            s = item == null ? null : new ItemStack(item, this.keyCount);
        }
        return s;
    }

    /** Takes the key from a player it has not rewarded and ejects the loot, else plays the fail sound. */
    public void tryInsertKey(EntityPlayer player, ItemStack stack) {
        State state = getState();
        if (!canEjectReward(state)) {
            return;
        }
        ItemStack key = key();
        if (!(stack.getItem() == key.getItem() && stack.getItemDamage() == key.getItemDamage()
            && ItemStack.areItemStackTagsEqual(stack, key)
            && stack.stackSize >= key.stackSize)) {
            playInsertFailSound("insert_item_fail");
            return;
        }
        if (this.rewardedPlayers.contains(player.getUniqueID())) {
            playInsertFailSound("reject_rewarded_player");
            return;
        }
        List<ItemStack> items = TrialSpawners.roll(this.lootTable, this.worldObj.rand);
        if (items.isEmpty()) {
            return;
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize -= key.stackSize;
        }
        unlock(state, items);
        this.rewardedPlayers.add(player.getUniqueID());
        if (this.rewardedPlayers.size() > MAX_REWARD_PLAYERS) {
            this.rewardedPlayers.remove(this.rewardedPlayers.iterator()
                .next());
        }
        this.serverDirty = true;
        updateConnectedPlayersWithinRange(this.deactivationRange);
    }

    private void playInsertFailSound(String event) {
        if (time() >= this.lastInsertFailTimestamp + INSERT_FAIL_SOUND_BUFFER_TICKS) {
            playSound(event);
            this.lastInsertFailTimestamp = time();
        }
    }

    private void unlock(State from, List<ItemStack> items) {
        this.itemsToEject.clear();
        this.itemsToEject.addAll(items);
        this.totalEjectionsNeeded = this.itemsToEject.size();
        this.serverDirty = true;
        setDisplayItem(nextItemToEject());
        pauseStateUpdatingUntil(time() + UNLOCKING_DELAY_TICKS);
        setVaultState(from, State.UNLOCKING);
    }

    private ItemStack nextItemToEject() {
        return this.itemsToEject.isEmpty() ? null : this.itemsToEject.get(this.itemsToEject.size() - 1);
    }

    private ItemStack popNextItemToEject() {
        if (this.itemsToEject.isEmpty()) {
            return null;
        }
        this.serverDirty = true;
        return this.itemsToEject.remove(this.itemsToEject.size() - 1);
    }

    /** ejectionProgress: how far along the ejections are (1 for one). */
    private float ejectionProgress() {
        if (this.totalEjectionsNeeded == 1) {
            return 1.0F;
        }
        // Mth.inverseLerp(left, 1, total)
        float t = (this.itemsToEject.size() - 1.0F) / (this.totalEjectionsNeeded - 1.0F);
        return 1.0F - t;
    }

    /** ejectResultItem: out of its top as the trial spawner's reward, its particles and sound. */
    private void ejectResultItem(ItemStack item, float progress) {
        if (item != null) {
            Random random = this.worldObj.rand;
            EntityItem e = new EntityItem(
                this.worldObj,
                this.xCoord + 0.5D,
                this.yCoord + 1.2D - 0.125D,
                this.zCoord + 0.5D,
                item);
            double spread = 0.0172275D * 2;
            e.motionX = spread * (random.nextDouble() - random.nextDouble());
            e.motionY = 0.2D + spread * (random.nextDouble() - random.nextDouble());
            e.motionZ = spread * (random.nextDouble() - random.nextDouble());
            this.worldObj.spawnEntityInWorld(e);
        }
        this.worldObj.playAuxSFX(EJECT_PARTICLES, this.xCoord, this.yCoord, this.zCoord, 0);
        playSound("eject_item", 0.8F + 0.4F * progress);
    }

    // ------------------------------------------------------------------ the client

    /** VaultBlockEntity.Client.tick: the spin, connection particles each second, idle smoke and flames, its sound. */
    private void tickClient() {
        this.previousSpin = this.currentSpin;
        this.currentSpin = MathHelper.wrapAngleTo180_float(this.currentSpin + 10.0F);
        if (time() % 20L == 0L) {
            emitConnectionParticles();
        }
        Random random = this.worldObj.rand;
        if (random.nextFloat() <= IDLE_PARTICLE_CHANCE) {
            double[] p = randomPosInsideCage(random);
            this.worldObj.spawnParticle("smoke", p[0], p[1], p[2], 0.0D, 0.0D, 0.0D);
            if (this.displayItem != null) {
                FutureOld.proxy.trialParticle(
                    this.worldObj,
                    this.ominous ? TrialSpawner.SOUL_FIRE_FLAME : TrialSpawner.SMALL_FLAME,
                    p[0],
                    p[1],
                    p[2],
                    0.0D,
                    0.0D,
                    0.0D);
            }
        }
        if (this.displayItem != null && random.nextFloat() <= AMBIENT_SOUND_CHANCE) {
            this.worldObj.playSound(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.vault.ambient",
                random.nextFloat() * 0.25F + 0.75F,
                random.nextFloat() + 0.5F,
                false);
        }
    }

    /** randomPosInsideCage. */
    public double[] randomPosInsideCage(Random random) {
        return new double[] { this.xCoord + 0.1D + random.nextDouble() * 0.8D,
            this.yCoord + 0.25D + random.nextDouble() * 0.5D, this.zCoord + 0.1D + random.nextDouble() * 0.8D };
    }

    /** Sends particles from the keyhole toward each connected player. */
    public void emitConnectionParticles() {
        if (this.connectedPlayers.isEmpty()) {
            return;
        }
        int f = facing(this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord));
        // facing south, west, north, east
        double kx = this.xCoord + 0.5D + (f == 1 ? -0.5D : f == 3 ? 0.5D : 0.0D);
        double ky = this.yCoord + 1.75D;
        double kz = this.zCoord + 0.5D + (f == 0 ? 0.5D : f == 2 ? -0.5D : 0.0D);
        Random random = this.worldObj.rand;
        double r2 = this.connectedParticlesRange * this.connectedParticlesRange;
        for (UUID id : this.connectedPlayers) {
            EntityPlayer p = this.worldObj.func_152378_a(id);
            if (p == null) {
                continue;
            }
            int dx = MathHelper.floor_double(p.posX) - this.xCoord;
            int dy = MathHelper.floor_double(p.boundingBox.minY) - this.yCoord;
            int dz = MathHelper.floor_double(p.posZ) - this.zCoord;
            if (dx * dx + dy * dy + dz * dz > r2) {
                continue;
            }
            double tx = p.posX - kx;
            double ty = p.boundingBox.minY + p.height / 2.0F - ky;
            double tz = p.posZ - kz;
            int count = 2 + random.nextInt(4);
            for (int i = 0; i < count; i++) {
                FutureOld.proxy.trialParticle(
                    this.worldObj,
                    TrialSpawner.VAULT_CONNECTION,
                    kx,
                    ky,
                    kz,
                    tx + (random.nextFloat() - 0.5F),
                    ty + (random.nextFloat() - 0.5F),
                    tz + (random.nextFloat() - 0.5F));
            }
        }
    }

    // ------------------------------------------------------------------ NBT

    private static NBTTagList items(List<ItemStack> list) {
        NBTTagList l = new NBTTagList();
        for (ItemStack s : list) {
            l.appendTag(s.writeToNBT(new NBTTagCompound()));
        }
        return l;
    }

    private void readShared(NBTTagCompound t) {
        this.displayItem = t.hasKey("display_item", 10) ? ItemStack.loadItemStackFromNBT(t.getCompoundTag("display_item"))
            : null;
        Set<UUID> players = new LinkedHashSet<>();
        TrialSpawner.readUuids(t.getTagList("connected_players", 11), players);
        this.connectedPlayers = players;
        this.connectedParticlesRange = t.hasKey("connected_particles_range") ? t.getDouble("connected_particles_range")
            : 4.5D;
    }

    private NBTTagCompound writeShared() {
        NBTTagCompound t = new NBTTagCompound();
        if (this.displayItem != null) {
            t.setTag("display_item", this.displayItem.writeToNBT(new NBTTagCompound()));
        }
        t.setTag("connected_players", TrialSpawner.uuids(this.connectedPlayers));
        t.setDouble("connected_particles_range", this.connectedParticlesRange);
        return t;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        NBTTagCompound server = tag.getCompoundTag("server_data");
        TrialSpawner.readUuids(server.getTagList("rewarded_players", 11), this.rewardedPlayers);
        this.stateUpdatingResumesAt = server.getLong("state_updating_resumes_at");
        this.itemsToEject.clear();
        NBTTagList eject = server.getTagList("items_to_eject", 10);
        for (int i = 0; i < eject.tagCount(); i++) {
            ItemStack s = ItemStack.loadItemStackFromNBT(eject.getCompoundTagAt(i));
            if (s != null) {
                this.itemsToEject.add(s);
            }
        }
        this.totalEjectionsNeeded = server.getInteger("total_ejections_needed");
        NBTTagCompound config = tag.getCompoundTag("config");
        this.lootTable = config.hasKey("loot_table", 8) ? config.getString("loot_table") : REWARD;
        this.activationRange = config.hasKey("activation_range") ? config.getDouble("activation_range") : 4.0D;
        this.deactivationRange = config.hasKey("deactivation_range") ? config.getDouble("deactivation_range") : 4.5D;
        if (config.hasKey("key_item", 10)) {
            NBTTagCompound key = config.getCompoundTag("key_item");
            this.keyItem = key.getString("id");
            this.keyCount = key.hasKey("count") ? key.getInteger("count") : 1;
        } else {
            this.keyItem = "minecraft:trial_key";
            this.keyCount = 1;
        }
        this.overrideLootTableToDisplay = config.hasKey("override_loot_table_to_display", 8)
            ? config.getString("override_loot_table_to_display")
            : null;
        readShared(tag.getCompoundTag("shared_data"));
        this.ominous = tag.getBoolean("ominous");
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound config = new NBTTagCompound();
        config.setString("loot_table", this.lootTable);
        config.setDouble("activation_range", this.activationRange);
        config.setDouble("deactivation_range", this.deactivationRange);
        if (this.keyItem != null) {
            NBTTagCompound key = new NBTTagCompound();
            key.setString("id", this.keyItem);
            key.setInteger("count", this.keyCount);
            config.setTag("key_item", key);
        }
        if (this.overrideLootTableToDisplay != null) {
            config.setString("override_loot_table_to_display", this.overrideLootTableToDisplay);
        }
        tag.setTag("config", config);
        tag.setTag("shared_data", writeShared());
        NBTTagCompound server = new NBTTagCompound();
        server.setTag("rewarded_players", TrialSpawner.uuids(this.rewardedPlayers));
        server.setLong("state_updating_resumes_at", this.stateUpdatingResumesAt);
        server.setTag("items_to_eject", items(this.itemsToEject));
        server.setInteger("total_ejections_needed", this.totalEjectionsNeeded);
        tag.setTag("server_data", server);
        tag.setBoolean("ominous", this.ominous);
    }

    /** getUpdateTag: the shared data, and ominous (its look). */
    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("shared_data", writeShared());
        tag.setBoolean("ominous", this.ominous);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound tag = packet.func_148857_g();
        readShared(tag.getCompoundTag("shared_data"));
        boolean was = this.ominous;
        this.ominous = tag.getBoolean("ominous");
        if (was != this.ominous) {
            this.worldObj.markBlockRangeForRenderUpdate(this.xCoord, this.yCoord, this.zCoord, this.xCoord, this.yCoord,
                this.zCoord);
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 1,
            this.zCoord + 1);
    }
}
