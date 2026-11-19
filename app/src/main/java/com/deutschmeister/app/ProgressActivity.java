
package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class ProgressActivity extends Activity {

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

    private LinearLayout container;
    private AdaptiveEngine engine;
    private JSONArray units;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        engine = new AdaptiveEngine(this);

        createScreen();

        try {
            loadLibrary();
            showProgress();
        } catch (Exception e) {
            addText(
                    "Die Lernstatistik konnte nicht geladen werden.",
                    18,
                    Color.RED,
                    true
            );
        }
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

    private void loadLibrary() throws Exception {

        try (InputStream input =
                     getAssets().open("library_b2.json");
             ByteArrayOutputStream output =
                     new ByteArrayOutputStream()) {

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

            units = root.getJSONArray("units");
        }
    }

    private void showProgress() {

        addBackButton();

        addText(
                "DEUTSCHMEISTER",
                28,
                GOLD,
                true
        ).setGravity(Gravity.CENTER);

        addText(
                "📊 Mein Lernfortschritt",
                23,
                Color.WHITE,
                true
        );

        int total = units.length();
        int learned = engine.countLearned(units);
        int mastered = engine.countMastered(units);
        int due = engine.countDue(units);

        int correct = 0;
        int incorrect = 0;

        for (int i = 0; i < total; i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            String id = unit.optString("id");

            int successes = engine.getSuccesses(id);
            int attempts = engine.getAttempts(id);

            correct += successes;
            incorrect += Math.max(
                    0,
                    attempts - successes
            );
        }

        addStatCard(
                "Gelernte Strukturen",
                learned + " / " + total,
                GOLD
        );

        addStatCard(
                "Gut eingeübte Strukturen",
                mastered + " / " + total,
                GREEN
        );

        addStatCard(
                "Fällige Wiederholungen",
                String.valueOf(due),
                GOLD
        );

        addStatCard(
                "Richtige Antworten",
                String.valueOf(correct),
                GREEN
        );

        addStatCard(
                "Nicht passende Antworten",
                String.valueOf(incorrect),
                GOLD
        );

        addText(
                "FORTSCHRITT NACH KATEGORIEN",
                17,
                GOLD,
                true
        );

        addCategory(
                "Forumsbeitrag",
                "forumsbeitrag"
        );

        addCategory(
                "E-Mail / Beschwerde",
                "email_beschwerde"
        );

        addCategory(
                "Sprachbausteine",
                "sprachbausteine"
        );

        addCategory(
                "Berufliche Situationen",
                "business_situation"
        );

        addText(
                "Die Statistik basiert aktuell auf dem "
                + "Vergleich mit Musterlösungen. "
                + "Später werden auch alternative "
                + "Formulierungen und verschiedene "
                + "Kontexte berücksichtigt.",
                14,
                MUTED,
                false
        );
    }

    private void addStatCard(
            String label,
            String value,
            int valueColor) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(22, 16, 22, 16);
        card.setBackgroundColor(CARD);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.setMargins(0, 8, 0, 8);

        container.addView(card, params);

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextSize(15);
        title.setTextColor(MUTED);

        card.addView(title);

        TextView number = new TextView(this);
        number.setText(value);
        number.setTextSize(29);
        number.setTextColor(valueColor);
        number.setTypeface(null, Typeface.BOLD);

        card.addView(number);
    }

    private void addCategory(
            String title,
            String category) {

        int total = 0;
        int learned = 0;
        int mastered = 0;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            if (!category.equals(
                    unit.optString("category"))) {
                continue;
            }

            total++;

            String id = unit.optString("id");

            if (!engine.isNew(id)) {
                learned++;
            }

            if (engine.getStreak(id) >= 4) {
                mastered++;
            }
        }

        addStatCard(
                title,
                learned + " / " + total
                + " gelernt\n"
                + mastered + " gut eingeübt",
                GOLD
        );
    }

    private void addBackButton() {

        Button back = new Button(this);

        back.setText("← Zurück");
        back.setTextSize(16);
        back.setAllCaps(false);
        back.setTextColor(Color.WHITE);

        back.setBackgroundTintList(
                ColorStateList.valueOf(CARD)
        );

        container.addView(back);

        back.setOnClickListener(v -> finish());
    }
}
