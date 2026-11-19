
package com.deutschmeister.app;

import android.content.Intent;
import android.speech.RecognizerIntent;

import java.util.Locale;

public class VoiceInputHelper {

    public static final int VOICE_REQUEST_CODE = 5001;

    public static Intent createGermanVoiceIntent() {

        Intent intent = new Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                Locale.GERMANY.toLanguageTag()
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                "de-DE"
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE,
                false
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Bitte sprechen Sie auf Deutsch."
        );

        intent.putExtra(
                RecognizerIntent.EXTRA_MAX_RESULTS,
                3
        );

        return intent;
    }
}
