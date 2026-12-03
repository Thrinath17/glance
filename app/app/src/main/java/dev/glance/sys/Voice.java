package dev.glance.sys;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

/** Spoken nudges through the built-in Google TTS. Never in quiet hours; at most one per 10 minutes. */
public class Voice {
    private TextToSpeech tts; private boolean ready; private long last;
    public Voice(Context c) {
        tts = new TextToSpeech(c.getApplicationContext(), s -> {
            ready = s == TextToSpeech.SUCCESS;
            if (ready) { tts.setLanguage(Locale.US); tts.setSpeechRate(.95f); tts.setPitch(1f); }
        });
    }
    public boolean say(String text, boolean quiet) {
        if (!ready || quiet || System.currentTimeMillis() - last < 10 * 60_000) return false;
        last = System.currentTimeMillis();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null);
        return true;
    }
    public void shutdown() { if (tts != null) tts.shutdown(); }
}
