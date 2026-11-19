
package com.deutschmeister.app;

import android.content.Context;
import android.database.Cursor;

import org.json.JSONArray;
import org.json.JSONObject;

public class PersonalExerciseRepository {

    private final Context context;

    public PersonalExerciseRepository(Context context) {
        this.context = context;
    }

    public JSONArray loadPersonalUnits() {

        JSONArray units = new JSONArray();

        try (
            PersonalLibraryDatabase database =
                    new PersonalLibraryDatabase(context);

            Cursor cursor =
                    database.getAllMaterials()
        ) {

            int idColumn =
                    cursor.getColumnIndexOrThrow("id");

            int contentColumn =
                    cursor.getColumnIndexOrThrow("content");

            int typeColumn =
                    cursor.getColumnIndexOrThrow(
                            "material_type"
                    );

            while (cursor.moveToNext()) {

                long id = cursor.getLong(idColumn);

                String content =
                        cursor.getString(contentColumn);

                String type =
                        cursor.getString(typeColumn);

                if (content == null
                        || content.trim().isEmpty()) {
                    continue;
                }

                JSONObject unit = new JSONObject();

                // Identificator permanent.
                // Nu depinde de pozitia in lista.

                unit.put(
                        "id",
                        "PERSONAL_" + id
                );

                unit.put(
                        "category",
                        "personal"
                );

                unit.put(
                        "materialType",
                        type
                );

                unit.put(
                        "title",
                        "Eigene Lernsammlung"
                );

                unit.put(
                        "structure",
                        content
                );

                unit.put(
                        "example",
                        content
                );

                unit.put(
                        "skill",
                        "personal_practice"
                );

                unit.put(
                        "source",
                        "personal"
                );

                units.put(unit);
            }

        } catch (Exception e) {

            android.util.Log.e(
                    "DeutschMeister",
                    "Fehler beim Laden persönlicher Übungen",
                    e
            );
        }

        return units;
    }

    public JSONArray combineLibraries(
            JSONArray officialUnits) {

        JSONArray combined = new JSONArray();

        if (officialUnits != null) {

            for (int i = 0;
                 i < officialUnits.length();
                 i++) {

                JSONObject unit =
                        officialUnits.optJSONObject(i);

                if (unit != null) {
                    combined.put(unit);
                }
            }
        }

        JSONArray personalUnits =
                loadPersonalUnits();

        for (int i = 0;
             i < personalUnits.length();
             i++) {

            JSONObject unit =
                    personalUnits.optJSONObject(i);

            if (unit != null) {
                combined.put(unit);
            }
        }

        return combined;
    }
}
