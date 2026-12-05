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
        } catch (Exception ignored) {
            return null;
        }
    }

    public long cacheUpdatedAt(String key) {
        try (Cursor c = getReadableDatabase().query("api_cache", new String[]{"updated_at"},
                "cache_key=?", new String[]{key}, null, null, null, "1")) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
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
        try (Cursor c = getReadableDatabase().query("pending_mutations",
                new String[]{"id","mutation_id","type","data_type","local_id","body"},
                "status='pending'", null, null, null, "id ASC")) {
            while (c.moveToNext()) {
                try {
                    items.add(new Pending(c.getLong(0), c.getString(1), c.getString(2),
                            c.getString(3), c.getString(4), new JSONObject(LocalDataCipher.decrypt(c.getString(5)))));
                } catch (Exception ignored) { }
            }
        }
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
        values.put("last_error", LocalDataCipher.encrypt(message == null ? "The server rejected this entry." : message));
        getWritableDatabase().update("pending_mutations", values, "id=?", new String[]{String.valueOf(id)});
        try (Cursor c = getReadableDatabase().query("pending_mutations", new String[]{"mutation_id"},
                "id=?", new String[]{String.valueOf(id)}, null, null, null, "1")) {
            if (c.moveToFirst()) {
                ContentValues row = new ContentValues();
                row.put("row_json", LocalDataCipher.encrypt(addError(readLocalRow(c.getString(0)), message).toString()));
                getWritableDatabase().update("local_rows", row, "mutation_id=?", new String[]{c.getString(0)});
            }
        } catch (Exception ignored) { }
    }

    private JSONObject readLocalRow(String mutationId) {
        try (Cursor c = getReadableDatabase().query("local_rows", new String[]{"row_json"},
                "mutation_id=?", new String[]{mutationId}, null, null, null, "1")) {
            return c.moveToFirst() ? new JSONObject(LocalDataCipher.decrypt(c.getString(0))) : new JSONObject();
        } catch (Exception ignored) { return new JSONObject(); }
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
        getWritableDatabase().update("pending_mutations", values, "status='failed'", null);
        // The local rows remain visible with their history. The next server attempt may resolve them.
    }

    public int pendingCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM pending_mutations", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public int failedCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM pending_mutations WHERE status='failed'", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public JSONArray rows(String dataType) {
        JSONArray out = new JSONArray();
        JSONObject cached = readCache(dataType);
        JSONArray base = cached == null ? null : cached.optJSONArray("rows");
        if (base != null) for (int i=0;i<base.length();i++) out.put(base.optJSONObject(i));
        try (Cursor c = getReadableDatabase().query("local_rows", new String[]{"row_json"},
                "data_type=?", new String[]{dataType}, null, null, "created_at ASC")) {
            while (c.moveToNext()) {
                try { out.put(new JSONObject(LocalDataCipher.decrypt(c.getString(0)))); }
                catch (Exception ignored) { }
            }
        }
        return out;
    }

    public JSONObject findLocalInvoice(String localId) {
        try (Cursor c = getReadableDatabase().query("pending_mutations", new String[]{"body"},
                "type='invoices' AND local_id=?", new String[]{localId}, null, null, "id DESC", "1")) {
            if (!c.moveToFirst()) return null;
            JSONObject body = new JSONObject(LocalDataCipher.decrypt(c.getString(0)));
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
        } catch (Exception ignored) {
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
        try (Cursor c = getReadableDatabase().rawQuery("SELECT last_error FROM pending_mutations WHERE status='failed' ORDER BY id LIMIT 1", null)) {
            return c.moveToFirst() ? LocalDataCipher.decrypt(c.getString(0)) : null;
        } catch (Exception ignored) {
            return null;
        }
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
