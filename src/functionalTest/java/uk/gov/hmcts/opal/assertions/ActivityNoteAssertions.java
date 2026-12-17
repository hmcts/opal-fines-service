package uk.gov.hmcts.opal.assertions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Assertions for activity notes returned either whole by Opal or as wrapped history rows by Legacy. */
public final class ActivityNoteAssertions {

    private ActivityNoteAssertions() {
    }

    /**
     * Verifies a unique submission and its full text, restoring only spaces omitted at Legacy line breaks.
     *
     * @param historyItems history response items.
     * @param marker unique prefix of the submitted note.
     * @param expected complete submitted text.
     * @param legacyMode whether history uses Legacy's wrapped note representation.
     */
    public static void assertHistoryContainsNote(JsonNode historyItems, String marker, String expected,
                                                boolean legacyMode) {
        assertTrue(historyItems.isArray(), "historyItems must be an array");
        List<NoteLine> items = new ArrayList<>();
        historyItems.forEach(historyItem -> {
            String text = noteText(historyItem);
            // Minor-creditor history embeds wrapped lines in one row; defendant history
            // returns separate rows. Discard only newline delimiters, preserving spaces.
            String[] lines = legacyMode ? text.split("\\R") : new String[] {text};
            for (String line : lines) {
                items.add(new NoteLine(historyItem, line));
            }
        });
        if (legacyMode) {
            items.sort(Comparator.comparing(line ->
                line.item().path("postedDetails").path("posted_date").asString()));
        }

        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            String text = items.get(i).text();
            if (!text.isEmpty() && (text.startsWith(marker) || (legacyMode && marker.startsWith(text)))) {
                assertEquals("Note", items.get(i).item().path("type").asString(), "History item type");
                starts.add(i);
            }
        }
        assertEquals(1, starts.size(), "History must contain exactly one note with the submitted marker");

        int start = starts.getFirst();
        String actual = legacyMode ? readWrappedNote(items, start, expected) : items.get(start).text();
        assertEquals(expected, actual, "Retrieved note_text must match the submitted fixture");
        assertEquals(expected.length(), actual.length(), "Retrieved note_text length");
    }

    private static String readWrappedNote(List<NoteLine> items, int start, String expected) {
        String author = items.get(start).item().path("postedDetails").path("posted_by").asString();
        StringBuilder text = new StringBuilder();
        for (int i = start; i < items.size() && text.length() < expected.length(); i++) {
            JsonNode item = items.get(i).item();
            assertEquals("Note", item.path("type").asString(), "Wrapped note must contain only note rows");
            assertEquals(author, item.path("postedDetails").path("posted_by").asString(),
                "Wrapped note rows must have the same author");
            String line = items.get(i).text();
            assertTrue(!line.isEmpty(), "Wrapped note row must contain text");
            // Legacy drops the separator space when wrapping at a word boundary, but can also
            // split a word (including the UUID marker), in which case no separator is inserted.
            if (i > start && expected.charAt(text.length()) == ' ' && !line.startsWith(" ")) {
                text.append(' ');
            }
            text.append(line);
            assertTrue(expected.startsWith(text.toString()), "Wrapped note differs from the submitted fixture");
        }
        return text.toString();
    }

    private static String noteText(JsonNode item) {
        return item.path("details").path("noteText").asString("");
    }

    private record NoteLine(JsonNode item, String text) {
    }
}
