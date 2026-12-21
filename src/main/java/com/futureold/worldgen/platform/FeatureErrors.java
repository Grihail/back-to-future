package com.futureold.worldgen.platform;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.worldgen.world.level.levelgen.placement.PlacedFeature;

/** Logs a failed feature or structure once and lets the chunk go on. */
final class FeatureErrors {

    private static final Logger LOG = LogManager.getLogger("futureold-worldgen");
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    private FeatureErrors() {}

    static void report(PlacedFeature feature, RuntimeException e) {
        report("feature", String.valueOf(feature.feature().unwrapKey().map(Object::toString).orElse(feature.toString())), e);
    }

    static void report(String what, String name, RuntimeException e) {
        if (SEEN.add(name)) {
            LOG.warn("26.3 {} {} failed, skipped: {}", what, name, e.toString(), e);
            if (Boolean.getBoolean("futureold.worldgen.check")) {
                System.err.println(what + " " + name + " failed: " + e);
            }
        }
    }
}
