package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;

/**
 * Checks only the public PRIME TRADE GitHub release feed.
 * It accepts only the official package and a release APK attached to GitHub Releases.
 */
public final class AppUpdateManager {
    private static final String RELEASE_API =
            "https://api.github.com/repos/mughalmirza446/prime-trade-app/releases/latest";
    private static final String PREFS = "pt_app_update_state";
    private static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;

    private AppUpdateManager() { }

    public interface Callback {
        void complete(UpdateInfo info, String error);
    }

    public static final class UpdateInfo {
        public final String packageName;
        public final String versionName;
        public final String apkUrl;
        public final String releaseUrl;
        public final String releaseNotes;
        public final String status;
        public final String apkSha256;
        public final long versionCode;
        public final long currentVersionCode;
        public final long minimumVersionCode;
        public final boolean available;
        public final boolean mandatory;
        public final long checkedAt;

        UpdateInfo(String packageName, String versionName, String apkUrl, String releaseUrl,
                   String releaseNotes, String status, String apkSha256, long versionCode, long currentVersionCode,
                   long minimumVersionCode, boolean available, boolean mandatory, long checkedAt) {
            this.packageName = packageName;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.releaseUrl = releaseUrl;
            this.releaseNotes = releaseNotes;
            this.status = status;
            this.apkSha256 = apkSha256;
            this.versionCode = versionCode;
            this.currentVersionCode = currentVersionCode;
            this.minimumVersionCode = minimumVersionCode;
            this.available = available;
            this.mandatory = mandatory;
            this.checkedAt = checkedAt;
        }
    }

    public static void check(Context context, boolean force, Callback callback) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long lastCheck = prefs.getLong("last_check_ms", 0L);
        String cachedRelease = prefs.getString("latest_release_json", "");

        if (!force && lastCheck > 0L && now - lastCheck < CHECK_INTERVAL_MS) {
            if (!cachedRelease.isEmpty()) {
                try {
                    UpdateInfo cached = parse(app, new JSONObject(cachedRelease), lastCheck);
                    deliver(callback, cached, null);
                } catch (Exception error) {
                    deliver(callback, null, "Saved update information could not be read. Check again.");
                }
            } else {
                deliver(callback, null, "No public signed release has been checked yet. Tap Check for updates.");
            }
            return;
        }

        Thread worker = new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL endpoint = new URL(RELEASE_API);
                if (!"https".equalsIgnoreCase(endpoint.getProtocol())
                        || !"api.github.com".equalsIgnoreCase(endpoint.getHost())) {
                    throw new IllegalArgumentException("The update server address is not trusted.");
                }
                connection = (HttpURLConnection) endpoint.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(15000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "PRIME-TRADE-Android-Updater");
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                int code = connection.getResponseCode();
                if (code == 404) {
                    deliver(callback, null, "No official signed PRIME TRADE release has been published yet.");
                    return;
                }
                if (code != 200) throw new IllegalStateException("Update server returned HTTP " + code + ".");
                byte[] bytes;
                try (java.io.InputStream input = connection.getInputStream();
                     java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (output.size() + count > 1024 * 1024) {
                            throw new IllegalStateException("Update metadata is unexpectedly large.");
                        }
                        output.write(buffer, 0, count);
                    }
                    bytes = output.toByteArray();
                }
                String raw = new String(bytes, StandardCharsets.UTF_8);
                JSONObject release = new JSONObject(raw);
                UpdateInfo info = parse(app, release, System.currentTimeMillis());
                prefs.edit().putLong("last_check_ms", System.currentTimeMillis())
                        .putString("latest_release_json", raw).apply();
                deliver(callback, info, null);
            } catch (Exception error) {
                String message = error.getMessage();
                // Keep an already verified release policy available while offline.
                // This prevents a required update from disappearing when the network drops.
                if (!cachedRelease.isEmpty()) {
                    try {
                        UpdateInfo cached = parse(app, new JSONObject(cachedRelease), lastCheck);
                        deliver(callback, cached, null);
                        return;
                    } catch (Exception ignored) { }
                }
                deliver(callback, null, message == null ? "Could not check PRIME TRADE updates." : message);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "pt-app-update-check");
        worker.setDaemon(true);
        worker.start();
    }

    private static UpdateInfo parse(Context context, JSONObject release, long checkedAt) throws Exception {
        String body = release.optString("body", "");
        String packageName = metadata(body, "PT_PACKAGE");
        String versionName = metadata(body, "PT_VERSION_NAME");
        String codeValue = metadata(body, "PT_VERSION_CODE");
        String minimumCodeValue = metadata(body, "PT_MIN_SUPPORTED_VERSION_CODE");
        String notes = metadata(body, "PT_RELEASE_NOTES");
        String apkSha256 = metadata(body, "PT_APK_SHA256");
        boolean checksumValid = apkSha256.matches("(?i)[0-9a-f]{64}");
        if (versionName.isEmpty()) versionName = release.optString("tag_name", "").replaceFirst("^v", "");
        long versionCode;
        try { versionCode = Long.parseLong(codeValue); }
        catch (Exception ignored) { versionCode = 0L; }
        long minimumVersionCode;
        try { minimumVersionCode = Long.parseLong(minimumCodeValue); }
        catch (Exception ignored) { minimumVersionCode = 0L; }

        String rawReleaseUrl = release.optString("html_url", "");
        String releaseUrl = isTrustedReleasePage(rawReleaseUrl) ? rawReleaseUrl : "";
        String apkUrl = "";
        JSONArray assets = release.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String label = asset.optString("label", "");
                String candidate = asset.optString("browser_download_url", "");
                // GitHub's release upload can retain the local filename (app-release.apk)
                // and store the friendly PRIME TRADE filename in the asset label.
                if (isOfficialApkAsset(name, label) && trustedReleaseAsset(candidate)) {
                    apkUrl = candidate;
                    break;
                }
            }
        }

        PackageInfo installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        long currentCode = Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode;
        boolean packageMatches = !packageName.isEmpty() && packageName.equals(context.getPackageName());
        boolean versionNewer = versionCode > currentCode;
        boolean available = packageMatches && versionNewer && !apkUrl.isEmpty() && checksumValid && !releaseUrl.isEmpty();
        boolean mandatory = available && isMandatoryVersion(minimumVersionCode, currentCode);
        String status;
        if (!packageMatches) {
            status = "This test or older package build cannot use production update metadata. Open the official release page manually.";
        } else if (versionCode <= 0L) {
            status = "The latest release is missing version information. Contact PRIME TRADE support.";
        } else if (!versionNewer) {
            status = "You are using the latest PRIME TRADE version.";
        } else if (apkUrl.isEmpty()) {
            status = "A new release exists, but its signed APK is not attached yet.";
        } else if (!checksumValid) {
            status = "The release APK is missing a valid SHA-256 checksum. Download blocked for safety.";
        } else if (releaseUrl.isEmpty()) {
            status = "The release link is not an official PRIME TRADE GitHub release page.";
        } else if (mandatory) {
            status = "A mandatory PRIME TRADE update is available. Install version " + versionName + " before continuing.";
        } else {
            status = "A new PRIME TRADE update is available. Review it on the official GitHub release page.";
        }
        if (notes.isEmpty()) notes = "Official PRIME TRADE Android update.";
        return new UpdateInfo(packageName, versionName, apkUrl, releaseUrl,
                notes, status, apkSha256, versionCode, currentCode, minimumVersionCode,
                available, mandatory, checkedAt);
    }

    static boolean isMandatoryVersion(long minimumVersionCode, long installedVersionCode) {
        return minimumVersionCode > 0L && installedVersionCode < minimumVersionCode;
    }

    static boolean isTrustedReleasePage(String raw) {
        try {
            URL url = new URL(raw);
            return "https".equalsIgnoreCase(url.getProtocol())
                    && "github.com".equalsIgnoreCase(url.getHost())
                    && url.getPath().matches("/mughalmirza446/prime-trade-app/releases/tag/[^/]+");
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean isOfficialApkAsset(String assetName, String assetLabel) {
        return isOfficialApkName(assetName) || isOfficialApkName(assetLabel);
    }

    private static boolean isOfficialApkName(String value) {
        return value != null && value.startsWith("PRIME_TRADE_Official_") && value.endsWith(".apk");
    }

    private static String metadata(String body, String key) {
        if (body == null || key == null) return "";
        String prefix = key + "=";
        for (String line : body.split("\\r?\\n")) {
            String value = line.trim();
            if (value.startsWith(prefix)) return value.substring(prefix.length()).trim();
        }
        return "";
    }

    private static boolean trustedReleaseAsset(String raw) {
        try {
            URL url = new URL(raw);
            return "https".equalsIgnoreCase(url.getProtocol())
                    && "github.com".equalsIgnoreCase(url.getHost())
                    && url.getPath().contains("/releases/download/");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void deliver(Callback callback, UpdateInfo info, String error) {
        if (callback == null) return;
        new Handler(Looper.getMainLooper()).post(() -> callback.complete(info, error));
    }
}
