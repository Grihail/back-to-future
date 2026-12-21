package com.futureold.advancement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.event.HoverEvent;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import com.google.gson.JsonObject;

/** An advancement of 26.3: display, criteria, requirements, rewards and its place in the tree. */
public final class Advancement {

    /** AdvancementType: the frame, the color of its chat name and its description. */
    public enum Frame {

        TASK("task", EnumChatFormatting.GREEN),
        CHALLENGE("challenge", EnumChatFormatting.DARK_PURPLE),
        GOAL("goal", EnumChatFormatting.GREEN);

        public final String name;
        public final EnumChatFormatting color;

        Frame(String name, EnumChatFormatting color) {
            this.name = name;
            this.color = color;
        }

        static Frame of(String name) {
            for (Frame f : values()) {
                if (f.name.equals(name)) {
                    return f;
                }
            }
            return TASK;
        }
    }

    /** DisplayInfo. */
    public static final class Display {

        public final JsonObject iconJson;
        public final String title;
        public final String description;
        public final Frame frame;
        /** The tab's background (a root's): its texture's name in gui/advancements/backgrounds. */
        public final String background;
        public final boolean showToast;
        public final boolean announceToChat;
        public final boolean hidden;
        private ItemStack icon;

        Display(JsonObject o) {
            this.iconJson = o.getAsJsonObject("icon");
            this.title = o.get("title")
                .getAsString();
            this.description = o.get("description")
                .getAsString();
            this.frame = Frame.of(
                o.get("frame")
                    .getAsString());
            this.background = o.has("background") ? o.get("background")
                .getAsString() : null;
            this.showToast = o.get("show_toast")
                .getAsBoolean();
            this.announceToChat = o.get("announce_to_chat")
                .getAsBoolean();
            this.hidden = o.get("hidden")
                .getAsBoolean();
        }

        /** The icon (made when first asked: items are registered by then). */
        public ItemStack icon() {
            if (this.icon == null) {
                this.icon = Icons.make(this.iconJson);
            }
            return this.icon;
        }
    }

    /** A criterion: its trigger and its conditions. */
    public static final class Criterion {

        public final String trigger;
        public final JsonObject conditions;

        Criterion(String trigger, JsonObject conditions) {
            this.trigger = trigger;
            this.conditions = conditions;
        }
    }

    public final String id;
    public final String parentId;
    public final Display display;
    public final Map<String, Criterion> criteria = new LinkedHashMap<>();
    public final List<List<String>> requirements = new ArrayList<>();
    public final int experience;

    Advancement parent;
    final List<Advancement> children = new ArrayList<>();
    float x;
    float y;

    Advancement(String id, String parentId, Display display, int experience) {
        this.id = id;
        this.parentId = parentId;
        this.display = display;
        this.experience = experience;
    }

    public Advancement parent() {
        return this.parent;
    }

    public List<Advancement> children() {
        return Collections.unmodifiableList(this.children);
    }

    public boolean isRoot() {
        return this.parent == null;
    }

    public Advancement root() {
        Advancement a = this;
        while (a.parent != null) {
            a = a.parent;
        }
        return a;
    }

    /** The column and row of its place in the tab (TreeNodePosition). */
    public float x() {
        return this.x;
    }

    public float y() {
        return this.y;
    }

    /** The advancement's title in brackets and its frame's color, with the description on hover. */
    public IChatComponent chatName() {
        IChatComponent title = new ChatComponentTranslation(this.display.title);
        IChatComponent hover = new ChatComponentTranslation(this.display.title)
            .setChatStyle(new ChatStyle().setColor(this.display.frame.color));
        hover.appendText("\n");
        hover.appendSibling(new ChatComponentTranslation(this.display.description));
        IChatComponent name = new ChatComponentText("[");
        name.appendSibling(title);
        name.appendText("]");
        name.setChatStyle(
            new ChatStyle().setColor(this.display.frame.color)
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
        return name;
    }

    @Override
    public String toString() {
        return this.id;
    }
}
