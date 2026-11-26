package com.example.android.notepad;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class AssistantVoice {
    static final int RECOGNIZE = 40;
    static final int MICROPHONE_PERMISSION = 41;
    private static final int SAMPLE_RATE = 16000;
    private static final int MAX_BYTES = SAMPLE_RATE * 2 * 16;

    interface Listener {
        void voiceState(int label);
        void transcription(String words);
        void speaking(boolean active);
    }

    private final Activity activity;
    private final Listener listener;
    private final WorkspacePrefs prefs;
    private final ExecutorService audio = Executors.newSingleThreadExecutor();
    private final AtomicBoolean recording = new AtomicBoolean();
    private TextToSpeech speech;
    private MediaPlayer player;
    private boolean ttsReady;
    private boolean alive = true;
    private boolean visible;
    private boolean capturing;
    private volatile int generation;
    private int utterance;

    AssistantVoice(Activity activity, WorkspacePrefs prefs, Listener listener) {
        this.activity = activity;
        this.prefs = prefs;
        this.listener = listener;
        speech = new TextToSpeech(activity, code -> activity.runOnUiThread(() -> {
            if (alive && speech != null && code == TextToSpeech.SUCCESS) {
                ttsReady = speech.setLanguage(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE;
                if (ttsReady && Build.VERSION.SDK_INT >= 15) {
                    speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { progress(id, true); }
                        @Override public void onDone(String id) { progress(id, false); }
                        @Override public void onError(String id) { progress(id, false); }
                    });
                }
            }
        }));
    }

    void toggle(int prompt) {
        if (capturing) {
            recording.set(false);
            listener.voiceState(R.string.voice_transcribing);
            return;
        }
        stopPlayback();
        DashScopeAssistant cloud = cloud();
        if (cloud != null) {
            if (Build.VERSION.SDK_INT >= 23
                    && activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_PERMISSION);
            } else {
                capture(cloud);
            }
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, activity.getString(prompt));
        if (intent.resolveActivity(activity.getPackageManager()) == null) {
            listener.voiceState(R.string.voice_no_recognizer);
            return;
        }
        try {
            activity.startActivityForResult(intent, RECOGNIZE);
        } catch (ActivityNotFoundException error) {
            listener.voiceState(R.string.voice_no_recognizer);
        }
    }

    void recognized(int resultCode, Intent data) {
        if (data != null && resultCode == Activity.RESULT_OK) {
            ArrayList<String> candidates = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (candidates != null && !candidates.isEmpty()) {
                listener.transcription(candidates.get(0));
            }
        }
    }

    void permissionResult(boolean allowed) {
        DashScopeAssistant cloud = cloud();
        if (allowed && cloud != null && visible && !capturing) {
            capture(cloud);
        } else if (!allowed) {
            listener.voiceState(R.string.voice_permission_denied);
        }
    }

    boolean busy() {
        return capturing;
    }

    private void capture(DashScopeAssistant cloud) {
        capturing = true;
        recording.set(true);
        listener.voiceState(R.string.voice_recording);
        int request = ++generation;
        audio.execute(() -> {
            try {
                byte[] clip = record(request);
                if (clip.length < 4000) {
                    finishRecording(request, null, R.string.voice_too_short);
                } else if (request == generation) {
                    activity.runOnUiThread(() -> {
                        if (request == generation) listener.voiceState(R.string.voice_transcribing);
                    });
                    finishRecording(request, cloud.transcribe(clip), 0);
                }
            } catch (Exception error) {
                finishRecording(request, null, R.string.voice_recording_error);
            }
        });
    }

    private void finishRecording(int request, String words, int error) {
        activity.runOnUiThread(() -> {
            if (alive && request == generation) {
                capturing = false;
                recording.set(false);
                listener.voiceState(error == 0 ? R.string.voice_ready : error);
                if (words != null) listener.transcription(words);
            }
        });
    }

    private byte[] record(int request) throws IOException {
        int size = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (size <= 0) throw new IOException("Microphone unsupported");
        AudioRecord microphone = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(size, 4096));
        try {
            if (request != generation || !recording.get() || microphone.getState() != AudioRecord.STATE_INITIALIZED) return new byte[0];
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            microphone.startRecording();
            while (request == generation && recording.get() && pcm.size() < MAX_BYTES) {
                int count = microphone.read(buffer, 0, Math.min(buffer.length, MAX_BYTES - pcm.size()));
                if (count <= 0) throw new IOException("Cannot read microphone");
                pcm.write(buffer, 0, count);
            }
            return wave(pcm.toByteArray());
        } finally {
            if (microphone.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                microphone.stop();
            }
            microphone.release();
        }
    }

    private static byte[] wave(byte[] pcm) {
        ByteBuffer file = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        file.putInt(0x46464952).putInt(36 + pcm.length).putInt(0x45564157).putInt(0x20746d66);
        file.putInt(16).putShort((short) 1).putShort((short) 1).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2)
                .putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(pcm.length).put(pcm);
        return file.array();
    }

    void speak(String text) {
        if (!visible || capturing || text.isEmpty()) return;
        stopPlayback();
        String id = Integer.toString(utterance);
        if (ttsReady) {
            if (Build.VERSION.SDK_INT >= 21) {
                speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, id);
            } else {
                HashMap<String, String> params = new HashMap<>();
                params.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
                speech.speak(text, TextToSpeech.QUEUE_FLUSH, params);
            }
            return;
        }
        DashScopeAssistant cloud = cloud();
        if (cloud == null) {
            listener.voiceState(R.string.voice_tts_unavailable);
            return;
        }
        audio.execute(() -> {
            try {
                String url = cloud.synthesize(text);
                activity.runOnUiThread(() -> {
                    if (alive && visible && id.equals(Integer.toString(utterance))) play(url);
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (alive && id.equals(Integer.toString(utterance))) listener.voiceState(R.string.voice_tts_unavailable);
                });
            }
        });
    }

    private void play(String url) {
        Uri source = Uri.parse(url);
        if ("http".equals(source.getScheme())) source = source.buildUpon().scheme("https").build();
        if (!"https".equals(source.getScheme()) || source.getHost() == null) {
            listener.voiceState(R.string.voice_tts_unavailable);
            return;
        }
        try {
            MediaPlayer next = new MediaPlayer();
            player = next;
            next.setDataSource(source.toString());
            next.setOnPreparedListener(ready -> {
                if (player == ready) {
                    listener.speaking(true);
                    ready.start();
                }
            });
            next.setOnCompletionListener(complete -> stopPlayback());
            next.setOnErrorListener((failed, what, extra) -> {
                stopPlayback();
                listener.voiceState(R.string.voice_tts_unavailable);
                return true;
            });
            next.prepareAsync();
        } catch (IOException | RuntimeException error) {
            stopPlayback();
            listener.voiceState(R.string.voice_tts_unavailable);
        }
    }

    private void progress(String id, boolean active) {
        activity.runOnUiThread(() -> {
            if (alive && visible && id.equals(Integer.toString(utterance))) listener.speaking(active);
        });
    }

    private DashScopeAssistant cloud() {
        String token = prefs.token();
        return token.isEmpty() ? null : new DashScopeAssistant(prefs.host(), token);
    }

    private void stopPlayback() {
        utterance++;
        if (speech != null && ttsReady) speech.stop();
        if (player != null) {
            player.release();
            player = null;
        }
        listener.speaking(false);
    }

    void visible(boolean value) {
        visible = value;
        if (!visible) {
            generation++;
            recording.set(false);
            capturing = false;
            stopPlayback();
        }
    }

    void destroy() {
        alive = false;
        visible(false);
        audio.shutdownNow();
        if (speech != null) speech.shutdown();
    }
}
