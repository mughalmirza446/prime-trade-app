package com.primetrade.official;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;

/** Dedicated Game Zone sync worker. It deliberately bypasses business GPS gating. */
public final class PrimeGameMemorySyncWorker extends Worker {
    private static final String BASE = "https://prime-trade-v14.hatchable.site";

    public PrimeGameMemorySyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull @Override public Result doWork() {
        Context context = getApplicationContext();
        if (!hasValidatedInternet(context)) return Result.retry();
        JSONObject auth = AuthVault.read(context);
        if (auth == null) return Result.failure();
        String cookie = auth.optString("cookie", "");
        String session = auth.optString("session", "");
        if (cookie.length() < 8 || session.length() < 8) return Result.failure();

        try {
            HttpResult pull = request("/api/game-zone-memory", "GET", null, cookie, session);
            if (pull.code == 401) return Result.failure();
            if (pull.code == 403) return Result.success(); // Owner-paused access: keep all local copies.
            if (pull.code >= 500 || pull.code == 408 || pull.code == 429) return Result.retry();
            if (pull.code < 200 || pull.code >= 300) return Result.success();
            JSONObject memoryResponse = OfficialHttp.parseJson(pull.body);
            JSONArray snapshots = memoryResponse.optJSONArray("memory");
            if (snapshots == null) return Result.retry();
            PrimeGameMemoryStore.applyRemoteSnapshots(context, snapshots);

            JSONArray pending = PrimeGameMemoryStore.pending(context);
            for (int i = 0; i < pending.length(); i++) {
                JSONObject item = pending.optJSONObject(i);
                if (item == null) continue;
                String gameCode = item.optString("game_code", "");
                JSONObject body = new JSONObject(item.toString());
                body.put("action", "save_checkpoint");
                HttpResult push;
                try {
                    push = request("/api/game-zone-memory", "POST", body.toString(), cookie, session);
                } catch (Exception networkError) {
                    return Result.retry();
                }
                if (push.code == 401) return Result.failure();
                if (push.code == 403) return Result.success();
                JSONObject response = parseError(push.body);
                if (push.code == 409) {
                    PrimeGameMemoryStore.markConflict(context, gameCode, response);
                    continue; // The server keeps this local copy in its conflict journal.
                }
                if (push.code >= 500 || push.code == 408 || push.code == 429) return Result.retry();
                if (push.code < 200 || push.code >= 300 || !response.optBoolean("ok", false)) {
                    android.util.Log.w("PRIME TRADE", "Game Memory checkpoint not acknowledged: " + push.code);
                    return Result.success(); // Preserve the encrypted outbox item for later review.
                }
                long revision = response.optLong("revision", item.optLong("expected_revision", 0L) + 1L);
                PrimeGameMemoryStore.acknowledge(context, gameCode, revision, item.optJSONObject("state"));
                if (response.optBoolean("duplicate", false)) {
                    PrimeGameMemoryStore.capture(context, gameCode);
                }
            }
            if (PrimeGameMemoryStore.pending(context).length() > 0) PrimeGameMemorySync.enqueue(context);
            return Result.success();
        } catch (Exception error) {
            android.util.Log.w("PRIME TRADE", "Game Memory cloud sync will retry.", error);
            return Result.retry();
        }
    }

    private boolean hasValidatedInternet(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network active = manager.getActiveNetwork();
            NetworkCapabilities capabilities = active == null ? null : manager.getNetworkCapabilities(active);
            return capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception error) {
            return false;
        }
    }

    private HttpResult request(String path, String method, String body, String cookie, String session) throws Exception {
        HttpURLConnection connection = OfficialHttp.open(BASE + path);
        try {
            connection.setRequestMethod(method);
            connection.setRequestProperty("Cookie", cookie);
            connection.setRequestProperty("x-pt-session", session);
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                if (bytes.length > 100 * 1024) throw new IllegalArgumentException("Game Memory checkpoint exceeded the safe upload size.");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream output = connection.getOutputStream()) { output.write(bytes); }
            }
            int code = connection.getResponseCode();
            return new HttpResult(code, OfficialHttp.readBody(connection, OfficialHttp.MAX_API_RESPONSE_BYTES));
        } finally {
            connection.disconnect();
        }
    }

    private JSONObject parseError(String body) {
        try { return OfficialHttp.parseJson(body); }
        catch (Exception ignored) { return new JSONObject(); }
    }

    private static final class HttpResult {
        final int code;
        final String body;
        HttpResult(int code, String body) { this.code = code; this.body = body; }
    }
}