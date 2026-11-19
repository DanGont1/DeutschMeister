
package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private LinearLayout container;
    private boolean libraryOpen = false;

    private final int BACKGROUND = Color.rgb(12, 23, 43);
    private final int CARD = Color.rgb(25, 42, 67);
    private final int GOLD = Color.rgb(255, 198, 69);
    private final int WHITE = Color.WHITE;
    private final int MUTED = Color.rgb(184, 197, 215);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showHome();
    }

    private void createScreen() {

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);

        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(24, 40, 24, 40);

        scroll.addView(container);
        setContentView(scroll);
    }

    private TextView addText(
            String text,
            int size,
            int color,
            boolean bold) {

        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(8, 10, 8, 10);

        if (bold) {
            view.setTypeface(null, Typeface.BOLD);
        }

        container.addView(view);
        return view;
    }

    private void addButton(
            String text,
            View.OnClickListener listener) {

        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTextColor(WHITE);
        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(CARD)
        );

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        -1,
                        -2
                );

        params.setMargins(0, 12, 0, 12);

        container.addView(button, params);
        button.setOnClickListener(listener);
    }

    private void showHome() {

        libraryOpen = false;
        createScreen();

        TextView title = addText(
                "DeutschMeister",
                30,
                GOLD,
                true
        );
        title.setGravity(Gravity.CENTER);

        TextView subtitle = addText(
                "A1 – C2 | Dein persönlicher Deutschtrainer",
                15,
                MUTED,
                false
        );
        subtitle.setGravity(Gravity.CENTER);

        addText(
                "DEIN LERNBEREICH",
                16,
                GOLD,
                true
        );

        addButton(
                "📚 Bibliothek B2-Beruf",
                v -> showLibrary()
        );

        addButton(
        "✍️ Training",
        v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    TrainingActivity.class
            );
            startActivity(intent);
        }
);

        
addButton(
        "🔄 Wiederholungen",
        v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    TrainingActivity.class
            );

            intent.putExtra(
                    "review_only",
                    true
            );

            startActivity(intent);
        }
);


        
addButton(
        "📊 Mein Fortschritt",
        v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    ProgressActivity.class
            );
            startActivity(intent);
        }
);

addButton(
        "➕ Eigene Wörter & Sätze",
        v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    PersonalLibraryActivity.class
            );
            startActivity(intent);
        }
);
        

        addText(
                "Lerne intelligent. Wiederhole gezielt. "
                + "Verbessere dein Deutsch jeden Tag.",
                15,
                MUTED,
                false
        );
    }

    private void showComingSoon(String feature) {
        Toast.makeText(
                this,
                feature + " wird vorbereitet.",
                Toast.LENGTH_SHORT
        ).show();
    }

    private String readLibrary() throws Exception {

        InputStream input =
                getAssets().open("library_b2.json");

        try (InputStream stream = input;
             ByteArrayOutputStream output =
                     new ByteArrayOutputStream()) {

            byte[] buffer = new byte[4096];
            int count;

            while ((count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            return new String(
                    output.toByteArray(),
                    StandardCharsets.UTF_8
            );
        }
    }

    private void showLibrary() {

        libraryOpen = true;
        createScreen();

        addButton(
                "← Zurück",
                v -> showHome()
        );

        addText(
                "📚 B2-Beruf Bibliothek",
                25,
                GOLD,
                true
        );

        try {

            JSONObject root =
                    new JSONObject(readLibrary());

            JSONArray units =
                    root.getJSONArray("units");

            addText(
                    "Verfügbare Lerneinheiten: "
                    + units.length(),
                    16,
                    MUTED,
                    false
            );

            for (int i = 0; i < units.length(); i++) {

                JSONObject unit =
                        units.getJSONObject(i);

                addUnitCard(unit);
            }

        } catch (Exception e) {

            addText(
                    "Bibliothek konnte nicht geladen werden.",
                    17,
                    Color.RED,
                    true
            );

            Toast.makeText(
                    this,
                    "Fehler beim Laden der Bibliothek",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void addUnitCard(JSONObject unit) {

        String id = unit.optString("id");
        String title = unit.optString("title");
        String category = unit.optString("category");
        String structure = unit.optString("structure");
        String example = unit.optString("example");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(20, 18, 20, 18);
        card.setBackgroundColor(CARD);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.setMargins(0, 10, 0, 10);

        container.addView(card, params);

        addCardText(
                card,
                id + " • " + category,
                13,
                GOLD,
                false
        );

        addCardText(
                card,
                title,
                20,
                WHITE,
                true
        );

        addCardText(
                card,
                "Redemittel / Struktur:",
                13,
                MUTED,
                false
        );

        addCardText(
                card,
                structure,
                17,
                WHITE,
                true
        );

        addCardText(
                card,
                "Beispiel:",
                13,
                MUTED,
                false
        );

        addCardText(
                card,
                example,
                16,
                WHITE,
                false
        );
    }

    private void addCardText(
            LinearLayout card,
            String text,
            int size,
            int color,
            boolean bold) {

        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, 5, 0, 5);

        if (bold) {
            view.setTypeface(null, Typeface.BOLD);
        }

        card.addView(view);
    }

    @Override
    public void onBackPressed() {

        if (libraryOpen) {
            showHome();
        } else {
            super.onBackPressed();
        }
    }
}
