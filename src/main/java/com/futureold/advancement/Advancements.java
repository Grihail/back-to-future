package com.futureold.advancement;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.futureold.FutureOld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 26.3's advancement tree, loaded from advancements.json and laid out once, same on both sides. */
public final class Advancements {

    private static Map<String, Advancement> byId;
    private static List<Advancement> roots;
    /** 1.7.10's biome ids as 26.3's biomes (advancement/Biomes26). */
    static Map<Integer, String> biomes;

    private Advancements() {}

    private static synchronized void load() {
        if (byId != null) {
            return;
        }
        Map<String, Advancement> all = new LinkedHashMap<>();
        List<Advancement> rootList = new ArrayList<>();
        Map<Integer, String> biomeIds = new HashMap<>();
        try (InputStream in = Advancements.class.getResourceAsStream("/assets/futureold/advancements.json")) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, "UTF-8"))
                .getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("biomes")
                .entrySet()) {
                biomeIds.put(
                    Integer.parseInt(e.getKey()),
                    e.getValue()
                        .getAsString());
            }
            for (JsonElement el : root.getAsJsonArray("advancements")) {
                JsonObject o = el.getAsJsonObject();
                int xp = o.has("rewards") ? o.getAsJsonObject("rewards")
                    .get("experience")
                    .getAsInt() : 0;
                Advancement a = new Advancement(
                    o.get("id")
                        .getAsString(),
                    o.has("parent") ? o.get("parent")
                        .getAsString() : null,
                    new Advancement.Display(o.getAsJsonObject("display")),
                    xp);
                for (Map.Entry<String, JsonElement> c : o.getAsJsonObject("criteria")
                    .entrySet()) {
                    JsonObject co = c.getValue()
                        .getAsJsonObject();
                    a.criteria.put(
                        c.getKey(),
                        new Advancement.Criterion(
                            co.get("trigger")
                                .getAsString(),
                            co.getAsJsonObject("conditions")));
                }
                for (JsonElement r : o.getAsJsonArray("requirements")) {
                    List<String> any = new ArrayList<>();
                    for (JsonElement n : (JsonArray) r) {
                        any.add(n.getAsString());
                    }
                    a.requirements.add(any);
                }
                all.put(a.id, a);
            }
        } catch (Exception ex) {
            FutureOld.LOGGER.error("advancements.json", ex);
        }
        // AdvancementTree.addAll: each under its parent (they come sorted by id; a child is added in that order)
        for (Advancement a : all.values()) {
            if (a.parentId == null) {
                rootList.add(a);
            } else {
                Advancement p = all.get(a.parentId);
                if (p == null) {
                    FutureOld.LOGGER.error("Advancement {} has no parent {}", a.id, a.parentId);
                    continue;
                }
                a.parent = p;
                p.children.add(a);
            }
        }
        for (Advancement r : rootList) {
            TreeNodePosition.run(r);
        }
        biomes = biomeIds;
        roots = rootList;
        byId = all;
    }

    public static Advancement get(String id) {
        load();
        Advancement a = byId.get(id);
        return a != null || id.indexOf(':') >= 0 ? a : byId.get("minecraft:" + id);
    }

    public static Collection<Advancement> all() {
        load();
        return Collections.unmodifiableCollection(byId.values());
    }

    /** The tabs' roots: story, nether, end, adventure, husbandry (26.3's order of their tabs). */
    public static List<Advancement> roots() {
        load();
        List<Advancement> out = new ArrayList<>(roots);
        out.sort((a, b) -> Integer.compare(tabOrder(a), tabOrder(b)));
        return out;
    }

    private static int tabOrder(Advancement root) {
        String[] order = { "minecraft:story/root", "minecraft:nether/root", "minecraft:end/root",
            "minecraft:adventure/root", "minecraft:husbandry/root" };
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(root.id)) {
                return i;
            }
        }
        return order.length;
    }

    /** 26.3's TreeNodePosition (Walker's tree layout): a node's column is its depth, rows keep subtrees apart. */
    static final class TreeNodePosition {

        private final Advancement node;
        private final TreeNodePosition parent;
        private final TreeNodePosition previousSibling;
        private final int childIndex;
        private final List<TreeNodePosition> children = new ArrayList<>();
        private TreeNodePosition ancestor;
        private TreeNodePosition thread;
        private int x;
        private float y;
        private float mod;
        private float change;
        private float shift;

        TreeNodePosition(Advancement node, TreeNodePosition parent, TreeNodePosition previousSibling, int childIndex,
            int depth) {
            this.node = node;
            this.parent = parent;
            this.previousSibling = previousSibling;
            this.childIndex = childIndex;
            this.ancestor = this;
            this.x = depth;
            this.y = -1.0F;
            TreeNodePosition previous = null;
            for (Advancement child : node.children) {
                previous = new TreeNodePosition(child, this, previous, this.children.size() + 1, this.x + 1);
                this.children.add(previous);
            }
        }

        private void firstWalk() {
            if (this.children.isEmpty()) {
                this.y = this.previousSibling != null ? this.previousSibling.y + 1.0F : 0.0F;
            } else {
                TreeNodePosition defaultAncestor = null;
                for (TreeNodePosition child : this.children) {
                    child.firstWalk();
                    defaultAncestor = child.apportion(defaultAncestor == null ? child : defaultAncestor);
                }
                this.executeShifts();
                float midpoint = (this.children.get(0).y + this.children.get(this.children.size() - 1).y) / 2.0F;
                if (this.previousSibling != null) {
                    this.y = this.previousSibling.y + 1.0F;
                    this.mod = this.y - midpoint;
                } else {
                    this.y = midpoint;
                }
            }
        }

        private float secondWalk(float modSum, int depth, float min) {
            this.y += modSum;
            this.x = depth;
            if (this.y < min) {
                min = this.y;
            }
            for (TreeNodePosition child : this.children) {
                min = child.secondWalk(modSum + this.mod, depth + 1, min);
            }
            return min;
        }

        private void thirdWalk(float offset) {
            this.y += offset;
            for (TreeNodePosition child : this.children) {
                child.thirdWalk(offset);
            }
        }

        private void executeShifts() {
            float shiftSum = 0.0F;
            float changeSum = 0.0F;
            for (int i = this.children.size() - 1; i >= 0; i--) {
                TreeNodePosition child = this.children.get(i);
                child.y += shiftSum;
                child.mod += shiftSum;
                changeSum += child.change;
                shiftSum += child.shift + changeSum;
            }
        }

        private TreeNodePosition previousOrThread() {
            if (this.thread != null) {
                return this.thread;
            }
            return !this.children.isEmpty() ? this.children.get(0) : null;
        }

        private TreeNodePosition nextOrThread() {
            if (this.thread != null) {
                return this.thread;
            }
            return !this.children.isEmpty() ? this.children.get(this.children.size() - 1) : null;
        }

        private TreeNodePosition apportion(TreeNodePosition defaultAncestor) {
            if (this.previousSibling == null) {
                return defaultAncestor;
            }
            TreeNodePosition vir = this;
            TreeNodePosition vor = this;
            TreeNodePosition vil = this.previousSibling;
            TreeNodePosition vol = this.parent.children.get(0);
            float sir = this.mod;
            float sor = this.mod;
            float sil = vil.mod;
            float sol = vol.mod;
            while (vil.nextOrThread() != null && vir.previousOrThread() != null) {
                vil = vil.nextOrThread();
                vir = vir.previousOrThread();
                vol = vol.previousOrThread();
                vor = vor.nextOrThread();
                vor.ancestor = this;
                float s = vil.y + sil - (vir.y + sir) + 1.0F;
                if (s > 0.0F) {
                    vil.getAncestor(this, defaultAncestor)
                        .moveSubtree(this, s);
                    sir += s;
                    sor += s;
                }
                sil += vil.mod;
                sir += vir.mod;
                sol += vol.mod;
                sor += vor.mod;
            }
            if (vil.nextOrThread() != null && vor.nextOrThread() == null) {
                vor.thread = vil.nextOrThread();
                vor.mod += sil - sor;
            } else {
                if (vir.previousOrThread() != null && vol.previousOrThread() == null) {
                    vol.thread = vir.previousOrThread();
                    vol.mod += sir - sol;
                }
                defaultAncestor = this;
            }
            return defaultAncestor;
        }

        private void moveSubtree(TreeNodePosition right, float s) {
            float subtrees = right.childIndex - this.childIndex;
            if (subtrees != 0.0F) {
                right.change -= s / subtrees;
                this.change += s / subtrees;
            }
            right.shift += s;
            right.y += s;
            right.mod += s;
        }

        private TreeNodePosition getAncestor(TreeNodePosition other, TreeNodePosition defaultAncestor) {
            return this.ancestor != null && other.parent.children.contains(this.ancestor) ? this.ancestor
                : defaultAncestor;
        }

        private void finalizePosition() {
            this.node.x = this.x;
            this.node.y = this.y;
            for (TreeNodePosition child : this.children) {
                child.finalizePosition();
            }
        }

        static void run(Advancement root) {
            TreeNodePosition r = new TreeNodePosition(root, null, null, 1, 0);
            r.firstWalk();
            float min = r.secondWalk(0.0F, 0, r.y);
            if (min < 0.0F) {
                r.thirdWalk(-min);
            }
            r.finalizePosition();
        }
    }
}
