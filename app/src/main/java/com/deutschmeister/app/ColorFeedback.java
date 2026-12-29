
package com.deutschmeister.app;

import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.Locale;

public class ColorFeedback {

    private static final int GREEN =
            Color.rgb(100, 220, 150);

    private static final int RED =
            Color.rgb(255, 105, 105);

    private static String normalize(String word) {
        return word.toLowerCase(Locale.GERMAN)
                .replaceAll("^[\\p{Punct}]+", "")
                .replaceAll("[\\p{Punct}]+$", "")
                .trim();
    }

    private static String[] split(String text) {
        if (text == null || text.trim().isEmpty()) {
            return new String[0];
        }

        return text.trim().split("\\s+");
    }

    private static boolean[][] matchedWords(
            String[] expected,
            String[] actual) {

        int n = expected.length;
        int m = actual.length;

        int[][] dp = new int[n + 1][m + 1];

        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {

                if (normalize(expected[i]).equals(
                        normalize(actual[j]))) {

                    dp[i][j] = 1 + dp[i + 1][j + 1];

                } else {
                    dp[i][j] = Math.max(
                            dp[i + 1][j],
                            dp[i][j + 1]
                    );
                }
            }
        }

        boolean[] expectedMatched = new boolean[n];
        boolean[] actualMatched = new boolean[m];

        int i = 0;
        int j = 0;

        while (i < n && j < m) {

            if (normalize(expected[i]).equals(
                    normalize(actual[j]))) {

                expectedMatched[i] = true;
                actualMatched[j] = true;
                i++;
                j++;

            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }

        return new boolean[][] {
                expectedMatched,
                actualMatched
        };
    }

    private static SpannableStringBuilder colorWords(
            String[] words,
            boolean[] matched) {

        SpannableStringBuilder result =
                new SpannableStringBuilder();

        for (int i = 0; i < words.length; i++) {

            if (i > 0) {
                result.append(" ");
            }

            int start = result.length();
            result.append(words[i]);
            int end = result.length();

            result.setSpan(
                    new ForegroundColorSpan(
                            matched[i] ? Design.green() : Design.red()
                    ),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        }

        return result;
    }

    public static CharSequence colorExpected(
            String expected,
            String actual) {

        String[] expectedWords = split(expected);
        String[] actualWords = split(actual);

        boolean[][] matches =
                matchedWords(expectedWords, actualWords);

        return colorWords(
                expectedWords,
                matches[0]
        );
    }

    public static CharSequence colorActual(
            String expected,
            String actual) {

        String[] expectedWords = split(expected);
        String[] actualWords = split(actual);

        boolean[][] matches =
                matchedWords(expectedWords, actualWords);

        return colorWords(
                actualWords,
                matches[1]
        );
    }
}
