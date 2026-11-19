
package com.deutschmeister.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;

public class PersonalLibraryDatabase
        extends SQLiteOpenHelper {

    private static final String DATABASE_NAME =
            "deutschmeister_personal.db";

    private static final int DATABASE_VERSION = 1;

    public static final String TABLE =
            "personal_materials";

    public PersonalLibraryDatabase(Context context) {
        super(
                context,
                DATABASE_NAME,
                null,
                DATABASE_VERSION
        );
    }

    @Override
    public void onCreate(SQLiteDatabase db) {

        db.execSQL(
                "CREATE TABLE " + TABLE + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "content TEXT NOT NULL, " +
                "material_type TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL" +
                ")"
        );

        db.execSQL(
                "CREATE INDEX idx_personal_type " +
                "ON " + TABLE + "(material_type)"
        );
    }

    @Override
    public void onUpgrade(
            SQLiteDatabase db,
            int oldVersion,
            int newVersion) {

        // Viitoarele migrari vor pastra
        // materialele deja introduse.
    }

    private String detectType(String content) {

        String value = content.trim();

        if (value.contains(" ")
                || value.contains("\n")) {

            return "sentence";
        }

        return "word";
    }

    public long addMaterial(String content) {

        if (content == null
                || content.trim().isEmpty()) {

            return -1;
        }

        String value = content.trim();

        SQLiteDatabase db =
                getWritableDatabase();

        long now = System.currentTimeMillis();

        ContentValues values = new ContentValues();

        values.put("content", value);

        values.put(
                "material_type",
                detectType(value)
        );

        values.put("created_at", now);
        values.put("updated_at", now);

        return db.insert(
                TABLE,
                null,
                values
        );
    }

    public Cursor getAllMaterials() {

        return getReadableDatabase().query(
                TABLE,
                null,
                null,
                null,
                null,
                null,
                "created_at DESC, id DESC"
        );
    }

    public Cursor getMaterial(long id) {

        return getReadableDatabase().query(
                TABLE,
                null,
                "id = ?",
                new String[]{
                        String.valueOf(id)
                },
                null,
                null,
                null
        );
    }

    public boolean updateMaterial(
            long id,
            String content) {

        if (content == null
                || content.trim().isEmpty()) {

            return false;
        }

        String value = content.trim();

        ContentValues values = new ContentValues();

        values.put("content", value);

        values.put(
                "material_type",
                detectType(value)
        );

        values.put(
                "updated_at",
                System.currentTimeMillis()
        );

        int updated =
                getWritableDatabase().update(
                        TABLE,
                        values,
                        "id = ?",
                        new String[]{
                                String.valueOf(id)
                        }
                );

        return updated > 0;
    }

    public boolean deleteMaterial(long id) {

        int deleted =
                getWritableDatabase().delete(
                        TABLE,
                        "id = ?",
                        new String[]{
                                String.valueOf(id)
                        }
                );

        return deleted > 0;
    }

    public int countMaterials() {

        try (Cursor cursor =
                     getReadableDatabase().rawQuery(
                             "SELECT COUNT(*) FROM "
                             + TABLE,
                             null
                     )) {

            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }

        return 0;
    }
}
