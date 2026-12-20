package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Encrypted, offline-first device adapter for the shared PRIME TRADE Game Memory Unit. */
public final class PrimeGameMemoryStore {
    private static final String PREFS = "pt_game_memory_unit_v1";
    private static final String PENDING = "pending_v1";
    private static final String REVISIONS = "revisions_v1";
    private static final String REMOTE = "remote_states_v1";
    private static final String DEVICE = "device_id_v1";

    private PrimeGameMemoryStore() {}

    public static void capture(Context context, String nativeCode) {
        if (context == null) return;
        String code = canonicalCode(nativeCode);
        if (code.isEmpty()) return;
        try {
            JSONObject pending = read(PENDING, context);
            JSONObject previous = pending.optJSONObject(code);
            if (previous != null && previous.optBoolean("conflict", false)) return;

            JSONObject remoteMap = read(REMOTE, context);
            JSONObject state = new JSONObject(remoteMap.optString(code, "{}"));
            JSONObject progress = state.optJSONObject("progress");
            if (progress == null) progress = new JSONObject();
            JSONObject best = progress.optJSONObject("best");
            if (best == null) best = new JSONObject();

            JSONObject nativePreferences = captureNativePreferences(context, nativeCode, code);
            state.put("memory_schema", "prime-trade-game-memory-v1");
            state.put("native_game_code", nativeCode);
            state.put("native_preferences", nativePreferences);
            state.put("progress", progress);
            state.put("active_game", code);

            int bestScore = bestScore(nativePreferences);
            if (bestScore >= 0) best.put(code, Math.max(best.optInt(code, 0), bestScore));
            progress.put("best", best);

            int level = unlockedLevel(nativePreferences);
            putProgressLevel(progress, code, level);

            String serialized = state.toString();
            if (serialized.length() > 56000) {
                state.remove("runtime_state");
                state.put("runtime_state_omitted_for_size", true);
                serialized = state.toString();
            }
            if (serialized.length() > 60000) return;

            JSONObject checkpoint = previous == null ? new JSONObject() : new JSONObject(previous.toString());
            if (previous == null) {
                JSONObject revisions = read(REVISIONS, context);
                checkpoint.put("event_id", UUID.randomUUID().toString());
                checkpoint.put("expected_revision", Math.max(0, revisions.optLong(code, 0L)));
                checkpoint.put("created_at", System.currentTimeMillis());
            }
            checkpoint.put("game_code", code);
            checkpoint.put("schema_version", 1);
            checkpoint.put("source_platform", "android");
            checkpoint.put("device_id", deviceId(context));
            checkpoint.put("state", state);
            checkpoint.put("updated_at", System.currentTimeMillis());
            checkpoint.remove("conflict");
            pending.put(code, checkpoint);
            write(PENDING, pending, context);
        } catch (Exception error) {
            android.util.Log.w("PRIME TRADE", "Game Memory local checkpoint could not be written.", error);
        }
    }

    static JSONArray pending(Context context) {
        JSONObject data = read(PENDING, context);
        JSONArray items = new JSONArray();
        java.util.Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject item = data.optJSONObject(key);
            if (item != null && !item.optBoolean("conflict", false)) items.put(item);
        }
        return items;
    }

    static void acknowledge(Context context, String gameCode, long revision, JSONObject state) {
        try {
            String code = canonicalCode(gameCode);
            JSONObject revisions = read(REVISIONS, context);
            revisions.put(code, Math.max(0, revision));
            write(REVISIONS, revisions, context);
            JSONObject pending = read(PENDING, context);
            pending.remove(code);
            write(PENDING, pending, context);
            if (state != null) {
                JSONObject remote = read(REMOTE, context);
                remote.put(code, state);
                write(REMOTE, remote, context);
            }
        } catch (Exception error) {
            android.util.Log.w("PRIME TRADE", "Game Memory acknowledgement could not be stored.", error);
        }
    }

    static void markConflict(Context context, String gameCode, JSONObject details) {
        String code = canonicalCode(gameCode);
        JSONObject pending = read(PENDING, context);
        JSONObject item = pending.optJSONObject(code);
        if (item == null) return;
        try {
            item.put("conflict", true);
            item.put("conflict_at", System.currentTimeMillis());
            if (details != null) item.put("conflict_details", details);
            pending.put(code, item);
            write(PENDING, pending, context);
        } catch (Exception ignored) { }
    }

    static void applyRemoteSnapshots(Context context, JSONArray rows) {
        if (context == null || rows == null) return;
        try {
            JSONObject pending = read(PENDING, context);
            JSONObject revisions = read(REVISIONS, context);
            JSONObject remoteMap = read(REMOTE, context);
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String code = canonicalCode(row.optString("game_code", ""));
                if (code.isEmpty()) continue;
                JSONObject state = row.optJSONObject("state");
                if (state == null) state = new JSONObject();
                remoteMap.put(code, state);
                if (pending.has(code)) continue; // Never replace an unacknowledged local checkpoint.
                revisions.put(code, Math.max(0, row.optLong("revision", 0L)));
                applyNativePreferences(context, state.optJSONObject("native_preferences"));
                applyWebProgress(context, code, state.optJSONObject("progress"));
            }
            write(REVISIONS, revisions, context);
            write(REMOTE, remoteMap, context);
        } catch (Exception error) {
            android.util.Log.w("PRIME TRADE", "Remote Game Memory snapshot could not be applied.", error);
        }
    }

    private static JSONObject captureNativePreferences(Context context, String nativeCode, String canonical) throws Exception {
        JSONObject result = new JSONObject();
        String primary = primaryPreferences(canonical);
        if (!primary.isEmpty()) {
            result.put("primary_file", primary);
            result.put("primary_values", readPreferenceValues(context, primary, ""));
        }
        JSONArray shared = new JSONArray();
        String prefix = nativeCode + "_";
        if (usesNewGamesStore(canonical)) {
            JSONObject entry = new JSONObject();
            entry.put("file", "pt_new_native_games_v1");
            entry.put("prefix", prefix);
            entry.put("values", readPreferenceValues(context, "pt_new_native_games_v1", prefix));
            shared.put(entry);
        }
        if (usesExpandedGamesStore(canonical)) {
            JSONObject entry = new JSONObject();
            entry.put("file", "pt_expanded_game_progress_v1");
            entry.put("prefix", prefix);
            entry.put("values", readPreferenceValues(context, "pt_expanded_game_progress_v1", prefix));
            shared.put(entry);
        }
        result.put("shared_files", shared);
        return result;
    }

    private static JSONObject readPreferenceValues(Context context, String file, String prefix) throws Exception {
        SharedPreferences preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            String key = entry.getKey();
            if (key == null || (!prefix.isEmpty() && !key.startsWith(prefix))) continue;
            Object value = entry.getValue();
            if (value instanceof Set) {
                JSONArray array = new JSONArray();
                for (Object item : (Set<?>) value) array.put(String.valueOf(item));
                values.put(key, array);
            } else if (value instanceof String || value instanceof Integer || value instanceof Long
                    || value instanceof Boolean || value instanceof Float || value instanceof Double) {
                values.put(key, value);
            }
        }
        return values;
    }

    private static void applyNativePreferences(Context context, JSONObject snapshot) {
        if (snapshot == null) return;
        String primary = snapshot.optString("primary_file", "");
        applyValues(context, primary, snapshot.optJSONObject("primary_values"));
        JSONArray shared = snapshot.optJSONArray("shared_files");
        if (shared != null) {
            for (int i = 0; i < shared.length(); i++) {
                JSONObject entry = shared.optJSONObject(i);
                if (entry != null) applyValues(context, entry.optString("file", ""), entry.optJSONObject("values"));
            }
        }
    }

    private static void applyValues(Context context, String file, JSONObject remoteValues) {
        if (file == null || file.isEmpty() || remoteValues == null) return;
        SharedPreferences preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = preferences.edit();
        java.util.Iterator<String> keys = remoteValues.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object remote = remoteValues.opt(key);
            Object local = preferences.getAll().get(key);
            try {
                if (remote instanceof Number) {
                    long rv = ((Number) remote).longValue();
                    long lv = local instanceof Number ? ((Number) local).longValue() : 0L;
                    long chosen;
                    if (key.toLowerCase(java.util.Locale.ROOT).contains("best_moves")) {
                        chosen = lv <= 0 ? rv : rv <= 0 ? lv : Math.min(lv, rv);
                    } else if (isProgressKey(key)) {
                        chosen = Math.max(lv, rv);
                    } else {
                        chosen = rv;
                    }
                    if (remote instanceof Integer) editor.putInt(key, (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, chosen)));
                    else if (remote instanceof Long) editor.putLong(key, chosen);
                    else editor.putFloat(key, (float) chosen);
                } else if (remote instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) remote || (local instanceof Boolean && (Boolean) local));
                } else if (remote instanceof JSONArray) {
                    java.util.HashSet<String> values = new java.util.HashSet<>();
                    JSONArray array = (JSONArray) remote;
                    for (int i = 0; i < array.length(); i++) values.add(array.optString(i));
                    editor.putStringSet(key, values);
                } else if (remote instanceof String) {
                    String value = (String) remote;
                    editor.putString(key, value.isEmpty() && local instanceof String ? (String) local : value);
                }
            } catch (Exception ignored) { }
        }
        editor.apply();
    }

    private static void applyWebProgress(Context context, String code, JSONObject progress) {
        if (progress == null) return;
        JSONObject best = progress.optJSONObject("best");
        int bestScore = best == null ? 0 : best.optInt(code, 0);
        String nativeCode = nativeCodeForCanonical(code);
        String primary = primaryPreferences(code);
        if (!primary.isEmpty()) {
            SharedPreferences p = context.getSharedPreferences(primary, Context.MODE_PRIVATE);
            SharedPreferences.Editor e = p.edit();
            if (bestScore > 0 && p.getInt("best_score", 0) < bestScore) e.putInt("best_score", bestScore);
            String levelKey = primaryLevelKey(code);
            if (!levelKey.isEmpty()) {
                int remoteLevel = progressLevel(progress, code);
                if (remoteLevel > 0) e.putInt(levelKey, Math.max(p.getInt(levelKey, 1), remoteLevel));
            }
            e.apply();
        }
        if (usesNewGamesStore(code) || usesExpandedGamesStore(code)) {
            String file = usesNewGamesStore(code) ? "pt_new_native_games_v1" : "pt_expanded_game_progress_v1";
            SharedPreferences p = context.getSharedPreferences(file, Context.MODE_PRIVATE);
            SharedPreferences.Editor e = p.edit();
            if (bestScore > 0) e.putInt(nativeCode + "_best", Math.max(p.getInt(nativeCode + "_best", 0), bestScore));
            int remoteLevel = progressLevel(progress, code);
            if (remoteLevel > 0) {
                e.putInt(nativeCode + "_level", Math.max(p.getInt(nativeCode + "_level", 1), remoteLevel));
                e.putInt(nativeCode + "_unlocked", Math.max(p.getInt(nativeCode + "_unlocked", 1), remoteLevel));
            }
            e.apply();
        }
    }

    private static int bestScore(JSONObject nativePreferences) {
        if (nativePreferences == null) return -1;
        int best = -1;
        JSONObject primary = nativePreferences.optJSONObject("primary_values");
        if (primary != null) {
            best = Math.max(best, primary.optInt("best_score", -1));
            java.util.Iterator<String> keys = primary.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key.toLowerCase(java.util.Locale.ROOT).contains("best_score")) best = Math.max(best, primary.optInt(key, -1));
            }
        }
        JSONArray shared = nativePreferences.optJSONArray("shared_files");
        if (shared != null) {
            for (int i = 0; i < shared.length(); i++) {
                JSONObject values = shared.optJSONObject(i) == null ? null : shared.optJSONObject(i).optJSONObject("values");
                if (values == null) continue;
                java.util.Iterator<String> keys = values.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (key.endsWith("_best")) best = Math.max(best, values.optInt(key, -1));
                }
            }
        }
        return best;
    }

    private static int unlockedLevel(JSONObject nativePreferences) {
        if (nativePreferences == null) return 0;
        JSONObject primary = nativePreferences.optJSONObject("primary_values");
        if (primary != null) {
            int value = Math.max(primary.optInt("unlocked_level", 0), primary.optInt("ai_highest_unlocked", 0));
            if (value > 0) return value;
        }
        JSONArray shared = nativePreferences.optJSONArray("shared_files");
        if (shared != null) for (int i = 0; i < shared.length(); i++) {
            JSONObject item = shared.optJSONObject(i);
            JSONObject values = item == null ? null : item.optJSONObject("values");
            if (values == null) continue;
            int max = 0;
            java.util.Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key.endsWith("_level") || key.endsWith("_unlocked")) max = Math.max(max, values.optInt(key, 0));
            }
            if (max > 0) return max;
        }
        return 0;
    }

    private static void putProgressLevel(JSONObject progress, String code, int level) throws Exception {
        if (level <= 0) return;
        String key = null;
        switch (code) {
            case "snake": key = "snakeLevel"; break;
            case "word": key = "wordLevel"; break;
            case "chess": key = "chessHighest"; break;
            case "sudoku": key = "sudokuHighest"; break;
            case "tictactoe": key = "tictactoeLevel"; break;
            case "mines": key = "minesLevel"; break;
            case "lights": key = "lightsLevel"; break;
            case "snooker": key = "snookerLevel"; break;
            case "racing": key = "racingLevel"; break;
            default: break;
        }
        if (key != null) progress.put(key, Math.max(progress.optInt(key, 1), level));
    }

    private static int progressLevel(JSONObject progress, String code) {
        String key;
        switch (code) {
            case "snake": key = "snakeLevel"; break;
            case "word": key = "wordLevel"; break;
            case "chess": key = "chessHighest"; break;
            case "sudoku": key = "sudokuHighest"; break;
            case "tictactoe": key = "tictactoeLevel"; break;
            case "mines": key = "minesLevel"; break;
            case "lights": key = "lightsLevel"; break;
            case "snooker": key = "snookerLevel"; break;
            case "racing": key = "racingLevel"; break;
            default: return 0;
        }
        return Math.max(0, progress.optInt(key, 0));
    }

    private static boolean isProgressKey(String key) {
        String value = key.toLowerCase(java.util.Locale.ROOT);
        return value.contains("score") || value.contains("level") || value.contains("unlocked");
    }

    private static String primaryLevelKey(String code) {
        switch (code) {
            case "block": case "sort": case "word": return "unlocked_level";
            case "chess": return "ai_highest_unlocked";
            default: return "";
        }
    }

    private static String primaryPreferences(String code) {
        switch (code) {
            case "snake": return "prime_snake_local_game";
            case "block": return "prime_block_puzzle_v1";
            case "sort": return "prime_sort_puzzle_v1";
            case "word": return "prime_word_connect_v1";
            case "chess": return "prime_chess_v1";
            case "reflex": return "prime_tap_rush_local_game";
            default: return "";
        }
    }

    private static boolean usesNewGamesStore(String code) {
        return "tictactoe".equals(code) || "mines".equals(code) || "lights".equals(code);
    }

    private static boolean usesExpandedGamesStore(String code) {
        return "merge".equals(code) || "memory".equals(code) || "sudoku".equals(code)
                || "tetris".equals(code) || "connect".equals(code) || "checkers".equals(code)
                || "snooker".equals(code) || "racing".equals(code);
    }

    private static String canonicalCode(String nativeCode) {
        if (nativeCode == null) return "";
        switch (nativeCode) {
            case "snake": return "snake";
            case "block": return "block";
            case "sort": return "sort";
            case "word": return "word";
            case "chess": return "chess";
            case "tictactoe": return "tictactoe";
            case "mines": return "mines";
            case "lights": return "lights";
            case "reflex": return "reflex";
            case "merge": return "merge";
            case "memory": return "memory";
            case "sudoku": return "sudoku";
            case "tetris": return "tetris";
            case "connect": return "connect";
            case "checkers": return "checkers";
            case "snooker": return "snooker";
            case "racing": return "racing";
            case "snooker_pro": return "snooker";
            case "car_racing_pro": return "racing";
            case "prime_snake": return "snake";
            case "block_puzzle": return "block";
            case "sort_puzzle": return "sort";
            case "word_connect": return "word";
            case "chess_pro": return "chess";
            case "minesweeper": return "mines";
            case "lights_out": return "lights";
            case "tap_rush_reflex": return "reflex";
            case "merge_2048": return "merge";
            case "memory_match": return "memory";
            case "tetris_pro": return "tetris";
            case "connect_four": return "connect";
            case "checkers_pro": return "checkers";
            default: return "";
        }
    }

    private static String nativeCodeForCanonical(String code) {
        switch (code) {
            case "snake": return "prime_snake";
            case "block": return "block_puzzle";
            case "sort": return "sort_puzzle";
            case "word": return "word_connect";
            case "chess": return "chess_pro";
            case "tictactoe": return "tictactoe";
            case "mines": return "minesweeper";
            case "lights": return "lights_out";
            case "reflex": return "tap_rush_reflex";
            case "merge": return "merge_2048";
            case "memory": return "memory_match";
            case "sudoku": return "sudoku";
            case "tetris": return "tetris_pro";
            case "connect": return "connect_four";
            case "checkers": return "checkers_pro";
            case "snooker": return "snooker";
            case "racing": return "racing";
            default: return code;
        }
    }

    private static String deviceId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = prefs.getString(DEVICE, "");
        if (id.length() >= 16) return id;
        id = UUID.randomUUID().toString();
        prefs.edit().putString(DEVICE, id).apply();
        return id;
    }

    private static JSONObject read(String key, Context context) {
        try {
            String encrypted = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, "");
            String value = LocalDataCipher.decrypt(encrypted);
            return value == null || value.isEmpty() ? new JSONObject() : new JSONObject(value);
        } catch (Exception error) {
            return new JSONObject();
        }
    }

    private static void write(String key, JSONObject value, Context context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(key, LocalDataCipher.encrypt(value.toString())).apply();
        } catch (Exception error) {
            android.util.Log.e("PRIME TRADE", "Could not encrypt Game Memory local store.", error);
        }
    }
}