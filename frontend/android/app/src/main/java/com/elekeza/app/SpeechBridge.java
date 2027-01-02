package com.elekeza.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads lessons aloud with the phone's own voice.
 *
 * Android's in-app browser has no speech of its own, so without this the
 * "Listen" buttons would do nothing in the app. The web side is
 * src/features/accessibility/nativeSpeech.ts. It can only speak text and stop;
 * it gives the page nothing about the phone.
 */
class SpeechBridge {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final WebView page;
    private final TextToSpeech voice;

    /** null while the phone's speech engine is still starting. */
    private Boolean ready = null;
    private Runnable waiting = null;
    private int current = -1;

    SpeechBridge(Context context, WebView page) {
        this.page = page;
        this.voice = new TextToSpeech(context.getApplicationContext(), status -> main.post(() -> started(status)));
    }

    private void started(int status) {
        ready = status == TextToSpeech.SUCCESS;
        if (ready) {
            voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String id) {
                    if (id.endsWith(":first")) tell(id, "start");
                }

                @Override
                public void onDone(String id) {
                    if (id.endsWith(":last")) tell(id, "end");
                }

                @Override
                public void onError(String id) {
                    tell(id, "error");
                }
            });
        }
        if (waiting != null) waiting.run();
        waiting = null;
    }

    @JavascriptInterface
    public void speak(int id, String text, float rate, float pitch, String language) {
        main.post(() -> {
            current = id;
            Runnable say = () -> say(id, text, rate, pitch, language);
            if (ready == null) waiting = say;
            else say.run();
        });
    }

    @JavascriptInterface
    public void cancel() {
        main.post(() -> {
            current = -1;
            waiting = null;
            if (Boolean.TRUE.equals(ready)) voice.stop();
        });
    }

    void close() {
        voice.shutdown();
    }

    private void say(int id, String text, float rate, float pitch, String language) {
        if (!Boolean.TRUE.equals(ready)) {
            send(id, "error");
            return;
        }
        voice.stop();
        voice.setSpeechRate(rate);
        voice.setPitch(pitch);
        if (language != null && !language.isEmpty()) {
            Locale wanted = Locale.forLanguageTag(language);
            if (voice.isLanguageAvailable(wanted) >= TextToSpeech.LANG_AVAILABLE) voice.setLanguage(wanted);
        }
        List<String> parts = split(text, TextToSpeech.getMaxSpeechInputLength() - 1);
        // silence at each end carries the start and end signals, however many parts there are
        voice.playSilentUtterance(1, TextToSpeech.QUEUE_FLUSH, id + ":first");
        for (int i = 0; i < parts.size(); i++) voice.speak(parts.get(i), TextToSpeech.QUEUE_ADD, null, id + ":part");
        voice.playSilentUtterance(1, TextToSpeech.QUEUE_ADD, id + ":last");
    }

    /** The phone refuses very long text, so a lesson is read in parts that end at a sentence. */
    static List<String> split(String text, int max) {
        List<String> parts = new ArrayList<>();
        String rest = text.trim();
        while (rest.length() > max) {
            int cut = Math.max(rest.lastIndexOf(". ", max - 1), rest.lastIndexOf('\n', max - 1)) + 1;
            if (cut <= 0) cut = rest.lastIndexOf(' ', max - 1) + 1;
            if (cut <= 0) cut = max;
            parts.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) parts.add(rest);
        return parts;
    }

    private void tell(String tag, String event) {
        int id = Integer.parseInt(tag.substring(0, tag.indexOf(':')));
        main.post(() -> send(id, event));
    }

    private void send(int id, String event) {
        if (id != current) return;
        page.evaluateJavascript("window.__elekezaSpeech&&window.__elekezaSpeech(" + id + ",'" + event + "')", null);
    }
}
