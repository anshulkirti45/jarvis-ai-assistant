
package com.anshul.jarvis.desktop;

import java.util.regex.Pattern;

public final class SpeechTextCleaner {

    private SpeechTextCleaner() {
    }

    public static String clean(String answer) {
        if (answer == null || answer.isBlank()) {
            return "";
        }

        String text = answer;

        // Remove fenced code blocks completely.
        text = text.replaceAll(
                "(?s)```.*?```",
                " I have displayed the code on screen. "
        );

        // Remove inline code, but don't speak its characters.
        text = text.replaceAll("`[^`]*`", " ");

        // Convert Markdown links to their visible text.
        text = text.replaceAll(
                "\\[([^\\]]+)\\]\\([^)]+\\)",
                "$1"
        );

        // Remove Markdown headings and formatting markers.
        text = text.replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "");
        text = text.replaceAll("[*_~]{1,3}", "");
        text = text.replaceAll("(?m)^\\s*[-+*]\\s+", "");
        text = text.replaceAll("(?m)^\\s*\\d+[.)]\\s+", "");

        // Remove URLs from spoken output.
        text = text.replaceAll(
                "(?i)\\bhttps?://\\S+",
                " "
        );

        // Normalize whitespace.
        text = text.replaceAll("\\s+", " ").trim();

        return text;
    }
}
