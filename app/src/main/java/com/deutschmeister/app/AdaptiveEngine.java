
package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class AdaptiveEngine {

    private final SharedPreferences memory;

    private static final long MINUTE = 60 * 1000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;

    public AdaptiveEngine(Context context) {
        memory = context.getSharedPreferences(
                "adaptive_memory_v1",
                Context.MODE_PRIVATE
        );
    }

    public void recordAnswer(
            String unitId,
            boolean correct) {

        int attempts = memory.getInt(
                unitId + "_attempts", 0
        );

        int successes = memory.getInt(
                unitId + "_successes", 0
        );

        int streak = memory.getInt(
                unitId + "_streak", 0
        );

        attempts++;

        if (correct) {
            successes++;
            streak++;
        } else {
            streak = 0;
        }

        long interval;

        if (!correct) {
            interval = 5 * MINUTE;
        } else if (streak == 1) {
            interval = 4 * HOUR;
        } else if (streak == 2) {
            interval = DAY;
        } else if (streak == 3) {
            interval = 3 * DAY;
        } else if (streak == 4) {
            interval = 7 * DAY;
        } else {
            interval = 14 * DAY;
        }

        long nextReview =
                System.currentTimeMillis() + interval;

        memory.edit()
                .putInt(unitId + "_attempts", attempts)
                .putInt(unitId + "_successes", successes)
                .putInt(unitId + "_streak", streak)
                .putLong(unitId + "_next", nextReview)
                .apply();
    }

    public boolean isDue(String unitId) {

        long next = memory.getLong(
                unitId + "_next", 0
        );

        return next > 0 &&
                System.currentTimeMillis() >= next;
    }

    public boolean isNew(String unitId) {

        return memory.getInt(
                unitId + "_attempts", 0
        ) == 0;
    }

    public int getAttempts(String unitId) {

        return memory.getInt(
                unitId + "_attempts", 0
        );
    }

    public int getSuccesses(String unitId) {

        return memory.getInt(
                unitId + "_successes", 0
        );
    }

    public int getStreak(String unitId) {

        return memory.getInt(
                unitId + "_streak", 0
        );
    }

    public int getAccuracy(String unitId) {

        int attempts = getAttempts(unitId);

        if (attempts == 0) {
            return 0;
        }

        return Math.round(
                getSuccesses(unitId) * 100f / attempts
        );
    }

    public int countDue(JSONArray units) {

        int count = 0;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit != null &&
                    isDue(unit.optString("id"))) {
                count++;
            }
        }

        return count;
    }

    public int countLearned(JSONArray units) {

        int count = 0;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit != null &&
                    !isNew(unit.optString("id"))) {
                count++;
            }
        }

        return count;
    }

    public int countMastered(JSONArray units) {

        int count = 0;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            String id = unit.optString("id");

            if (getStreak(id) >= 4) {
                count++;
            }
        }

        return count;
    }

    public int findDueUnit(JSONArray units) {

        int selectedIndex = -1;
        long earliestReview = Long.MAX_VALUE;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            String id = unit.optString("id");

            if (!isDue(id)) {
                continue;
            }

            long reviewTime = memory.getLong(
                    id + "_next", 0
            );

            if (reviewTime < earliestReview) {
                earliestReview = reviewTime;
                selectedIndex = i;
            }
        }

        return selectedIndex;
    }

    public int findNewUnit(JSONArray units) {

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit != null &&
                    isNew(unit.optString("id"))) {
                return i;
            }
        }

        return -1;
    }
}
