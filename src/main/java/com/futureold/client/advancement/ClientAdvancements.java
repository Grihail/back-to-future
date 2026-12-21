package com.futureold.client.advancement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.futureold.advancement.Advancement;
import com.futureold.advancement.Advancements;
import com.futureold.advancement.Progress;
import com.futureold.network.SignNet;

/** Advancements the server lets the player see, their progress, and toasts for newly done ones. */
public final class ClientAdvancements {

    /** ClientAdvancements.Listener. */
    interface Listener {

        void onAdvancementsUpdated();

        void onSelectedTabChanged(Advancement root);

        void onAdvancementsCleared();
    }

    private static final Set<String> VISIBLE = new HashSet<>();
    private static final Map<Advancement, Progress> PROGRESS = new HashMap<>();
    private static Listener listener;
    private static Advancement selectedTab;

    private ClientAdvancements() {}

    public static void update(SignNet.AdvancementsMsg m) {
        if (m.reset) {
            VISIBLE.clear();
            PROGRESS.clear();
            if (listener != null) {
                listener.onAdvancementsCleared();
            }
        }
        VISIBLE.removeAll(m.removed);
        VISIBLE.addAll(m.added);
        for (Map.Entry<String, Map<String, Long>> e : m.progress.entrySet()) {
            Advancement a = Advancements.get(e.getKey());
            if (a == null) {
                continue;
            }
            Progress progress = Progress.of(e.getValue(), a.requirements);
            PROGRESS.put(a, progress);
            if (!m.reset && progress.isDone() && m.show && a.display != null && a.display.showToast && inTree(a)) {
                Toasts.add(new Toasts.AdvancementToast(a));
            }
        }
        if (listener != null) {
            listener.onAdvancementsUpdated();
        }
    }

    /** Whether the advancement is in the tree: seen, and its parents too. */
    static boolean inTree(Advancement a) {
        for (; a != null; a = a.parent()) {
            if (!VISIBLE.contains(a.id)) {
                return false;
            }
        }
        return true;
    }

    /** AdvancementTree.roots: in the tabs' order. */
    static List<Advancement> roots() {
        List<Advancement> out = new ArrayList<>();
        for (Advancement a : Advancements.roots()) {
            if (VISIBLE.contains(a.id)) {
                out.add(a);
            }
        }
        return out;
    }

    /** AdvancementTree.tasks: those with a parent in the tree. */
    static List<Advancement> tasks() {
        List<Advancement> out = new ArrayList<>();
        for (Advancement a : Advancements.all()) {
            if (!a.isRoot() && inTree(a)) {
                out.add(a);
            }
        }
        return out;
    }

    static Map<Advancement, Progress> progress() {
        return PROGRESS;
    }

    static void setSelectedTab(Advancement tab) {
        if (selectedTab != tab) {
            selectedTab = tab;
            if (listener != null) {
                listener.onSelectedTabChanged(tab);
            }
        }
    }

    static void setListener(Listener l) {
        listener = l;
        if (l != null) {
            l.onAdvancementsUpdated();
            l.onSelectedTabChanged(selectedTab);
        }
    }

    /** Leaving the server. */
    public static void clear() {
        VISIBLE.clear();
        PROGRESS.clear();
        selectedTab = null;
        Toasts.clear();
    }
}
