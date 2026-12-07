package dev.bytesizedfox.microdectalktest.tts;

import static dev.bytesizedfox.microdectalktest.tts.TTSUtil.nameToNameCode;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import android.util.Log;
import dev.bytesizedfox.microdectalktest.App;
import dev.bytesizedfox.microdectalktest.MainActivity;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@SuppressLint("NewApi")
public class TtsService extends TextToSpeechService {
    private static final String TAG = "CustomTTSService";
    private static final int SAMPLE_RATE = 11025; // Adjust based on your audio sample rate
    private static final Locale DEFAULT_LOCALE = Locale.US;
    public static Voice mDefaultVoice;

    public native void SetCallback();

    public static SynthesisCallback mainCallback;

    public void javaCallback(short[] iwave, int length) {
        // volume adjustment
        float gain = volumeGain(App.current_volume);
        for (int i = 0; i < length; i++) {
            int s = Math.round((float)iwave[i] * gain);
            if (s > Short.MAX_VALUE) s = Short.MAX_VALUE;
            else if (s < Short.MIN_VALUE) s = Short.MIN_VALUE;
            iwave[i] = (short) s;
        }

        byte[] audioData = new byte[length * 2];
        ByteBuffer.wrap(audioData)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .put(iwave);
        mainCallback.audioAvailable(audioData,0, length * 2);
        //System.out.println("Audio Triggered!");
    }

    /*
     * Volume slider 0..100. 0..50 scales DECtalk's own level from silent to full (50 = the engine's
     * normal output, which used to be 100); 50..100 boosts it by up to 1.8x (about +5 dB), so the voice
     * can be heard over music and navigation apps. DECtalk peaks near 18000, so 1.8x stays just under
     * full scale; anything louder is clipped rather than wrapped.
     */
    static float volumeGain(float volume) {
        if (volume <= 0) return 0.0f;
        if (volume <= 50) return volume / 50.0f;
        if (volume > 100) volume = 100;
        return 1.0f + (volume - 50.0f) / 50.0f * 0.8f;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // load the library for TTS
        //System.loadLibrary("epsonapi");

        Log.d(TAG, "CustomTTSService created");
        Set<String> features = new HashSet<>();
        mDefaultVoice = new Voice("default", DEFAULT_LOCALE, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, false, features);
        App.TextToSpeechInit();

        //new MainActivity().SetCallback();
        SetCallback();
    }

    @Override
    protected String[] onGetLanguage() {
        // Return default language, country, and variant
        return new String[] {
                DEFAULT_LOCALE.getLanguage(),
                DEFAULT_LOCALE.getCountry(),
                DEFAULT_LOCALE.getVariant()
        };
    }

    @Override
    protected int onIsLanguageAvailable(String lang, String country, String variant) {
        return TextToSpeech.LANG_AVAILABLE;
    }

    @Override
    protected int onLoadLanguage(String lang, String country, String variant) {
        return TextToSpeech.LANG_AVAILABLE;
    }

    @Override
    public String onGetDefaultVoiceNameFor(String language, String country, String variant) {
        return mDefaultVoice.getName();
    }

    @Override
    public List<android.speech.tts.Voice> onGetVoices() {
        List<android.speech.tts.Voice> voices = new ArrayList<android.speech.tts.Voice>();
        voices.add(mDefaultVoice);
        return voices;
    }

    @Override
    public int onIsValidVoiceName(String name) {
        return TextToSpeech.SUCCESS;
    }

    @Override
    public int onLoadVoice(String name) {
        return TextToSpeech.SUCCESS;
    }

    @Override
    protected void onStop() {
        // Clean up resources when TTS is stopped
        Log.d(TAG, "TTS service stopped");
        App.TextToSpeechReset();
    }

    @Override
    protected synchronized void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        // Get the text to synthesize
        String text = "[:phoneme on] " + request.getCharSequenceText().toString().replaceAll("\\P{ASCII}", "");
        Log.w("pitch", String.valueOf(request.getPitch()));
        Log.w("speech_rate", String.valueOf(request.getSpeechRate()));

        mainCallback = callback;

        System.out.println("Synthesize text");

        ((App) getApplication().getApplicationContext()).reloadPrefs(); // pick up the voice, volume, rate and pitch saved in the app

        try {
            System.out.println("A");
            // Set the audio format properties
            callback.start(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1);

            System.out.println("B");
            // reset TTS to avoid bugginess
            App.TextToSpeechReset();

            App.TextToSpeechInit();
            App.TextToSpeechStart("", true);
            App.TextToSpeechChangeVoice(nameToNameCode(App.current_voice));

            System.out.println("C");

            // Get audio samples using native method
            App.TextToSpeechSetRate( 180 + ((App.rate-50)*4) );

            System.out.println("D");

            Log.w("voice AP", String.valueOf(App.TextToSpeechGetSpdefValue(3 /* SP_AP */) ));
            App.TextToSpeechSetVoiceParam("ap", App.TextToSpeechGetSpdefValue(3 /* SP_AP */) + ((App.pitch-50)*2) );
            Log.w("voice AP 1", String.valueOf(App.TextToSpeechGetSpdefValue(3 /* SP_AP */) ));
            Log.w("Pitch", String.valueOf( App.pitch ));

            System.out.println("E");

            // the JNI callback writes the samples to the callback
            App.TextToSpeechStart(text, true);

            System.out.println("F");

            // Signal completion
            callback.done();

            System.out.println("G");

        } catch (Exception e) {
            Log.e(TAG, "Error synthesizing text", e);
            callback.error();
        }
    }

}