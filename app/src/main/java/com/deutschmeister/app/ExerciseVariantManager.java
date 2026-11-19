
package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class ExerciseVariantManager {

    private final Context context;
    private final SharedPreferences memory;

    private JSONArray variants;

    public ExerciseVariantManager(Context context) {

        this.context = context;

        memory = context.getSharedPreferences(
                "exercise_variants_progress",
                Context.MODE_PRIVATE
        );

        loadVariants();
    }

    private void loadVariants() {

        try (
            InputStream input = context.getAssets().open(
                    "exercise_variants_b2.json"
            );

            ByteArrayOutputStream output =
                    new ByteArrayOutputStream()
        ) {

            byte[] buffer = new byte[4096];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            JSONObject root = new JSONObject(
                    new String(
                            output.toByteArray(),
                            StandardCharsets.UTF_8
                    )
            );

            variants = root.getJSONArray("variants");

        } catch (Exception e) {

            variants = new JSONArray();
        }
    }

    public JSONObject getNextVariant(String unitId) {

        if (unitId == null || unitId.isEmpty()) {
            return null;
        }

        for (int i = 0; i < variants.length(); i++) {

            JSONObject group =
                    variants.optJSONObject(i);

            if (group == null) {
                continue;
            }

            if (!unitId.equals(
                    group.optString("unitId"))) {
                continue;
            }

            JSONArray exercises =
                    group.optJSONArray("exercises");

            if (exercises == null ||
                    exercises.length() == 0) {
                return null;
            }

            String key = "variant_index_" + unitId;

            int index = memory.getInt(key, 0);

            int selectedIndex =
                    Math.floorMod(index, exercises.length());

            JSONObject exercise =
                    exercises.optJSONObject(selectedIndex);

            if (exercise == null) {
                return null;
            }

            memory.edit()
                    .putInt(
                            key,
                            (selectedIndex + 1)
                                    % exercises.length()
                    )
                    .apply();

            return exercise;
        }

        return null;
    }

    public int getVariantCount(String unitId) {

        for (int i = 0; i < variants.length(); i++) {

            JSONObject group =
                    variants.optJSONObject(i);

            if (group == null) {
                continue;
            }

            if (unitId.equals(
                    group.optString("unitId"))) {

                JSONArray exercises =
                        group.optJSONArray("exercises");

                return exercises == null
                        ? 0
                        : exercises.length();
            }
        }

        return 0;
    }
}
