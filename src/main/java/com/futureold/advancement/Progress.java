package com.futureold.advancement;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** An advancement's progress: when each criterion was done, saved as 26.3 saves it. */
public final class Progress {

    /** 26.3's OBTAINED_TIME_FORMAT. */
    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss Z";

    final Map<String, Long> obtained = new HashMap<>();
    private List<List<String>> requirements = new ArrayList<>();

    /** update: keeps the criteria the requirements name. */
    public void update(List<List<String>> requirements) {
        Set<String> names = new HashSet<>();
        for (List<String> any : requirements) {
            names.addAll(any);
        }
        this.obtained.keySet()
            .retainAll(names);
        this.requirements = requirements;
    }

    public boolean isCriterionDone(String name) {
        return this.obtained.containsKey(name);
    }

    public Long obtainedAt(String name) {
        return this.obtained.get(name);
    }

    /** AdvancementRequirements.test: every list has a criterion done (no requirements: never). */
    public boolean isDone() {
        if (this.requirements.isEmpty()) {
            return false;
        }
        for (List<String> any : this.requirements) {
            if (!anyDone(any)) {
                return false;
            }
        }
        return true;
    }

    private boolean anyDone(List<String> any) {
        for (String n : any) {
            if (isCriterionDone(n)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasProgress() {
        return !this.obtained.isEmpty();
    }

    boolean grant(String name) {
        if (!this.requirementNames()
            .contains(name) || isCriterionDone(name)) {
            return false;
        }
        this.obtained.put(name, System.currentTimeMillis());
        return true;
    }

    boolean revoke(String name) {
        return this.obtained.remove(name) != null;
    }

    private Set<String> requirementNames() {
        Set<String> names = new HashSet<>();
        for (List<String> any : this.requirements) {
            names.addAll(any);
        }
        return names;
    }

    public List<String> remainingCriteria() {
        List<String> out = new ArrayList<>();
        for (String n : requirementNames()) {
            if (!isCriterionDone(n)) {
                out.add(n);
            }
        }
        return out;
    }

    public List<String> completedCriteria() {
        return new ArrayList<>(this.obtained.keySet());
    }

    public int requirementCount() {
        return this.requirements.size();
    }

    public int completedRequirements() {
        int n = 0;
        for (List<String> any : this.requirements) {
            if (anyDone(any)) {
                n++;
            }
        }
        return n;
    }

    /** getPercent. */
    public float percent() {
        return this.requirements.isEmpty() ? 0.0F : (float) completedRequirements() / this.requirements.size();
    }

    // ------------------------------------------------------------------ saved

    JsonObject toJson() {
        JsonObject criteria = new JsonObject();
        SimpleDateFormat f = new SimpleDateFormat(DATE_FORMAT, Locale.ROOT);
        for (Map.Entry<String, Long> e : this.obtained.entrySet()) {
            criteria.addProperty(e.getKey(), f.format(new Date(e.getValue())));
        }
        JsonObject o = new JsonObject();
        o.add("criteria", criteria);
        o.addProperty("done", isDone());
        return o;
    }

    /** A progress from the criteria done and when (the server's, sent to the client). */
    public static Progress of(Map<String, Long> obtained, List<List<String>> requirements) {
        Progress p = new Progress();
        p.obtained.putAll(obtained);
        p.update(requirements);
        return p;
    }

    static Progress fromJson(JsonObject o) {
        Progress p = new Progress();
        if (o.has("criteria")) {
            SimpleDateFormat f = new SimpleDateFormat(DATE_FORMAT, Locale.ROOT);
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("criteria")
                .entrySet()) {
                long at;
                try {
                    at = f.parse(
                        e.getValue()
                            .getAsString())
                        .getTime();
                } catch (ParseException ex) {
                    at = System.currentTimeMillis();
                }
                p.obtained.put(e.getKey(), at);
            }
        }
        return p;
    }
}
