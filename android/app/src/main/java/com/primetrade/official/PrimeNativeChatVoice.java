package com.primetrade.official;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Foreground-only native Messenger voice recorder using the shared Official send_voice API. */
final class PrimeNativeChatVoice {
    static final int REQUEST_PERMISSION = 4312;
    private static final int MAX_SECONDS = 120;
    private static final long MAX_BYTES = 8L * 1024L * 1024L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    interface Callback { void complete(JSONObject message, String error); }

    private static Activity pendingActivity;
    private static String pendingConversation;
    private static Callback pendingCallback;
    private static AlertDialog dialog;
    private static TextView statusView;
    private static Button recordButton;
    private static Button cancelButton;
    private static MediaRecorder recorder;
    private static File recordingFile;
    private static long recordingStartedAt;
    private static boolean uploadInProgress;

    private static final Runnable ticker = new Runnable() {
        @Override public void run() {
            Activity activity = pendingActivity;
            if (activity == null || recorder == null) return;
            long elapsed = Math.max(0L, SystemClock.elapsedRealtime() - recordingStartedAt);
            long seconds = Math.min(MAX_SECONDS, elapsed / 1000L);
            if (statusView != null) statusView.setText("Recording… " + formatTime(seconds) + " / 02:00\nKeep PRIME TRADE in the foreground.");
            if (elapsed >= MAX_SECONDS * 1000L) stopAndSend();
            else MAIN.postDelayed(this, 400L);
        }
    };

    private PrimeNativeChatVoice() {}

    static void request(Context context, String conversationId, Callback callback) {
        if (!(context instanceof Activity)) {
            if (callback != null) callback.complete(null, "Voice recording is unavailable in this screen.");
            return;
        }
        Activity activity = (Activity) context;
        if (pendingCallback != null || uploadInProgress) {
            if (callback != null) callback.complete(null, "A Messenger voice note is already being recorded or uploaded.");
            return;
        }
        if (!AuthVault.hasCredentials(activity)) {
            if (callback != null) callback.complete(null, "Please sign in again before recording a voice note.");
            return;
        }
        pendingActivity = activity;
        pendingConversation = conversationId;
        pendingCallback = callback;

        if (Build.VERSION.SDK_INT >= 23
                && activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(activity)
                    .setTitle("Microphone access for Messenger")
                    .setMessage("PRIME TRADE uses the microphone only after you start recording a voice message. Recording stops when you send or cancel, or when the app leaves the foreground. No background recording is used.")
                    .setPositiveButton("Continue", (d, which) ->
                            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_PERMISSION))
                    .setNegativeButton("Cancel", (d, which) -> finish(null, "Voice recording cancelled."))
                    .setOnCancelListener(d -> finish(null, "Voice recording cancelled."))
                    .show();
        } else {
            showRecorderDialog(activity);
        }
    }

    static void handlePermissionResult(int[] grantResults) {
        Activity activity = pendingActivity;
        if (activity == null || pendingCallback == null) return;
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) showRecorderDialog(activity);
        else finish(null, "Microphone permission was not granted. You can still send text, photos and documents.");
    }

    /** Stop and discard any recording immediately when the host Activity leaves the foreground. */
    static void onHostPause(Activity activity) {
        if (pendingActivity != activity || recorder == null || uploadInProgress) return;
        cancelRecording(false);
    }

    private static void showRecorderDialog(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            finish(null, "Voice recording could not start because the app screen closed.");
            return;
        }
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 18);
        panel.setPadding(pad, dp(activity, 8), pad, pad);

        statusView = new TextView(activity);
        statusView.setText("Press Start to record. Maximum length: 2 minutes.\nYour voice stays private to this conversation.");
        statusView.setTextSize(13);
        statusView.setTextColor(0xFF27434F);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, dp(activity, 10), 0, dp(activity, 18));
        panel.addView(statusView, new LinearLayout.LayoutParams(-1, -2));

        recordButton = new Button(activity);
        recordButton.setText("Start recording");
        panel.addView(recordButton, new LinearLayout.LayoutParams(-1, -2));

        cancelButton = new Button(activity);
        cancelButton.setText("Cancel");
        panel.addView(cancelButton, new LinearLayout.LayoutParams(-1, -2));

        dialog = new AlertDialog.Builder(activity).setTitle("PRIME TRADE voice message").setView(panel).create();
        dialog.setCancelable(false);
        recordButton.setOnClickListener(v -> {
            if (recorder == null) startRecording(activity);
            else stopAndSend();
        });
        cancelButton.setOnClickListener(v -> cancelRecording(true));
        dialog.show();
    }

    private static void startRecording(Activity activity) {
        if (Build.VERSION.SDK_INT >= 23
                && activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            finish(null, "Microphone permission is no longer available. Tap the voice button again to allow it.");
            return;
        }
        try {
            File folder = new File(activity.getCacheDir(), "chat-voice");
            if (!folder.exists() && !folder.mkdirs()) throw new IllegalStateException("Could not create the private voice-note cache.");
            recordingFile = File.createTempFile("pt-voice-", ".m4a", folder);
            MediaRecorder next = new MediaRecorder();
            next.setAudioSource(MediaRecorder.AudioSource.MIC);
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            next.setAudioChannels(1);
            next.setAudioSamplingRate(44100);
            next.setAudioEncodingBitRate(64000);
            next.setOutputFile(recordingFile.getAbsolutePath());
            next.prepare();
            next.start();
            recorder = next;
            recordingStartedAt = SystemClock.elapsedRealtime();
            if (recordButton != null) recordButton.setText("Stop & send voice note");
            MAIN.removeCallbacks(ticker);
            MAIN.post(ticker);
        } catch (Exception error) {
            releaseRecorder();
            deleteRecordingFile();
            finish(null, safeMessage(error, "Android could not start the microphone recorder."));
        }
    }

    private static void stopAndSend() {
        if (recorder == null || uploadInProgress) return;
        long elapsed = Math.max(0L, SystemClock.elapsedRealtime() - recordingStartedAt);
        int duration = (int) Math.min(MAX_SECONDS, Math.max(1L, (elapsed + 999L) / 1000L));
        boolean stopped = true;
        try { recorder.stop(); } catch (RuntimeException error) { stopped = false; }
        releaseRecorder();
        MAIN.removeCallbacks(ticker);
        if (!stopped || recordingFile == null || !recordingFile.isFile() || recordingFile.length() < 32L) {
            cancelRecording(true);
            return;
        }
        if (recordingFile.length() > MAX_BYTES) {
            deleteRecordingFile();
            finish(null, "Voice note exceeds the 8 MB Messenger limit.");
            return;
        }
        Activity activity = pendingActivity;
        if (activity == null) {
            cancelRecording(false);
            return;
        }
        uploadInProgress = true;
        if (statusView != null) statusView.setText("Sending securely to your PRIME TRADE conversation…");
        if (recordButton != null) recordButton.setEnabled(false);
        if (cancelButton != null) cancelButton.setEnabled(false);
        Toast.makeText(activity, "Sending Messenger voice note…", Toast.LENGTH_SHORT).show();
        final File file = recordingFile;
        final int seconds = duration;
        new Thread(() -> upload(activity, pendingConversation, file, seconds)).start();
    }

    private static void upload(Activity activity, String conversationId, File file, int duration) {
        HttpURLConnection connection = null;
        try {
            JSONObject credentials = AuthVault.read(activity);
            if (credentials == null) throw new IllegalStateException("Please sign in again before sending a voice note.");
            byte[] bytes = readFile(file);
            if (bytes.length == 0 || bytes.length > MAX_BYTES) throw new IllegalArgumentException("Voice note must be 8 MB or smaller.");

            String boundary = "----PrimeTradeVoice" + UUID.randomUUID().toString().replace("-", "");
            String clientId = UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream multipart = new ByteArrayOutputStream();
            writeField(multipart, boundary, "conversation_id", conversationId);
            writeField(multipart, boundary, "client_message_id", clientId);
            writeField(multipart, boundary, "audio_duration_seconds", String.valueOf(duration));
            multipart.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"voice\"; filename=\"prime-trade-voice.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            multipart.write(bytes);
            multipart.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            byte[] requestBytes = multipart.toByteArray();

            connection = OfficialHttp.open(new URL("https://prime-trade-v14.hatchable.site/api/chat?action=send_voice").toString());
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(45000);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cookie", credentials.optString("cookie", ""));
            connection.setRequestProperty("x-pt-session", credentials.optString("session", ""));
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setFixedLengthStreamingMode(requestBytes.length);
            try (OutputStream output = connection.getOutputStream()) { output.write(requestBytes); }

            int code = connection.getResponseCode();
            String responseText = OfficialHttp.readBody(connection, OfficialHttp.MAX_API_RESPONSE_BYTES);
            if (code < 200 || code >= 300) throw new IllegalStateException(OfficialHttp.safeErrorMessage(responseText, code));
            JSONObject response = OfficialHttp.parseJson(responseText);
            if (!response.optBoolean("ok", false)) {
                throw new IllegalStateException(response.optString("error", "Official did not confirm the voice note."));
            }
            JSONObject message = response.optJSONObject("message");
            if (message == null) {
                message = new JSONObject();
                message.put("id", response.optLong("message_id", 0L));
                message.put("attachment_type", "audio");
                message.put("audio_duration_seconds", duration);
            }
            JSONObject completed = message;
            MAIN.post(() -> finish(completed, null));
        } catch (Exception error) {
            String message = safeMessage(error, "Voice note could not be sent.");
            MAIN.post(() -> finish(null, message));
        } finally {
            if (connection != null) connection.disconnect();
            if (file != null && file.exists()) file.delete();
        }
    }

    private static byte[] readFile(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_BYTES) throw new IllegalArgumentException("Voice note exceeds the 8 MB Messenger limit.");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String key, String value) throws Exception {
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + key + "\"\r\n\r\n" + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void cancelRecording(boolean notify) {
        MAIN.removeCallbacks(ticker);
        releaseRecorder();
        deleteRecordingFile();
        AlertDialog active = dialog;
        dialog = null;
        statusView = null;
        recordButton = null;
        cancelButton = null;
        if (active != null && active.isShowing()) active.dismiss();
        if (notify) finish(null, "Voice recording cancelled.");
        else clearPending();
    }

    private static void releaseRecorder() {
        MediaRecorder active = recorder;
        recorder = null;
        if (active != null) {
            try { active.reset(); } catch (Exception ignored) {}
            try { active.release(); } catch (Exception ignored) {}
        }
    }

    private static void deleteRecordingFile() {
        File file = recordingFile;
        recordingFile = null;
        if (file != null && file.exists()) file.delete();
    }

    private static void finish(JSONObject message, String error) {
        Activity activity = pendingActivity;
        Callback callback = pendingCallback;
        AlertDialog active = dialog;
        dialog = null;
        statusView = null;
        recordButton = null;
        cancelButton = null;
        uploadInProgress = false;
        MAIN.removeCallbacks(ticker);
        if (active != null && active.isShowing()) active.dismiss();
        deleteRecordingFile();
        clearPending();
        if (callback != null && activity != null && !activity.isFinishing()) callback.complete(message, error);
    }

    private static void clearPending() {
        pendingActivity = null;
        pendingConversation = null;
        pendingCallback = null;
        uploadInProgress = false;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static String formatTime(long seconds) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private static String safeMessage(Exception error, String fallback) {
        String value = error.getMessage();
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}
