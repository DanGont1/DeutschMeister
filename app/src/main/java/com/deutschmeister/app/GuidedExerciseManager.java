
package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class GuidedExerciseManager {

    private static final String TAG =
            "GuidedExerciseManager";

    private final Context context;

    private final SharedPreferences preferences;

    private JSONArray exercises =
            new JSONArray();

    public GuidedExerciseManager(Context context) {

        this.context = context.getApplicationContext();

        preferences = this.context.getSharedPreferences(
                "guided_training_progress",
                Context.MODE_PRIVATE
        );

        loadExercises();
    }

    private void loadExercises() {

        try (
            InputStream input =
                    context.getAssets().open(
                            "guided_exercises_b2.json"
                    );

            ByteArrayOutputStream output =
                    new ByteArrayOutputStream()
        ) {

            byte[] buffer = new byte[4096];
            int count;

            while ((count = input.read(buffer)) != -1) {

                output.write(
                        buffer,
                        0,
                        count
                );
            }

            String jsonText = new String(
                    output.toByteArray(),
                    StandardCharsets.UTF_8
            );

            JSONObject root =
                    new JSONObject(jsonText);

            exercises = root.getJSONArray(
                    "exercises"
            );

        } catch (Exception e) {

            Log.e(
                    TAG,
                    "Fehler beim Laden der Übungen",
                    e
            );

            exercises = new JSONArray();
        }
    }

    public boolean hasGuidedExercise(
            String unitId) {

        return findExercise(unitId) != null;
    }

    private JSONObject findExercise(
            String unitId) {

        if (unitId == null) {
            return null;
        }

        for (int i = 0;
             i < exercises.length();
             i++) {

            JSONObject exercise =
                    exercises.optJSONObject(i);

            if (exercise == null) {
                continue;
            }

            if (unitId.equals(
                    exercise.optString("unitId"))) {

                return exercise;
            }
        }

        return null;
    }

    public JSONObject getNextGuidedExercise(
            String unitId) {

        JSONObject exercise =
                findExercise(unitId);

        if (exercise == null) {
            return null;
        }

        JSONArray situations =
                exercise.optJSONArray("situations");

        if (situations == null
                || situations.length() == 0) {

            return null;
        }

        String key =
                "guided_position_" + unitId;

        int position =
                preferences.getInt(key, 0);

        int index =
                Math.floorMod(
                        position,
                        situations.length()
                );

        JSONObject situation =
                situations.optJSONObject(index);

        if (situation == null) {
            return null;
        }

        preferences.edit()
                .putInt(
                        key,
                        position == Integer.MAX_VALUE
                                ? 0
                                : position + 1
                )
                .apply();

        try {

            JSONObject result = new JSONObject();

            result.put(
                    "id",
                    situation.optString("id")
            );

            result.put(
                    "unitId",
                    unitId
            );

            result.put(
                    "title",
                    exercise.optString("title")
            );

            result.put(
                    "structure",
                    exercise.optString("structure")
            );

            result.put(
                    "explanation",
                    exercise.optString("explanation")
            );

            result.put(
                    "grammarTip",
                    exercise.optString("grammarTip")
            );

            result.put(
                    "context",
                    situation.optString("context")
            );

            result.put(
                    "wordHelp",
                    situation.optJSONArray("wordHelp")
            );

            result.put(
                    "modelAnswer",
                    situation.optString("modelAnswer")
            );

            return result;

        } catch (Exception e) {

            Log.e(
                    TAG,
                    "Fehler beim Vorbereiten der Übung",
                    e
            );

            return null;
        }
    }

    public int getExerciseCount() {

        return exercises.length();
    }
}
