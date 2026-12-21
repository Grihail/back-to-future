package com.futureold.entity.ai.brain;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;

/** Living entities around the mob, nearest first; the visible ones are those it can target. */
public final class NearestVisibleLivingEntities {

    private final List<EntityLivingBase> nearbyEntities;
    private final EntityCreature body;
    private final Map<EntityLivingBase, Boolean> cache = new IdentityHashMap<>();

    public NearestVisibleLivingEntities(EntityCreature body, List<EntityLivingBase> livingEntities) {
        this.body = body;
        this.nearbyEntities = livingEntities;
    }

    private boolean lineOfSightTest(EntityLivingBase e) {
        return this.cache.computeIfAbsent(e, t -> Sensor.isEntityTargetable(this.body, t));
    }

    public Optional<EntityLivingBase> findClosest(Predicate<EntityLivingBase> filter) {
        for (EntityLivingBase e : this.nearbyEntities) {
            if (filter.test(e) && lineOfSightTest(e)) {
                return Optional.of(e);
            }
        }
        return Optional.empty();
    }

    /** findAll: the visible ones that match, nearest first. */
    public java.util.List<EntityLivingBase> findAll(Predicate<EntityLivingBase> filter) {
        java.util.List<EntityLivingBase> out = new java.util.ArrayList<>();
        for (EntityLivingBase e : this.nearbyEntities) {
            if (filter.test(e) && lineOfSightTest(e)) {
                out.add(e);
            }
        }
        return out;
    }

    public boolean contains(EntityLivingBase target) {
        return this.nearbyEntities.contains(target) && lineOfSightTest(target);
    }
}
