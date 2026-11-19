
package com.deutschmeister.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AnswerAnalyzer {

    public static class Result {

        public boolean exactMatch;
        public String feedback;
        public int missingCount;
        public int extraCount;

        public Result(
                boolean exactMatch,
                String feedback,
                int missingCount,
                int extraCount) {

            this.exactMatch = exactMatch;
            this.feedback = feedback;
            this.missingCount = missingCount;
            this.extraCount = extraCount;
        }
    }

    private static String normalize(String text) {

        if (text == null) {
            return "";
        }

        return text
                .toLowerCase(Locale.GERMAN)
                .replaceAll("[.!?,;:]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String[] words(String text) {

        String normalized = normalize(text);

        if (normalized.isEmpty()) {
            return new String[0];
        }

        return normalized.split(" ");
    }

    public static Result analyze(
            String userAnswer,
            String expectedAnswer) {

        String user = normalize(userAnswer);
        String expected = normalize(expectedAnswer);

        if (user.equals(expected)) {

            return new Result(
                    true,
                    "✓ Richtig!\n\n"
                    + "Ihre Antwort entspricht "
                    + "der Musterlösung.",
                    0,
                    0
            );
        }

        String[] userWords = words(userAnswer);
        String[] expectedWords = words(expectedAnswer);

        int n = expectedWords.length;
        int m = userWords.length;

        int[][] lcs = new int[n + 1][m + 1];

        for (int i = n - 1; i >= 0; i--) {

            for (int j = m - 1; j >= 0; j--) {

                if (expectedWords[i].equals(
                        userWords[j])) {

                    lcs[i][j] =
                            1 + lcs[i + 1][j + 1];

                } else {

                    lcs[i][j] = Math.max(
                            lcs[i + 1][j],
                            lcs[i][j + 1]
                    );
                }
            }
        }

        List<String> missing = new ArrayList<>();
        List<String> extra = new ArrayList<>();

        int i = 0;
        int j = 0;

        while (i < n && j < m) {

            if (expectedWords[i].equals(
                    userWords[j])) {

                i++;
                j++;

            } else if (
                    lcs[i + 1][j] >=
                    lcs[i][j + 1]) {

                missing.add(expectedWords[i]);
                i++;

            } else {

                extra.add(userWords[j]);
                j++;
            }
        }

        while (i < n) {
            missing.add(expectedWords[i++]);
        }

        while (j < m) {
            extra.add(userWords[j++]);
        }

        StringBuilder feedback = new StringBuilder();

        feedback.append("Musterlösung:\n");
        feedback.append(expectedAnswer);

        feedback.append("\n\nIhre Antwort:\n");
        feedback.append(userAnswer);

        if (!missing.isEmpty()) {

            feedback.append(
                    "\n\nWörter aus der Musterlösung, "
                    + "die fehlen oder abweichen:\n"
            );

            for (String word : missing) {
                feedback.append("• ");
                feedback.append(word);
                feedback.append("\n");
            }
        }

        if (!extra.isEmpty()) {

            feedback.append(
                    "\nZusätzliche oder "
                    + "abweichende Wörter:\n"
            );

            for (String word : extra) {
                feedback.append("• ");
                feedback.append(word);
                feedback.append("\n");
            }
        }

        feedback.append(
                "\nHinweis: Eine andere Formulierung "
                + "kann ebenfalls richtig sein. "
                + "Diese Prüfung vergleicht nur "
                + "mit der Musterlösung."
        );

        return new Result(
                false,
                feedback.toString(),
                missing.size(),
                extra.size()
        );
    }
}
