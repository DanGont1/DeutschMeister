
package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class PersonalLibraryActivity extends Activity {

    private static final int BACKGROUND =
            Color.rgb(12, 23, 43);

    private static final int CARD =
            Color.rgb(25, 42, 67);

    private static final int GOLD =
            Color.rgb(255, 198, 69);

    private static final int MUTED =
            Color.rgb(184, 197, 215);

    private static final int GREEN =
            Color.rgb(100, 220, 150);

    private PersonalLibraryDatabase database;

    private LinearLayout container;
    private EditText materialInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        database = new PersonalLibraryDatabase(this);

        showLibrary();
    }

    private void createScreen() {

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);

        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(24, 32, 24, 40);

        scroll.addView(container);
        setContentView(scroll);
    }

    private TextView addText(
            String value,
            int size,
            int color,
            boolean bold) {

        TextView text = new TextView(this);

        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setPadding(8, 10, 8, 10);

        if (bold) {
            text.setTypeface(null, Typeface.BOLD);
        }

        container.addView(text);

        return text;
    }

    private Button addButton(
            String label,
            View.OnClickListener listener) {

        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);

        button.setBackgroundTintList(
                ColorStateList.valueOf(CARD)
        );

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.setMargins(0, 8, 0, 8);

        container.addView(button, params);
        button.setOnClickListener(listener);

        return button;
    }

    private void showLibrary() {

        createScreen();

        addButton(
                "← Zurück",
                v -> finish()
        );

        addText(
                "DEUTSCHMEISTER",
                27,
                GOLD,
                true
        ).setGravity(Gravity.CENTER);

        addText(
                "➕ Eigene Wörter & Sätze",
                22,
                Color.WHITE,
                true
        );

        addText(
                "Speichere Wörter, Ausdrücke "
                + "und ganze Sätze für dein Training.",
                15,
                MUTED,
                false
        );

        materialInput = new EditText(this);

        materialInput.setHint(
                "Wort, Ausdruck oder Satz eingeben ..."
        );

        materialInput.setHintTextColor(MUTED);
        materialInput.setTextColor(Color.WHITE);
        materialInput.setTextSize(17);
        materialInput.setMinLines(3);
        materialInput.setSingleLine(false);
        materialInput.setGravity(Gravity.TOP);

        materialInput.setBackgroundTintList(
                ColorStateList.valueOf(GOLD)
        );

        container.addView(materialInput);

        addButton(
                "💾 Speichern",
                v -> saveMaterial()
        );

        addText(
                "MEINE SAMMLUNG",
                18,
                GOLD,
                true
        );

        int count = database.countMaterials();

        addText(
                count + " gespeicherte Einträge",
                15,
                MUTED,
                false
        );

        showSavedMaterials();
    }

    private void saveMaterial() {

        String content =
                materialInput.getText().toString().trim();

        if (content.isEmpty()) {

            Toast.makeText(
                    this,
                    "Bitte zuerst einen Text eingeben.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        long id = database.addMaterial(content);

        if (id > 0) {

            Toast.makeText(
                    this,
                    "Erfolgreich gespeichert!",
                    Toast.LENGTH_SHORT
            ).show();

            showLibrary();

        } else {

            Toast.makeText(
                    this,
                    "Speichern fehlgeschlagen.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void showSavedMaterials() {

        try (Cursor cursor =
                     database.getAllMaterials()) {

            int idIndex =
                    cursor.getColumnIndexOrThrow("id");

            int contentIndex =
                    cursor.getColumnIndexOrThrow("content");

            while (cursor.moveToNext()) {

                long id = cursor.getLong(idIndex);

                String content =
                        cursor.getString(contentIndex);

                addMaterialCard(id, content);
            }
        }
    }

    private void addMaterialCard(
            long id,
            String content) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(18, 14, 18, 14);
        card.setBackgroundColor(CARD);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.setMargins(0, 8, 0, 8);

        container.addView(card, params);

        TextView text = new TextView(this);

        text.setText(content);
        text.setTextSize(17);
        text.setTextColor(Color.WHITE);
        text.setPadding(0, 6, 0, 12);

        card.addView(text);

        Button deleteButton = new Button(this);

        deleteButton.setText("🗑 Löschen");
        deleteButton.setAllCaps(false);
        deleteButton.setTextColor(Color.WHITE);

        deleteButton.setBackgroundTintList(
                ColorStateList.valueOf(
                        Color.rgb(130, 45, 55)
                )
        );

        card.addView(deleteButton);

        deleteButton.setOnClickListener(
                v -> confirmDelete(id)
        );
    }

    private void confirmDelete(long id) {

        new AlertDialog.Builder(this)
                .setTitle("Eintrag löschen?")
                .setMessage(
                        "Möchtest du diesen Eintrag "
                        + "wirklich löschen?"
                )
                .setPositiveButton(
                        "Löschen",
                        (dialog, which) -> {

                            if (database.deleteMaterial(id)) {

                                Toast.makeText(
                                        this,
                                        "Eintrag gelöscht.",
                                        Toast.LENGTH_SHORT
                                ).show();

                                showLibrary();
                            }
                        }
                )
                .setNegativeButton(
                        "Abbrechen",
                        null
                )
                .show();
    }

    @Override
    protected void onDestroy() {
        if (database != null) {
            database.close();
        }
        super.onDestroy();
    }
}
