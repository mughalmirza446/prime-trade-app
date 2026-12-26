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
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class SyncWorker extends Worker {
    private static final String BASE = "https://prime-trade-v14.hatchable.site";
    private final OfflineStore store;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
        store = new OfflineStore(context);
    }

    private Result retryWithRecoveryMarker() {
        getApplicationContext()
                .getSharedPreferences("prime_trade_secure_settings", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("pt_sync_recovery_pending", true)
                .apply();
        return androidx.work.ListenableWorker.Result.retry();
    }

    @NonNull @Override public Result doWork() {
        // WorkManager can start in the background before MainActivity is shown.
        // Business sync stays paused until this app process has passed its fresh
        // sign-in / biometric location gate. Game-only users are still denied by
        // the role check below and never upload coordinates.
        boolean verified=getApplicationContext()
                .getSharedPreferences("prime_trade_secure_settings",Context.MODE_PRIVATE)
                .getBoolean("pt_location_verified_this_launch",false);
        if(!verified)return Result.success();
        if (!hasValidatedInternet()) return retryWithRecoveryMarker();
        JSONObject auth = AuthVault.read(getApplicationContext());
        if (auth == null) return Result.failure();
        String session = auth.optString("session", "");
        String cookie = auth.optString("cookie", "");
        if (session.length() < 8 || cookie.length() < 8) return Result.failure();

        try {
            HttpResult staffResult;
            try{staffResult=request("/api/staff/profile","GET",null,cookie,session);}
            catch(Exception networkError){return retryWithRecoveryMarker();}
            if(staffResult.code==401)return Result.failure();
            if(staffResult.code==403)return Result.success();
            if(staffResult.code<200||staffResult.code>=300)return staffResult.code>=500||staffResult.code==429?Result.retry():Result.success();
            JSONObject staffEnvelope=parse(staffResult.body);
            JSONObject staffProfile=staffEnvelope.optJSONObject("profile");
            if(staffProfile==null||!"approved".equalsIgnoreCase(staffEnvelope.optString("application_status","")))return Result.success();
            store.saveCache("staff_profile",staffEnvelope);
            String role=staffProfile.optString("role","");
            if("game_only".equalsIgnoreCase(role))return Result.success();
            if(!"owner".equalsIgnoreCase(role)&&!staffProfile.optBoolean("permissions_owner_confirmed",false))return Result.success();
            List<OfflineStore.Pending> pending = store.getPending();
            for (OfflineStore.Pending item : pending) {
                JSONObject body = prepareBody(item);
                if (body == null) {
                    store.setMutationError(item.id, "This entry is waiting for an earlier product to finish syncing.");
                    return Result.success();
                }
                // Keep the captured location encrypted in the outbox; send it only after
                // the business mutation has been accepted by the Official API.
                JSONObject actionLocationAudit=body.optJSONObject("_pt_location_audit");
                body.remove("_pt_location_audit");
                HttpResult result;
                try {
                    result = request("/api/data?type=" + item.type, "POST", body.toString(), cookie, session);
                } catch (Exception networkError) {
                    return retryWithRecoveryMarker();
                }

                if (result.code == 401) {
                    store.setMutationError(item.id, "Your PRIME TRADE sign-in expired. Connect to the internet and sign in again.");
                    return Result.failure();
                }
                if (result.code >= 500 || result.code == 408 || result.code == 429) return retryWithRecoveryMarker();
                if (result.code < 200 || result.code >= 300) {
                    JSONObject error = parseError(result.body);
                    store.setMutationError(item.id, error.optString("error", "The Official server rejected this entry (" + result.code + ")."));
                    return Result.success();
                }

                JSONObject response = parse(result.body);
                String serverId = null;
                if ("stock".equals(item.type)) {
                    if (!response.optBoolean("ok", false)
                            || !response.has("stock_quantity")
                            || !Double.isFinite(response.optDouble("stock_quantity", Double.NaN))) {
                        // Keep the outbox item. A 2xx response without the documented
                        // acknowledgement must never delete a locally saved stock movement.
                        return retryWithRecoveryMarker();
                    }
                } else {
                    JSONObject row = response.optJSONObject("row");
                    long id = row == null ? 0L : row.optLong("id", 0L);
                    if (id <= 0L) {
                        // Server writes are idempotent by client_mutation_id, so a retry is safe.
                        return retryWithRecoveryMarker();
                    }
                    serverId = String.valueOf(id);
                }
                if(actionLocationAudit!=null){
                    try{
                        actionLocationAudit.put("action","record_activity");
                        if(serverId!=null&&!serverId.isEmpty())actionLocationAudit.put("entity_id",serverId);
                        HttpResult auditResult=request("/api/staff/login-location","POST",
                                actionLocationAudit.toString(),cookie,session);
                        if(auditResult.code>=500||auditResult.code==408||auditResult.code==429)
                            return retryWithRecoveryMarker();
                        if(auditResult.code<200||auditResult.code>=300){
                            store.setMutationError(item.id,
                                    "Business record saved, but its GPS audit stamp could not be recorded ("+auditResult.code+"). Reconnect, review location permission and retry.");
                            return Result.success();
                        }
                    }catch(Exception auditNetworkError){
                        return retryWithRecoveryMarker();
                    }
                }
                store.markSynced(item, serverId);
            }

            String[] types = {"customers","products","invoices","payments","expenses","stock"};
            for (String type : types) {
                try {
                    HttpResult result = request("/api/data?type=" + type, "GET", null, cookie, session);
                    if (result.code == 401) return Result.failure();
                    if (result.code == 403) {
                        JSONObject empty = new JSONObject();
                        empty.put("rows", new JSONArray());
                        store.saveCache(type, empty);
                        continue;
                    }
                    if (result.code < 200 || result.code >= 300) return result.code >= 500 ? Result.retry() : Result.success();
                    store.saveCache(type, parse(result.body));
                } catch (Exception networkError) {
                    return retryWithRecoveryMarker();
                }
            }

            try {
                HttpResult suppliers = request("/api/suppliers", "GET", null, cookie, session);
                if (suppliers.code == 401) return Result.failure();
                if (suppliers.code == 403) {
                    JSONObject empty = new JSONObject();
                    empty.put("suppliers", new JSONArray());
                    empty.put("bills", new JSONArray());
                    empty.put("payments", new JSONArray());
                    empty.put("finance_access", false);
                    store.saveCache("supplier_management", empty);
                } else if (suppliers.code >= 200 && suppliers.code < 300) {
                    store.saveCache("supplier_management", parse(suppliers.body));
                } else {
                    return suppliers.code >= 500 || suppliers.code == 429 ? Result.retry() : Result.success();
                }
            } catch (Exception networkError) {
                return retryWithRecoveryMarker();
            }

            try {
                HttpResult profile = request("/api/profile", "GET", null, cookie, session);
                if (profile.code >= 200 && profile.code < 300) store.saveCache("profile", parse(profile.body));
                else if (profile.code == 401) return Result.failure();
            } catch (Exception ignored) { return retryWithRecoveryMarker(); }

            try {
                HttpResult summary = request("/api/summary", "GET", null, cookie, session);
                if (summary.code >= 200 && summary.code < 300) store.saveCache("summary", parse(summary.body));
            } catch (Exception ignored) { /* Cached business rows still remain usable. */ }

            android.content.SharedPreferences syncPrefs=getApplicationContext()
                    .getSharedPreferences("prime_trade_secure_settings",Context.MODE_PRIVATE);
            if(syncPrefs.getBoolean("pt_sync_recovery_pending",false)){
                JSONObject recoveredEvent=new JSONObject();
                try{
                    recoveredEvent.put("event_id",java.util.UUID.randomUUID().toString());
                    recoveredEvent.put("event_type","client_sync_recovered");
                    recoveredEvent.put("error_code","ANDROID_OFFLINE_SYNC_RECOVERED");
                    recoveredEvent.put("platform","Android APK");
                    recoveredEvent.put("app_version",BuildConfig.VERSION_NAME);
                    HttpResult telemetry=request("/api/staff/client-health","POST",recoveredEvent.toString(),cookie,session);
                    if(telemetry.code>=200&&telemetry.code<300){
                        syncPrefs.edit().remove("pt_sync_recovery_pending").apply();
                    }
                }catch(Exception telemetryError){
                    // Business sync has succeeded. A missing telemetry event must not
                    // turn a successful financial sync into a failed worker run.
                }
            }
            return Result.success();
        } catch (Exception e) {
            return retryWithRecoveryMarker();
        } finally {
            store.close();
        }
    }

    private boolean hasValidatedInternet() {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network active = manager.getActiveNetwork();
            NetworkCapabilities capabilities = active == null ? null : manager.getNetworkCapabilities(active);
            return capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception error) {
            // Fail closed for captive portals and indeterminate connectivity.
            return false;
        }
    }

    private JSONObject prepareBody(OfflineStore.Pending item) throws Exception {
        JSONObject body = new JSONObject(item.body.toString());
        if ("invoices".equals(item.type)) {
            JSONArray items = body.optJSONArray("items");
            if (items != null) {
                JSONArray mapped = new JSONArray();
                for (int i=0;i<items.length();i++) {
                    JSONObject line = new JSONObject(items.getJSONObject(i).toString());
                    long productId = line.optLong("product_id", 0);
                    if (productId < 0) {
                        String serverId = store.mappedId("products", String.valueOf(productId));
                        if (serverId == null) return null;
                        line.put("product_id", Long.parseLong(serverId));
                    }
                    mapped.put(line);
                }
                body.put("items", mapped);
            }
        } else if ("stock".equals(item.type)) {
            long productId = body.optLong("product_id", 0);
            if (productId < 0) {
                String serverId = store.mappedId("products", String.valueOf(productId));
                if (serverId == null) return null;
                body.put("product_id", Long.parseLong(serverId));
            }
        }
        return body;
    }

    private HttpResult request(String path, String method, String body, String cookie, String session) throws Exception {
        HttpURLConnection connection = OfficialHttp.open(BASE + path);
        try {
            connection.setRequestMethod(method);
            connection.setRequestProperty("Cookie", cookie);
            connection.setRequestProperty("x-pt-session", session);
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                if (bytes.length > 2 * 1024 * 1024) {
                    throw new IllegalArgumentException("The queued request exceeded the safe upload size.");
                }
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = connection.getResponseCode();
            String response = OfficialHttp.readBody(connection, OfficialHttp.MAX_API_RESPONSE_BYTES);
            return new HttpResult(code, response);
        } finally {
            connection.disconnect();
        }
    }

    private JSONObject parse(String text) throws org.json.JSONException {
        return OfficialHttp.parseJson(text);
    }

    private JSONObject parseError(String text) {
        try { return OfficialHttp.parseJson(text); }
        catch (Exception ignored) { return new JSONObject(); }
    }

    private static final class HttpResult {
        final int code;
        final String body;
        HttpResult(int c, String b) { code=c; body=b; }
    }
}
