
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
import android.text.SpannableStringBuilder;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.widget.Toast;
import java.util.ArrayList;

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

    private final int GREEN =
            Color.rgb(100, 220, 150);

    private JSONArray units;
    private JSONObject currentUnit;

    private LinearLayout container;
    private EditText answerInput;
    private TextView feedback;

    private Button checkButton;
    private Button nextButton;

    private String expectedAnswer = "";

    private int currentIndex = -1;
    
private boolean reviewOnly = false;

    private AdaptiveEngine adaptiveEngine;
    
private ExerciseVariantManager variantManager;

    private SharedPreferences progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        adaptiveEngine = new AdaptiveEngine(this);
        
variantManager = new ExerciseVariantManager(this);

reviewOnly = getIntent().getBooleanExtra(
        "review_only",
        false
);

        progress = getSharedPreferences(
                "deutschmeister_progress",
                MODE_PRIVATE
        );

        try {
            loadLibrary();
            selectNextExercise();
        } catch (Exception e) {
            showError(
                    "Bibliothek konnte nicht geladen werden."
            );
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

    
private void selectNextExercise() {

    int dueIndex =
            adaptiveEngine.findDueUnit(units);

    int newIndex =
            adaptiveEngine.findNewUnit(units);

    if (reviewOnly) {

        currentIndex = dueIndex;

    } else {

        int step = progress.getInt(
                "adaptive_selection_step",
                0
        );

        if (step % 3 == 2 && dueIndex >= 0) {

            currentIndex = dueIndex;

        } else if (newIndex >= 0) {

            currentIndex = newIndex;

        } else {

            currentIndex = dueIndex;
        }

        if (currentIndex >= 0) {

            progress.edit()
                    .putInt(
                            "adaptive_selection_step",
                            step + 1
                    )
                    .apply();
        }
    }

    if (currentIndex < 0) {

        showSessionComplete();
        return;
    }

    showExercise();
}


    private void showExercise() {

        try {

            currentUnit =
                    units.getJSONObject(currentIndex);

            
String unitId =
        currentUnit.optString("id");

JSONObject variant =
        variantManager.getNextVariant(unitId);

String exerciseSentence;
String exercisePrompt;
String exerciseContext;

if (variant != null) {

    exerciseSentence =
            variant.optString("sentence");

    expectedAnswer =
            variant.optString("answer");

    exercisePrompt =
            variant.optString(
                    "prompt",
                    "Ergänzen Sie den Satz:"
            );

    exerciseContext =
            variant.optString("context");

} else {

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

    exerciseSentence =
            "__________ " + remaining;

    exercisePrompt =
            "Ergänzen Sie den Satz:";

    exerciseContext = "";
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
                    "ADAPTIVES B2-BERUF TRAINING",
                    16,
                    MUTED,
                    true
            );


            boolean due =
                    adaptiveEngine.isDue(unitId);

            addText(
                    due
                            ? "🔄 Wiederholung"
                            : "✨ Neue Lerneinheit",
                    16,
                    GOLD,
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

            
if (!exerciseContext.isEmpty()) {
    addText(
            "Situation: " + exerciseContext,
            15,
            MUTED,
            false
    );
}

addText(
        exercisePrompt,
        17,
        GOLD,
        true
);

addText(
        exerciseSentence,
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
             
addButton(
        "🎤 Antwort sprechen",
        v -> startVoiceRecognition()
);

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
                    v -> selectNextExercise()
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

        adaptiveEngine.recordAnswer(
                unitId,
                exactMatch
        );

        
AnswerAnalyzer.Result analysis =
        AnswerAnalyzer.analyze(
                userAnswer,
                expectedAnswer
        );

feedback.setText("");

addText(
        "DEINE ANTWORT:",
        15,
        MUTED,
        true
);

TextView actualView = addText(
        "",
        20,
        Color.WHITE,
        true
);

actualView.setText(
        ColorFeedback.colorActual(
                expectedAnswer,
                userAnswer
        )
);

addText(
        "MUSTERLÖSUNG:",
        15,
        MUTED,
        true
);

TextView expectedView = addText(
        "",
        20,
        Color.WHITE,
        true
);

expectedView.setText(
        ColorFeedback.colorExpected(
                expectedAnswer,
                userAnswer
        )
);

if (analysis.exactMatch) {

    feedback.setText(
            "✓ Richtig! Sehr gut gemacht."
    );

    feedback.setTextColor(GREEN);

} else {

    feedback.setText(
            "🔎 Unterschied zur Musterlösung\n\n"
            + analysis.feedback
    );

    feedback.setTextColor(GOLD);
}

        checkButton.setEnabled(false);

        nextButton.setVisibility(View.VISIBLE);
    }

    private void showSessionComplete() {

        createScreen();

        addText(
                "DEUTSCHMEISTER",
                27,
                GOLD,
                true
        ).setGravity(Gravity.CENTER);

        addText(
                "✓ Training abgeschlossen",
                23,
                GREEN,
                true
        );

        addText(
                "Aktuell sind keine neuen oder " +
                "fälligen Übungen verfügbar.",
                17,
                Color.WHITE,
                false
        );

        addText(
                "Die nächsten Wiederholungen " +
                "werden automatisch nach dem " +
                "Lernintervall freigegeben.",
                16,
                MUTED,
                false
        );

        addButton(
                "Erneut prüfen",
                v -> selectNextExercise()
        );

        addButton(
                "← Zurück zum Menü",
                v -> finish()
        );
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
    
private void startVoiceRecognition() {

    Intent intent =
            VoiceInputHelper.createGermanVoiceIntent();

    try {
        startActivityForResult(
                intent,
                VoiceInputHelper.VOICE_REQUEST_CODE
        );
    } catch (android.content.ActivityNotFoundException e) {

        Toast.makeText(
                this,
                "Spracherkennung ist nicht verfügbar.",
                Toast.LENGTH_LONG
        ).show();
    }
}

@Override
protected void onActivityResult(
        int requestCode,
        int resultCode,
        Intent data) {

    super.onActivityResult(
            requestCode,
            resultCode,
            data
    );

    if (requestCode ==
            VoiceInputHelper.VOICE_REQUEST_CODE
            && resultCode == RESULT_OK
            && data != null) {

        ArrayList<String> results =
                data.getStringArrayListExtra(
                        RecognizerIntent.EXTRA_RESULTS
                );

        if (results != null && !results.isEmpty()) {

            if (answerInput != null
                    && answerInput.isEnabled()) {

                answerInput.setText(results.get(0));

                answerInput.setSelection(
                        answerInput.getText().length()
                );
            
            }
        }
    }
}
}


