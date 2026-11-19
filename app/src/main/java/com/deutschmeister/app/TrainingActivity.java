
package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class TrainingActivity extends Activity {

    private final int BACKGROUND =
            Color.rgb(12, 23, 43);

    private final int CARD =
            Color.rgb(25, 42, 67);

    private final int GOLD =
            Color.rgb(255, 198, 69);

    private final int MUTED =
            Color.rgb(184, 197, 215);

    private JSONArray units;
    private JSONObject currentUnit;

    private LinearLayout container;
    private EditText answerInput;
    private TextView feedback;

    private Button checkButton;
    private Button nextButton;

    private String expectedAnswer = "";

    private int currentIndex = 0;

    private SharedPreferences progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        progress = getSharedPreferences(
                "deutschmeister_progress",
                MODE_PRIVATE
        );

        try {
            loadLibrary();
            showNextExercise();
        } catch (Exception e) {
            showError("Bibliothek konnte nicht geladen werden.");
        }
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

            String json = new String(
                    output.toByteArray(),
                    StandardCharsets.UTF_8
            );

            JSONObject root = new JSONObject(json);

            units = root.getJSONArray("units");
        }

        if (units.length() == 0) {
            throw new IllegalStateException(
                    "Bibliothek ist leer"
            );
        }

        currentIndex = progress.getInt(
                "training_index",
                0
        ) % units.length();
    }

    private void createScreen() {

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);

        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(24, 32, 24, 32);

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
        text.setPadding(8, 12, 8, 12);

        if (bold) {
            text.setTypeface(
                    null,
                    Typeface.BOLD
            );
        }

        container.addView(text);

        return text;
    }

    private Button addButton(
            String title,
            View.OnClickListener listener) {

        Button button = new Button(this);

        button.setText(title);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);

        button.setBackgroundTintList(
                ColorStateList.valueOf(CARD)
        );

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        -1,
                        -2
                );

        params.setMargins(0, 12, 0, 12);

        container.addView(button, params);

        button.setOnClickListener(listener);

        return button;
    }

    private void showNextExercise() {

        try {

            currentUnit =
                    units.getJSONObject(currentIndex);

            String example =
                    currentUnit.optString("example");

            String[] words =
                    example.trim().split("\\s+");

            if (words.length < 4) {
                throw new IllegalArgumentException(
                        "Beispielsatz zu kurz"
                );
            }

            expectedAnswer =
                    words[0] + " " +
                    words[1] + " " +
                    words[2];

            StringBuilder remaining =
                    new StringBuilder();

            for (int i = 3; i < words.length; i++) {
                if (i > 3) {
                    remaining.append(" ");
                }

                remaining.append(words[i]);
            }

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
                    "B2-BERUF TRAINING",
                    16,
                    MUTED,
                    true
            );

            addText(
                    "Einheit " +
                    (currentIndex + 1) +
                    " von " + units.length(),
                    14,
                    MUTED,
                    false
            );

            addText(
                    currentUnit.optString("title"),
                    22,
                    Color.WHITE,
                    true
            );

            addText(
                    "Ergänzen Sie den Satz:",
                    17,
                    GOLD,
                    true
            );

            addText(
                    "__________ " + remaining,
                    20,
                    Color.WHITE,
                    false
            );

            answerInput = new EditText(this);

            answerInput.setHint(
                    "Schreiben Sie Ihre Antwort ..."
            );

            answerInput.setHintTextColor(MUTED);
            answerInput.setTextColor(Color.WHITE);
            answerInput.setSingleLine(false);
            answerInput.setMinLines(2);

            answerInput.setBackgroundTintList(
                    ColorStateList.valueOf(GOLD)
            );

            container.addView(answerInput);

            feedback = addText(
                    "",
                    17,
                    Color.WHITE,
                    false
            );

            checkButton = addButton(
                    "Antwort überprüfen",
                    v -> checkAnswer()
            );

            nextButton = addButton(
                    "Nächste Aufgabe →",
                    v -> nextExercise()
            );

            nextButton.setVisibility(View.GONE);

        } catch (Exception e) {

            showError(
                    "Fehler beim Laden der Aufgabe."
            );
        }
    }

    private String normalize(String text) {

        return text
                .toLowerCase(Locale.GERMAN)
                .replaceAll("\\s+", " ")
                .trim()
                .replaceAll("[.!?,;:]+$", "")
                .trim();
    }

    private void checkAnswer() {

        String userAnswer =
                answerInput.getText().toString().trim();

        if (userAnswer.isEmpty()) {

            feedback.setText(
                    "Bitte schreiben Sie zuerst eine Antwort."
            );

            feedback.setTextColor(GOLD);

            return;
        }

        boolean exactMatch =
                normalize(userAnswer).equals(
                        normalize(expectedAnswer)
                );

        String unitId =
                currentUnit.optString("id");

        String key = exactMatch
                ? "correct_" + unitId
                : "incorrect_" + unitId;

        int previous = progress.getInt(key, 0);

        progress.edit()
                .putInt(key, previous + 1)
                .apply();

        if (exactMatch) {

            feedback.setText(
                    "✓ Richtig!\n\n" +
                    "Ihre Antwort entspricht der Musterlösung."
            );

            feedback.setTextColor(
                    Color.rgb(100, 220, 150)
            );

        } else {

            feedback.setText(
                    "Musterlösung:\n" +
                    expectedAnswer +
                    "\n\nIhre Antwort:\n" +
                    userAnswer +
                    "\n\nEine abweichende Formulierung " +
                    "ist nicht automatisch grammatisch falsch."
            );

            feedback.setTextColor(GOLD);
        }

        answerInput.setEnabled(false);
        checkButton.setEnabled(false);

        nextButton.setVisibility(View.VISIBLE);
    }

    private void nextExercise() {

        currentIndex =
                (currentIndex + 1) % units.length();

        progress.edit()
                .putInt(
                        "training_index",
                        currentIndex
                )
                .apply();

        showNextExercise();
    }

    private void showError(String message) {

        createScreen();

        addText(
                message,
                18,
                Color.RED,
                true
        );

        addButton(
                "Zurück",
                v -> finish()
        );
    }
}
