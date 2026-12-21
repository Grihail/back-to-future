package com.futureold.advancement;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.common.DimensionManager;

import com.futureold.FutureOld;
import com.futureold.network.SignNet;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** A player's advancement progress: saved as 26.3 JSON, listens to triggers, syncs visibility to the client. */
public final class PlayerAdvancements {

    /** The game rule of 26.3's SHOW_ADVANCEMENT_MESSAGES (its older name). */
    public static final String ANNOUNCE_RULE = "announceAdvancements";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();
    private static final Map<UUID, PlayerAdvancements> PLAYERS = new HashMap<>();

    /** A criterion listening: its advancement and name (26.3's TriggerInstanceKey). */
    static final class Key {

        final Advancement advancement;
        final String criterion;

        Key(Advancement advancement, String criterion) {
            this.advancement = advancement;
            this.criterion = criterion;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key && ((Key) o).advancement == this.advancement
                && ((Key) o).criterion.equals(this.criterion);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this.advancement) * 31 + this.criterion.hashCode();
        }
    }

    private EntityPlayerMP player;
    private final File file;
    private final Map<Advancement, Progress> progress = new LinkedHashMap<>();
    private final Set<Advancement> visible = new HashSet<>();
    private final Set<Advancement> progressChanged = new HashSet<>();
    private final Set<Advancement> rootsToUpdate = new HashSet<>();
    private final Map<String, Map<Key, Advancement.Criterion>> listeners = new HashMap<>();
    private boolean firstPacket = true;

    // where levitation, the fall, the last explosion and riding in lava began, for their triggers
    double[] levitationStart;
    int levitationStartTick;
    double[] fallStart;
    double[] explosionImpact;
    net.minecraft.entity.Entity explosionCause;
    double[] lavaVehicleStart;

    private PlayerAdvancements(EntityPlayerMP player, File file) {
        this.player = player;
        this.file = file;
        load();
    }

    /** The player's (loaded the first time the server asks, and taken by its new entity after a respawn). */
    public static synchronized PlayerAdvancements of(EntityPlayerMP player) {
        UUID id = player.getUniqueID();
        PlayerAdvancements a = PLAYERS.get(id);
        if (a == null) {
            File dir = new File(DimensionManager.getCurrentSaveRootDirectory(), "advancements");
            a = new PlayerAdvancements(player, new File(dir, id + ".json"));
            PLAYERS.put(id, a);
        }
        a.player = player;
        return a;
    }

    /** The player's if loaded (no loading). */
    static synchronized PlayerAdvancements loaded(EntityPlayerMP player) {
        PlayerAdvancements a = PLAYERS.get(player.getUniqueID());
        if (a != null) {
            a.player = player;
        }
        return a;
    }

    /** The player left: saved and forgotten. */
    static synchronized void remove(EntityPlayerMP player) {
        PlayerAdvancements a = PLAYERS.remove(player.getUniqueID());
        if (a != null) {
            a.save();
        }
    }

    /** The server stopped: all saved and forgotten (another world loads its own). */
    public static synchronized void clear() {
        for (PlayerAdvancements a : PLAYERS.values()) {
            a.save();
        }
        PLAYERS.clear();
    }

    static synchronized List<PlayerAdvancements> online() {
        return new ArrayList<>(PLAYERS.values());
    }

    public EntityPlayerMP player() {
        return this.player;
    }

    // ------------------------------------------------------------------ loading and saving

    private void load() {
        if (this.file.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(this.file), "UTF-8")) {
                JsonObject o = new JsonParser().parse(r)
                    .getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                    if (!e.getValue()
                        .isJsonObject()) {
                        continue;
                    }
                    Advancement a = Advancements.get(e.getKey());
                    if (a == null) {
                        FutureOld.LOGGER.warn("Ignored advancement '{}' in progress file {}", e.getKey(), this.file);
                        continue;
                    }
                    Progress p = Progress.fromJson(
                        e.getValue()
                            .getAsJsonObject());
                    startProgress(a, p);
                    this.progressChanged.add(a);
                    markForVisibilityUpdate(a);
                }
            } catch (Exception ex) {
                FutureOld.LOGGER.error("Couldn't parse player advancements in {}", this.file, ex);
            }
        }
        // checkForAutomaticTriggers: none has no criteria; registerListeners
        for (Advancement a : Advancements.all()) {
            registerListeners(a);
        }
        // the first packet tells the client of every tab
        for (Advancement r : Advancements.roots()) {
            this.rootsToUpdate.add(r);
        }
    }

    public void save() {
        JsonObject o = new JsonObject();
        for (Map.Entry<Advancement, Progress> e : this.progress.entrySet()) {
            if (e.getValue()
                .hasProgress()) {
                o.add(
                    e.getKey().id,
                    e.getValue()
                        .toJson());
            }
        }
        try {
            File dir = this.file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new java.io.IOException("No directory " + dir);
            }
            File tmp = new File(dir, this.file.getName() + ".tmp");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8")) {
                GSON.toJson(o, w);
            }
            if (this.file.exists() && !this.file.delete()) {
                throw new java.io.IOException("Couldn't replace " + this.file);
            }
            if (!tmp.renameTo(this.file)) {
                throw new java.io.IOException("Couldn't rename " + tmp);
            }
        } catch (Exception ex) {
            FutureOld.LOGGER.error("Couldn't save player advancements to {}", this.file, ex);
        }
    }

    // ------------------------------------------------------------------ progress

    public Progress getOrStartProgress(Advancement a) {
        Progress p = this.progress.get(a);
        if (p == null) {
            p = new Progress();
            startProgress(a, p);
        }
        return p;
    }

    private void startProgress(Advancement a, Progress p) {
        p.update(a.requirements);
        this.progress.put(a, p);
    }

    /** award: a criterion done; the advancement done gives its reward and is told in the chat. */
    public boolean award(Advancement a, String criterion) {
        boolean result = false;
        Progress p = getOrStartProgress(a);
        boolean wasDone = p.isDone();
        if (p.grant(criterion)) {
            unregisterListeners(a);
            this.progressChanged.add(a);
            result = true;
            if (!wasDone && p.isDone()) {
                if (a.experience > 0) {
                    this.player.addExperience(a.experience);
                }
                if (a.display.announceToChat && this.player.worldObj.getGameRules()
                    .getGameRuleBooleanValue(ANNOUNCE_RULE)) {
                    MinecraftServer.getServer()
                        .getConfigurationManager()
                        .sendChatMsg(
                            new ChatComponentTranslation(
                                "chat.type.advancement." + a.display.frame.name,
                                this.player.func_145748_c_(),
                                a.chatName()));
                }
            }
        }
        if (!wasDone && p.isDone()) {
            markForVisibilityUpdate(a);
        }
        return result;
    }

    public boolean revoke(Advancement a, String criterion) {
        boolean result = false;
        Progress p = getOrStartProgress(a);
        boolean wasDone = p.isDone();
        if (p.revoke(criterion)) {
            registerListeners(a);
            this.progressChanged.add(a);
            result = true;
        }
        if (wasDone && !p.isDone()) {
            markForVisibilityUpdate(a);
        }
        return result;
    }

    private void markForVisibilityUpdate(Advancement a) {
        this.rootsToUpdate.add(a.root());
    }

    // ------------------------------------------------------------------ listeners

    private void registerListeners(Advancement a) {
        Progress p = getOrStartProgress(a);
        if (p.isDone()) {
            return;
        }
        for (Map.Entry<String, Advancement.Criterion> e : a.criteria.entrySet()) {
            if (!p.isCriterionDone(e.getKey())) {
                this.listeners.computeIfAbsent(
                    e.getValue().trigger,
                    t -> new HashMap<>())
                    .put(new Key(a, e.getKey()), e.getValue());
            }
        }
    }

    private void unregisterListeners(Advancement a) {
        Progress p = getOrStartProgress(a);
        for (Map.Entry<String, Advancement.Criterion> e : a.criteria.entrySet()) {
            if (p.isCriterionDone(e.getKey()) || p.isDone()) {
                Map<Key, Advancement.Criterion> m = this.listeners.get(e.getValue().trigger);
                if (m != null) {
                    m.remove(new Key(a, e.getKey()));
                    if (m.isEmpty()) {
                        this.listeners.remove(e.getValue().trigger);
                    }
                }
            }
        }
    }

    /** The criteria listening for a trigger, or null. */
    Map<Key, Advancement.Criterion> listeners(String trigger) {
        return this.listeners.get(trigger);
    }

    // ------------------------------------------------------------------ what the client sees

    /** flushDirty: the visibility of the trees that changed, and the progress of the visible, sent to the client. */
    void flushDirty() {
        if (!this.firstPacket && this.rootsToUpdate.isEmpty() && this.progressChanged.isEmpty()) {
            return;
        }
        Map<String, Progress> changed = new HashMap<>();
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (Advancement root : this.rootsToUpdate) {
            updateTreeVisibility(root, added, removed);
        }
        this.rootsToUpdate.clear();
        for (Advancement a : this.progressChanged) {
            if (this.visible.contains(a)) {
                changed.put(a.id, this.progress.get(a));
            }
        }
        this.progressChanged.clear();
        if (this.firstPacket || !changed.isEmpty() || !added.isEmpty() || !removed.isEmpty()) {
            SignNet.sendAdvancements(this.player, this.firstPacket, added, removed, done(changed), true);
        }
        this.firstPacket = false;
    }

    /** The progress to send: each advancement's criteria done, with when (the others are not). */
    private static Map<String, Map<String, Long>> done(Map<String, Progress> changed) {
        Map<String, Map<String, Long>> out = new HashMap<>();
        for (Map.Entry<String, Progress> e : changed.entrySet()) {
            out.put(e.getKey(), new HashMap<>(e.getValue().obtained));
        }
        return out;
    }

    /** The client is to be told everything again (it joined another dimension's world anew: a new connection). */
    void resend() {
        this.firstPacket = true;
        this.visible.clear();
        this.rootsToUpdate.addAll(Advancements.roots());
        this.progressChanged.addAll(this.progress.keySet());
    }

    private void updateTreeVisibility(Advancement root, List<String> added, List<String> removed) {
        Map<Advancement, Boolean> out = new IdentityHashMap<>();
        Deque<Rule> stack = new ArrayDeque<>();
        for (int i = 0; i <= 2; i++) {
            stack.push(Rule.NO_CHANGE);
        }
        evaluateVisibility(root, stack, out);
        for (Map.Entry<Advancement, Boolean> e : out.entrySet()) {
            Advancement a = e.getKey();
            if (e.getValue()) {
                if (this.visible.add(a)) {
                    added.add(a.id);
                    if (this.progress.containsKey(a)) {
                        this.progressChanged.add(a);
                    }
                }
            } else if (this.visible.remove(a)) {
                removed.add(a.id);
            }
        }
    }

    /** AdvancementVisibilityEvaluator's rules. */
    private enum Rule {
        SHOW,
        HIDE,
        NO_CHANGE
    }

    /** Visible if it or a child is done, or a done one is at most two above with no hidden one between. */
    private boolean evaluateVisibility(Advancement node, Deque<Rule> ascendants, Map<Advancement, Boolean> out) {
        boolean selfDone = getOrStartProgress(node).isDone();
        Rule rule = selfDone ? Rule.SHOW : node.display.hidden ? Rule.HIDE : Rule.NO_CHANGE;
        boolean selfOrDescendantDone = selfDone;
        ascendants.push(rule);
        for (Advancement child : node.children) {
            selfOrDescendantDone |= evaluateVisibility(child, ascendants, out);
        }
        boolean shown = selfOrDescendantDone;
        if (!shown) {
            Iterator<Rule> it = ascendants.iterator();
            for (int i = 0; i <= 2 && it.hasNext(); i++) {
                Rule r = it.next();
                if (r == Rule.SHOW) {
                    shown = true;
                    break;
                }
                if (r == Rule.HIDE) {
                    break;
                }
            }
        }
        ascendants.pop();
        out.put(node, shown);
        return selfOrDescendantDone;
    }
}
