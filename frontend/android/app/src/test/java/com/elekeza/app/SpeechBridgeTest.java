package com.elekeza.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class SpeechBridgeTest {

    @Test
    public void shortTextIsOnePart() {
        assertEquals(Collections.singletonList("Water moves."), SpeechBridge.split(" Water moves. ", 100));
    }

    @Test
    public void longTextIsCutAtSentencesAndLosesNoWords() {
        StringBuilder lesson = new StringBuilder();
        for (int i = 0; i < 200; i++) lesson.append("Sentence number ").append(i).append(" is here. ");
        List<String> parts = SpeechBridge.split(lesson.toString(), 300);
        for (String part : parts) {
            assertTrue(part.length() <= 300);
            assertTrue(part.endsWith("."));
        }
        assertEquals(lesson.toString().trim(), String.join(" ", parts));
    }

    @Test
    public void textWithNoSpacesStillEnds() {
        assertEquals(4, SpeechBridge.split("abcdefghij", 3).size());
    }
}
