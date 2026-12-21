package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import com.futureold.FutureOld;
import com.futureold.content.Refs;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** A charged creeper's explosion makes certain mobs drop their head, once per creeper. */
public final class ChargedCreeperHeads {

    /** The creeper's droppedSkulls (it dies in its explosion: no need to save it). */
    private static final String DROPPED_SKULLS = "futureold:droppedSkulls";

    private static Map<String, String> data;

    private static Map<String, String> data() {
        if (data == null) {
            try (InputStream in = ChargedCreeperHeads.class
                .getResourceAsStream("/assets/futureold/charged_creeper.json")) {
                data = new com.google.gson.Gson().fromJson(
                    new InputStreamReader(in, "UTF-8"),
                    new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("charged_creeper.json", e);
                data = Collections.emptyMap();
            }
        }
        return data;
    }

    /** The mob's 26.3 entity type, as the root table's conditions name it, or null. */
    private static String type(EntityLivingBase e) {
        if (e instanceof EntityPiglin) {
            return "piglin";
        }
        if (e.getClass() == EntityCreeper.class) {
            return "creeper";
        }
        if (e.getClass() == EntitySkeleton.class) {
            return ((EntitySkeleton) e).getSkeletonType() == 1 ? "wither_skeleton" : "skeleton";
        }
        if (e.getClass() == EntityZombie.class && !((EntityZombie) e).isVillager()) {
            return "zombie";
        }
        return null;
    }

    /** The head a charged creeper's kill of this mob drops, or null. */
    public static ItemStack head(EntityLivingBase e) {
        String type = type(e);
        String ref = type == null ? null : data().get(type);
        return ref == null ? null : Refs.stack(ref, 1);
    }

    @SubscribeEvent
    public void onDrops(LivingDropsEvent event) {
        EntityLivingBase e = event.entityLiving;
        Entity killer = event.source.getEntity();
        if (e.worldObj.isRemote || !(killer instanceof EntityCreeper) || !((EntityCreeper) killer).getPowered()
            || killer.getEntityData()
                .getBoolean(DROPPED_SKULLS)
            || !e.worldObj.getGameRules()
                .getGameRuleBooleanValue("doMobLoot")) {
            return;
        }
        ItemStack head = head(e);
        if (head != null) {
            killer.getEntityData()
                .setBoolean(DROPPED_SKULLS, true);
            EntityItem item = new EntityItem(e.worldObj, e.posX, e.posY, e.posZ, head);
            item.delayBeforeCanPickup = 10;
            event.drops.add(item);
        }
    }
}
