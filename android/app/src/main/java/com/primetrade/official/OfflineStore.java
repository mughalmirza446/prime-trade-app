package com.primetrade.official;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class OfflineStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "prime_trade_offline.db";
    private static final int DB_VERSION = 2;

    public static final class Pending {
        public final long id;
        public final String mutationId;
        public final String type;
        public final String dataType;
        public final String localId;
        public final JSONObject body;

        Pending(long id, String mutationId, String type, String dataType, String localId, JSONObject body) {
            this.id = id;
            this.mutationId = mutationId;
            this.type = type;
            this.dataType = dataType;
            this.localId = localId;
            this.body = body;
        }
    }

    public OfflineStore(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE api_cache(cache_key TEXT PRIMARY KEY,payload TEXT NOT NULL,updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE pending_mutations(id INTEGER PRIMARY KEY AUTOINCREMENT,mutation_id TEXT NOT NULL UNIQUE,type TEXT NOT NULL,data_type TEXT NOT NULL,local_id TEXT,body TEXT NOT NULL,status TEXT NOT NULL DEFAULT 'pending',last_error TEXT,created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE local_rows(mutation_id TEXT PRIMARY KEY,data_type TEXT NOT NULL,local_id TEXT NOT NULL,row_json TEXT NOT NULL,created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE id_map(entity_type TEXT NOT NULL,local_id TEXT NOT NULL,server_id TEXT NOT NULL,PRIMARY KEY(entity_type,local_id))");
        db.execSQL("CREATE TABLE local_meta(meta_key TEXT PRIMARY KEY,meta_value TEXT NOT NULL)");
        db.execSQL("CREATE INDEX pending_order_idx ON pending_mutations(status,id)");
        db.execSQL("CREATE INDEX local_rows_type_idx ON local_rows(data_type,created_at)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Additive migration: preserve every cached row and pending offline transaction.
        if (oldVersion < 2) {
            encryptColumn(db, "api_cache", "payload");
            encryptColumn(db, "pending_mutations", "body");
            encryptColumn(db, "pending_mutations", "last_error");
            encryptColumn(db, "local_rows", "row_json");
        }
    }

    private void encryptColumn(SQLiteDatabase db, String table, String column) {
        List<String[]> plainRows = new ArrayList<>();
        try (Cursor cursor = db.query(table, new String[]{"rowid", column},
                column + " IS NOT NULL", null, null, null, null)) {
            while (cursor.moveToNext()) {
                String value = cursor.getString(1);
                if (value != null && !LocalDataCipher.isEncrypted(value)) {
                    plainRows.add(new String[]{String.valueOf(cursor.getLong(0)), value});
                }
            }
        }
        for (String[] row : plainRows) {
            ContentValues update = new ContentValues();
            update.put(column, LocalDataCipher.encrypt(row[1]));
            db.update(table, update, "rowid=?", new String[]{row[0]});
        }
    }

    public void saveCache(String key, JSONObject payload) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("cache_key", key);
        values.put("payload", LocalDataCipher.encrypt(payload.toString()));
        values.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict("api_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public JSONObject readCache(String key) {
        try (Cursor c = getReadableDatabase().query("api_cache", new String[]{"payload"},
                "cache_key=?", new String[]{key}, null, null, null, "1")) {
            if (!c.moveToFirst()) return null;
            return new JSONObject(LocalDataCipher.decrypt(c.getString(0)));
        } catch (Exception error) {
            recordIntegrityIssue("cache_" + key);
            return null;
        }
    }

    public long cacheUpdatedAt(String key) {
        try (Cursor c = getReadableDatabase().query("api_cache", new String[]{"updated_at"},
                "cache_key=?", new String[]{key}, null, null, null, "1")) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        } catch (Exception error) {
            recordIntegrityIssue("cache_timestamp_" + key);
            return 0L;
        }
    }

    public String enqueue(String type, String dataType, String localId, JSONObject body, JSONObject localRow) throws Exception {
        String mutationId = UUID.randomUUID().toString();
        body.put("client_mutation_id", mutationId);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues pending = new ContentValues();
            pending.put("mutation_id", mutationId);
            pending.put("type", type);
            pending.put("data_type", dataType);
            pending.put("local_id", localId);
            pending.put("body", LocalDataCipher.encrypt(body.toString()));
            pending.put("status", "pending");
            pending.put("created_at", System.currentTimeMillis());
            db.insertOrThrow("pending_mutations", null, pending);

            if (localRow != null && localId != null) {
                localRow.put("id", Long.parseLong(localId));
                localRow.put("local_pending", true);
                ContentValues row = new ContentValues();
                row.put("mutation_id", mutationId);
                row.put("data_type", dataType);
                row.put("local_id", localId);
                row.put("row_json", LocalDataCipher.encrypt(localRow.toString()));
                row.put("created_at", System.currentTimeMillis());
                db.insertOrThrow("local_rows", null, row);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return mutationId;
    }

    public List<Pending> getPending() {
        List<Pending> items = new ArrayList<>();
        List<Long> unreadable = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("pending_mutations",
                new String[]{"id","mutation_id","type","data_type","local_id","body"},
                "status='pending'", null, null, null, "id ASC")) {
            while (c.moveToNext()) {
                try {
                    items.add(new Pending(c.getLong(0), c.getString(1), c.getString(2),
                            c.getString(3), c.getString(4), new JSONObject(LocalDataCipher.decrypt(c.getString(5)))));
                } catch (Exception error) {
                    // Keep the original encrypted body. Do not silently drop or delete it.
                    unreadable.add(c.getLong(0));
                }
            }
        }
        for (Long id : unreadable) markMutationCorrupt(id);
        return items;
    }

    public void markSynced(Pending pending, String serverId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (pending.localId != null && serverId != null && !serverId.isEmpty()) {
                String entity = entityFor(pending.type);
                if (entity != null) {
                    ContentValues mapping = new ContentValues();
                    mapping.put("entity_type", entity);
                    mapping.put("local_id", pending.localId);
                    mapping.put("server_id", serverId);
                    db.insertWithOnConflict("id_map", null, mapping, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.delete("local_rows", "mutation_id=?", new String[]{pending.mutationId});
            db.delete("pending_mutations", "id=?", new String[]{String.valueOf(pending.id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private String entityFor(String type) {
        if ("products".equals(type)) return "products";
        if ("invoices".equals(type)) return "invoices";
        if ("customers".equals(type)) return "customers";
        if ("expenses".equals(type)) return "expenses";
        if ("payments".equals(type)) return "payments";
        return null;
    }

    public String mappedId(String entityType, String localId) {
        try (Cursor c = getReadableDatabase().query("id_map", new String[]{"server_id"},
                "entity_type=? AND local_id=?", new String[]{entityType, localId}, null, null, null, "1")) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public void setMutationError(long id, String message) {
        ContentValues values = new ContentValues();
        values.put("status", "failed");
        try {
            values.put("last_error", LocalDataCipher.encrypt(
                    message == null ? "The server rejected this entry." : message));
        } catch (Exception encryptionError) {
            // Keep the failure state even if the Keystore key is unavailable.
            recordIntegrityIssue("error_message_key");
        }
        getWritableDatabase().update("pending_mutations", values, "id=?", new String[]{String.valueOf(id)});
        try (Cursor c = getReadableDatabase().query("pending_mutations", new String[]{"mutation_id"},
                "id=?", new String[]{String.valueOf(id)}, null, null, null, "1")) {
            if (c.moveToFirst()) {
                String mutationId = c.getString(0);
                JSONObject local = readLocalRow(mutationId);
                if (local != null) {
                    ContentValues row = new ContentValues();
                    row.put("row_json", LocalDataCipher.encrypt(addError(local, message).toString()));
                    getWritableDatabase().update("local_rows", row, "mutation_id=?", new String[]{mutationId});
                }
            }
        } catch (Exception error) {
            recordIntegrityIssue("local_row_error_update");
        }
    }

    private JSONObject readLocalRow(String mutationId) {
        try (Cursor c = getReadableDatabase().query("local_rows", new String[]{"row_json"},
                "mutation_id=?", new String[]{mutationId}, null, null, null, "1")) {
            return c.moveToFirst() ? new JSONObject(LocalDataCipher.decrypt(c.getString(0))) : new JSONObject();
        } catch (Exception error) {
            recordIntegrityIssue("local_row_" + mutationId);
            return null;
        }
    }

    private JSONObject addError(JSONObject row, String error) {
        try { row.put("sync_error", error == null ? "Sync needs attention." : error); }
        catch (JSONException ignored) { }
        return row;
    }

    public void retryFailed() {
        ContentValues values = new ContentValues();
        values.put("status", "pending");
        values.putNull("last_error");
        // Only ordinary server/network failures are retried. Corrupt records stay quarantined.
        getWritableDatabase().update("pending_mutations", values, "status='failed'", null);
    }

    public int pendingCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM pending_mutations", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Exception error) {
            recordIntegrityIssue("pending_count");
            return -1;
        }
    }

    public int failedCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM pending_mutations WHERE status IN ('failed','corrupt')", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Exception error) {
            recordIntegrityIssue("failed_count");
            return -1;
        }
    }

    public JSONArray rows(String dataType) {
        JSONArray out = new JSONArray();
        JSONObject cached = readCache(dataType);
        JSONArray base = cached == null ? null : cached.optJSONArray("rows");
        if (base != null) for (int i=0;i<base.length();i++) out.put(base.optJSONObject(i));
        List<String> unreadable = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("local_rows", new String[]{"mutation_id","row_json"},
                "data_type=?", new String[]{dataType}, null, null, "created_at ASC")) {
            while (c.moveToNext()) {
                try {
                    out.put(new JSONObject(LocalDataCipher.decrypt(c.getString(1))));
                } catch (Exception error) {
                    unreadable.add(c.getString(0));
                }
            }
        }
        for (String mutationId : unreadable) markMutationCorrupt(mutationId);
        return out;
    }

    public JSONObject findLocalInvoice(String localId) {
        long mutationRowId = -1L;
        try (Cursor c = getReadableDatabase().query("pending_mutations", new String[]{"id","body"},
                "type='invoices' AND local_id=?", new String[]{localId}, null, null, "id DESC", "1")) {
            if (!c.moveToFirst()) return null;
            mutationRowId = c.getLong(0);
            JSONObject body = new JSONObject(LocalDataCipher.decrypt(c.getString(1)));
            JSONArray items = body.optJSONArray("items");
            double subtotal = 0;
            JSONArray receiptItems = new JSONArray();
            if (items != null) for (int i=0;i<items.length();i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                double quantity = item.optDouble("quantity");
                double rate = item.optDouble("unit_price");
                double line = Math.round(quantity*rate*100.0)/100.0;
                subtotal += line;
                JSONObject x = new JSONObject();
                x.put("product_name", item.optString("product_name"));
                x.put("quantity", quantity);
                x.put("unit_price", rate);
                x.put("line_total", line);
                receiptItems.put(x);
            }
            JSONObject invoice = new JSONObject();
            invoice.put("id", Long.parseLong(localId));
            invoice.put("invoice_no", body.optString("invoice_no"));
            invoice.put("customer_name", body.optString("customer_name"));
            invoice.put("invoice_date", body.optString("invoice_date"));
            invoice.put("due_date", body.optString("due_date"));
            invoice.put("subtotal", subtotal);
            invoice.put("discount", body.optDouble("discount"));
            invoice.put("total", Math.max(0, subtotal-body.optDouble("discount")));
            invoice.put("paid_amount", body.optDouble("paid_amount"));
            invoice.put("status", "Pending sync");
            JSONObject result = new JSONObject();
            result.put("invoice", invoice);
            result.put("items", receiptItems);
            result.put("customer", new JSONObject());
            return result;
        } catch (Exception error) {
            if (mutationRowId > 0L) markMutationCorrupt(mutationRowId);
            else recordIntegrityIssue("local_invoice_" + localId);
            return null;
        }
    }

    public long nextLocalId() {
        return -Math.max(System.currentTimeMillis()*1000L + (System.nanoTime()%1000L), 1L);
    }

    public String latestSyncLabel() {
        String[] cacheKeys={"customers","products","invoices","payments","expenses","stock",
                "supplier_management","profile","staff_profile","summary"};
        long when=0L;
        for(String key:cacheKeys)when=Math.max(when,cacheUpdatedAt(key));
        if(when<=0)return "No online snapshot yet";
        return "Last successful data refresh: "+android.text.format.DateFormat.format("dd MMM, hh:mm a",when);
    }

    public String lastError() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT status,last_error FROM pending_mutations WHERE status IN ('failed','corrupt') ORDER BY id LIMIT 1", null)) {
            if (!c.moveToFirst()) return null;
            String status = c.getString(0);
            if ("corrupt".equals(status) || c.isNull(1)) {
                return "An offline record could not be safely decrypted. It has been quarantined and has not been uploaded or deleted.";
            }
            try {
                return LocalDataCipher.decrypt(c.getString(1));
            } catch (Exception error) {
                recordIntegrityIssue("last_error");
                return "Encrypted offline data needs recovery. The original saved record has been retained.";
            }
        } catch (Exception error) {
            recordIntegrityIssue("pending_error_read");
            return "The local error status could not be read safely. No saved record was intentionally deleted.";
        }
    }

    private void markMutationCorrupt(long id) {
        ContentValues values = new ContentValues();
        values.put("status", "corrupt");
        try {
            values.put("last_error", LocalDataCipher.encrypt(
                    "This offline record failed its local integrity check. It was retained for recovery."));
        } catch (Exception ignored) {
            // If the Keystore key is unavailable, preserve the body and store only the status.
        }
        getWritableDatabase().update("pending_mutations", values,
                "id=? AND status='pending'", new String[]{String.valueOf(id)});
        recordIntegrityIssue("mutation_" + id);
    }

    private void markMutationCorrupt(String mutationId) {
        try (Cursor c = getReadableDatabase().query("pending_mutations", new String[]{"id"},
                "mutation_id=?", new String[]{mutationId}, null, null, null, "1")) {
            if (c.moveToFirst()) markMutationCorrupt(c.getLong(0));
            else recordIntegrityIssue("local_row_" + mutationId);
        }
    }

    private void recordIntegrityIssue(String category) {
        try {
            String safeCategory = category == null ? "unknown" : category.replaceAll("[^A-Za-z0-9_]", "_");
            ContentValues values = new ContentValues();
            values.put("meta_key", "integrity_issue_" + safeCategory);
            values.put("meta_value", String.valueOf(System.currentTimeMillis()));
            getWritableDatabase().insertWithOnConflict(
                    "local_meta", null, values, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception ignored) {
            // The primary encrypted business rows are never changed by this warning path.
        }
    }

    public int cacheCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM api_cache", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Exception error) {
            recordIntegrityIssue("cache_count");
            return -1;
        }
    }

    public int localRowCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM local_rows", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Exception error) {
            recordIntegrityIssue("local_row_count");
            return -1;
        }
    }

    public int integrityIssueCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM local_meta WHERE meta_key GLOB 'integrity_issue_*'", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } catch (Exception error) {
            return -1;
        }
    }

    public String integrityWarning() {
        int count = integrityIssueCount();
        if (count < 0) {
            return "The local database could not be fully checked. Do not clear app storage or uninstall; contact support before recovery.";
        }
        if (count == 0) return null;
        return count + " local data integrity warning(s) recorded. Affected encrypted data was kept on this phone and excluded from sync until recovery.";
    }

    public boolean verifyDatabaseIntegrity() {
        try (Cursor c = getReadableDatabase().rawQuery("PRAGMA quick_check(1)", null)) {
            if (c.moveToFirst() && "ok".equalsIgnoreCase(c.getString(0))) return true;
        } catch (Exception ignored) { }
        recordIntegrityIssue("database_quick_check");
        return false;
    }

    public void clearAccountDataAfterSignOut() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (pendingCount() != 0) throw new IllegalStateException("Sync pending entries before signing out.");
            db.delete("api_cache", null, null);
            db.delete("local_rows", null, null);
            db.delete("id_map", null, null);
            db.delete("local_meta", null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
