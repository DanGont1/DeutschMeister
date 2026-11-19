
package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.speech.RecognizerIntent;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class TrainingActivity extends Activity {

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

    private static final int RED =
            Color.rgb(255, 105, 105);

    private JSONArray units;
    private JSONObject currentUnit;
    private JSONArray acceptedAnswers;

    private LinearLayout container;
    private EditText answerInput;
    private TextView feedback;

    private Button checkButton;
    private Button nextButton;
    private Button voiceButton;

    private AdaptiveEngine adaptiveEngine;
    private ExerciseVariantManager variantManager; 
    private GuidedExerciseManager guidedManager;

    private SharedPreferences progress;

    private final Set<String> sessionSeen =
            new HashSet<>();

    private String expectedAnswer = "";
    private String explanation = "";

    private int currentIndex = -1;

    private boolean reviewOnly = false;
    private boolean answerChecked = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        adaptiveEngine = new AdaptiveEngine(this);

        variantManager =
                new ExerciseVariantManager(this);
        
guidedManager =
        new GuidedExerciseManager(this);

        progress = getSharedPreferences(
                "deutschmeister_progress",
                MODE_PRIVATE
        );

        reviewOnly = getIntent().getBooleanExtra(
                "review_only",
                false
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

        try (
            InputStream input =
                    getAssets().open("library_b2.json");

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

            JSONArray officialUnits =
                    root.getJSONArray("units");

            PersonalExerciseRepository repository =
                    new PersonalExerciseRepository(this);

            units = repository.combineLibraries(
                    officialUnits
            );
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

        container.setOrientation(
                LinearLayout.VERTICAL
        );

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

    private int findDueExercise() {

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            String id = unit.optString("id");

            if (!sessionSeen.contains(id)
                    && adaptiveEngine.isDue(id)) {
                return i;
            }
        }

        return -1;
    }

    private int findNewExercise() {

        int officialIndex = -1;
        int personalIndex = -1;

        for (int i = 0; i < units.length(); i++) {

            JSONObject unit = units.optJSONObject(i);

            if (unit == null) {
                continue;
            }

            String id = unit.optString("id");

            if (sessionSeen.contains(id)
                    || !adaptiveEngine.isNew(id)) {
                continue;
            }

            if ("personal".equals(
                    unit.optString("source"))) {

                if (personalIndex < 0) {
                    personalIndex = i;
                }

            } else {

                if (officialIndex < 0) {
                    officialIndex = i;
                }
            }
        }

        if (personalIndex < 0) {
            return officialIndex;
        }

        if (officialIndex < 0) {
            return personalIndex;
        }

        int selection = progress.getInt(
                "personal_selection_counter",
                0
        );

        progress.edit()
                .putInt(
                        "personal_selection_counter",
                        selection + 1
                )
                .apply();

        return selection % 2 == 0
                ? officialIndex
                : personalIndex;
    }

    private void selectNextExercise() {

        int dueIndex = findDueExercise();
        int newIndex = findNewExercise();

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

            answerChecked = false;

            currentUnit =
                    units.getJSONObject(currentIndex);

            String unitId =
                    currentUnit.optString("id");
            
boolean personalExercise =
        "personal".equals(
                currentUnit.optString("source")
        );
             
JSONObject guidedExercise =
        guidedManager.getNextGuidedExercise(
                unitId
        );

            JSONObject variant =
                    variantManager.getNextVariant(unitId);
            
            String prompt;
            String context;
            String hint;

            acceptedAnswers = new JSONArray();
            explanation = "";

            if (variant != null) {

                prompt = variant.optString(
                        "prompt",
                        "Schreiben Sie einen ganzen Satz."
                );

                context = variant.optString("context");

                hint = variant.optString("sentence");

                expectedAnswer =
                        variant.optString("answer");

                JSONArray alternatives =
                        variant.optJSONArray(
                                "acceptedAnswers"
                        );

                if (alternatives != null) {

                    acceptedAnswers = alternatives;

                } else {

                    acceptedAnswers.put(expectedAnswer);
                }

                explanation =
                        variant.optString("explanation");

            
} else {

    if (personalExercise) {

        expectedAnswer =
                currentUnit.optString("example");

        prompt =
                "Präge dir das Wort oder den Satz ein. "
                + "Blende den Text anschließend aus "
                + "und schreibe ihn aus dem Gedächtnis.";

        context = "Meine Lernsammlung";

        hint = expectedAnswer;

    } else {

        prompt =
                "Schreiben Sie einen vollständigen "
                + "Satz zum Thema: "
                + currentUnit.optString("title");

        context =
                currentUnit.optString("category");

        hint =
                "Verwenden Sie diese Struktur: "
                + currentUnit.optString("structure");

        expectedAnswer =
                currentUnit.optString("example");
    }

    acceptedAnswers.put(expectedAnswer);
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
                    "Einheit " + (currentIndex + 1)
                    + " von " + units.length(),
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

            if (!context.isEmpty()) {

                addText(
                        "Situation: " + context,
                        15,
                        MUTED,
                        false
                );
            }

            addText(
                    prompt,
                    18,
                    GOLD,
                    true
            );

            
if (personalExercise) {

    TextView studyText = addText(
            hint,
            21,
            GREEN,
            true
    );

    Button hideButton = addButton(
            "🙈 Ausblenden & üben",
            v -> {
                studyText.setVisibility(View.GONE);
            }
    );

    hideButton.setOnClickListener(v -> {

        studyText.setVisibility(View.GONE);
        hideButton.setVisibility(View.GONE);

        answerInput.requestFocus();

    });

} else {

    addText(
            hint,
            16,
            MUTED,
            false
    );
}


            addText(
                    "DEIN VOLLSTÄNDIGER SATZ:",
                    15,
                    GOLD,
                    true
            );

            answerInput = new EditText(this);

            answerInput.setHint(
                    "Schreibe deinen vollständigen "
                    + "Satz auf Deutsch ..."
            );

            answerInput.setHintTextColor(MUTED);
            answerInput.setTextColor(Color.WHITE);

            answerInput.setSingleLine(false);
            answerInput.setMinLines(4);
            answerInput.setGravity(Gravity.TOP);

            answerInput.setInputType(
                    android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            );

            answerInput.setBackgroundTintList(
                    ColorStateList.valueOf(GOLD)
            );

            container.addView(answerInput);

            voiceButton = addButton(
                    "🎤 Antwort sprechen",
                    v -> startVoiceRecognition()
            );

            feedback = addText(
                    "",
                    17,
                    Color.WHITE,
                    false
            );

            feedback.setVisibility(View.GONE);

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

    private String normalize(String value) {

        if (value == null) {
            return "";
        }

        return value
                .toLowerCase(Locale.GERMAN)
                .replaceAll("\\s+", " ")
                .trim()
                .replaceAll("[.!?,;:]+$", "")
                .trim();
    }

    private String findAcceptedAnswer(
            String answer) {

        for (int i = 0;
             i < acceptedAnswers.length();
             i++) {

            String candidate =
                    acceptedAnswers.optString(i);

            if (normalize(answer).equals(
                    normalize(candidate))) {

                return candidate;
            }
        }

        return null;
    }

    private int matchingWords(
            String first,
            String second) {

        String a = normalize(first);
        String b = normalize(second);

        String[] left = a.split(" ");
        String[] right = b.split(" ");

        int[][] dp = new int[
                left.length + 1
        ][
                right.length + 1
        ];

        for (int i = left.length - 1;
             i >= 0;
             i--) {

            for (int j = right.length - 1;
                 j >= 0;
                 j--) {

                if (left[i].equals(right[j])) {

                    dp[i][j] =
                            1 + dp[i + 1][j + 1];

                } else {

                    dp[i][j] = Math.max(
                            dp[i + 1][j],
                            dp[i][j + 1]
                    );
                }
            }
        }

        return dp[0][0];
    }

    private String closestModel(String answer) {

        String closest = expectedAnswer;
        int bestScore = -1;

        for (int i = 0;
             i < acceptedAnswers.length();
             i++) {

            String candidate =
                    acceptedAnswers.optString(i);

            int score =
                    matchingWords(candidate, answer);

            if (score > bestScore) {

                bestScore = score;
                closest = candidate;
            }
        }

        return closest;
    }

    private void appendColoredHeading(
            SpannableStringBuilder builder,
            String heading,
            int color) {

        int start = builder.length();

        builder.append(heading);

        builder.setSpan(
                new ForegroundColorSpan(color),
                start,
                builder.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
    }

    private void checkAnswer() {

        if (answerChecked) {
            return;
        }

        String userAnswer =
                answerInput.getText().toString().trim();

        if (userAnswer.isEmpty()) {

            feedback.setVisibility(View.VISIBLE);

            feedback.setText(
                    "Bitte schreibe zuerst einen Satz."
            );

            feedback.setTextColor(GOLD);

            return;
        }

        String unitId =
                currentUnit.optString("id");

        String accepted =
                findAcceptedAnswer(userAnswer);

        boolean correct = accepted != null;

        String model = correct
                ? accepted
                : closestModel(userAnswer);

        SpannableStringBuilder result =
                new SpannableStringBuilder();

        if (correct) {

            appendColoredHeading(
                    result,
                    "✓ RICHTIG!\n\n",
                    GREEN
            );

            appendColoredHeading(
                    result,
                    "DEINE ANTWORT:\n",
                    MUTED
            );

            result.append(
                    ColorFeedback.colorActual(
                            model,
                            userAnswer
                    )
            );

            result.append("\n\n");

            appendColoredHeading(
                    result,
                    "MUSTERLÖSUNG:\n",
                    MUTED
            );

            result.append(
                    ColorFeedback.colorExpected(
                            model,
                            userAnswer
                    )
            );

            int previous = progress.getInt(
                    "correct_" + unitId,
                    0
            );

            progress.edit()
                    .putInt(
                            "correct_" + unitId,
                            previous + 1
                    )
                    .apply();

            adaptiveEngine.recordAnswer(
                    unitId,
                    true
            );

        } else {

            appendColoredHeading(
                    result,
                    "⚠ ABWEICHENDE FORMULIERUNG\n\n",
                    GOLD
            );

            appendColoredHeading(
                    result,
                    "DEINE ANTWORT:\n",
                    MUTED
            );

            result.append(
                    ColorFeedback.colorActual(
                            model,
                            userAnswer
                    )
            );

            result.append("\n\n");

            appendColoredHeading(
                    result,
                    "MUSTERLÖSUNG:\n",
                    MUTED
            );

            result.append(
                    ColorFeedback.colorExpected(
                            model,
                            userAnswer
                    )
            );

            AnswerAnalyzer.Result analysis =
                    AnswerAnalyzer.analyze(
                            userAnswer,
                            model
                    );

            if (analysis.missingCount > 0
                    || analysis.extraCount > 0) {

                result.append(
                        "\n\nDie markierten Wörter "
                        + "unterscheiden sich "
                        + "von der Musterlösung."
                );
            }

            result.append(
                    "\n\nDein Satz wurde nicht als "
                    + "hinterlegte Lösung erkannt. "
                    + "Er kann trotzdem richtig sein."
            );

            int previous = progress.getInt(
                    "unverified_" + unitId,
                    0
            );

            progress.edit()
                    .putInt(
                            "unverified_" + unitId,
                            previous + 1
                    )
                    .apply();
        }

        if (!explanation.isEmpty()) {

            result.append("\n\n");

            appendColoredHeading(
                    result,
                    "GRAMMATIK / ERKLÄRUNG:\n",
                    GOLD
            );

            result.append(explanation);
        }

        feedback.setTextColor(Color.WHITE);
        feedback.setText(result);
        feedback.setVisibility(View.VISIBLE);

        sessionSeen.add(unitId);

        answerChecked = true;

        answerInput.setEnabled(false);
        voiceButton.setEnabled(false);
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
                reviewOnly
                        ? "✓ Wiederholungen abgeschlossen"
                        : "✓ Training abgeschlossen",
                23,
                GREEN,
                true
        );

        addText(
                "Für diese Sitzung sind keine "
                + "weiteren passenden Übungen "
                + "verfügbar.",
                17,
                Color.WHITE,
                false
        );

        addText(
                "Weitere Aufgaben werden "
                + "beim nächsten Training oder "
                + "nach dem Wiederholungsintervall "
                + "verfügbar.",
                16,
                MUTED,
                false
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
                RED,
                true
        );

        addButton(
                "Zurück",
                v -> finish()
        );
    }

    private void startVoiceRecognition() {

        if (answerChecked) {
            return;
        }

        Intent intent =
                VoiceInputHelper.createGermanVoiceIntent();

        try {

            startActivityForResult(
                    intent,
                    VoiceInputHelper.VOICE_REQUEST_CODE
            );

        } catch (
                android.content.ActivityNotFoundException e
        ) {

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

            if (results != null
                    && !results.isEmpty()
                    && !answerChecked
                    && answerInput != null
                    && answerInput.isEnabled()) {

                answerInput.setText(
                        results.get(0)
                );

                answerInput.setSelection(
                        answerInput.getText().length()
                );
            }
        }
    }
}
