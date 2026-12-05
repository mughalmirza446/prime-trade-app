package com.primetrade.official;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Central HTTPS boundary for all native PRIME TRADE API traffic. */
final class OfficialHttp {
    private static final String HOST = "prime-trade-v14.hatchable.site";
    static final int MAX_API_RESPONSE_BYTES = 8 * 1024 * 1024;

    private OfficialHttp() {}

    static HttpURLConnection open(String address) throws IOException {
        URL endpoint = new URL(address);
        int port = endpoint.getPort();
        if (!"https".equalsIgnoreCase(endpoint.getProtocol())
                || !HOST.equalsIgnoreCase(endpoint.getHost())
                || (port != -1 && port != 443)
                || endpoint.getUserInfo() != null
                || endpoint.getRef() != null
                || endpoint.getPath() == null
                || !endpoint.getPath().startsWith("/api/")) {
            throw new SecurityException("Blocked a request outside the PRIME TRADE Official API origin.");
        }

        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json");
        return connection;
    }

    static String readBody(HttpURLConnection connection, int maxBytes) throws IOException {
        InputStream input = null;
        try {
            int status = connection.getResponseCode();
            input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        } catch (IOException responseError) {
            input = connection.getErrorStream();
            if (input == null) throw responseError;
        }
        if (input == null) return "";

        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            int total = 0;
            while ((count = stream.read(buffer)) != -1) {
                total += count;
                if (total > maxBytes) {
                    throw new IOException("The Official response exceeded the safe size limit.");
                }
                output.write(buffer, 0, count);
            }
            return output.toString("UTF-8");
        }
    }

    static JSONObject parseJson(String body) throws JSONException {
        if (body == null || body.trim().isEmpty()) {
            throw new JSONException("The Official server returned an empty response.");
        }
        return new JSONObject(body);
    }

    static String safeErrorMessage(String body, int status) {
        String fallback = "Official server rejected the request (" + status + ").";
        try {
            return parseJson(body).optString("error", fallback);
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
