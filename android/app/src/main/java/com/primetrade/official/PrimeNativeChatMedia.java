package com.primetrade.official;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Secure native Messenger file picker, multipart uploader and private attachment viewer. */
final class PrimeNativeChatMedia {
    static final int REQUEST_PICK = 4310;
    interface Callback { void complete(JSONObject message, String error); }
    private static Activity pendingActivity;
    private static String pendingConversation;
    private static Callback pendingCallback;

    private PrimeNativeChatMedia() {}

    static void pickAndUpload(Context context, String conversationId, Callback callback) {
        if (!(context instanceof Activity)) {
            if (callback != null) callback.complete(null, "Android file picker is unavailable.");
            return;
        }
        if (pendingCallback != null) {
            if (callback != null) callback.complete(null, "Another Messenger file selection is already open.");
            return;
        }
        Activity activity=(Activity)context;
        if (!AuthVault.hasCredentials(context)) {
            if (callback != null) callback.complete(null, "Please sign in again before sending a file.");
            return;
        }
        pendingActivity=activity;
        pendingConversation=conversationId;
        pendingCallback=callback;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
                "image/*","application/pdf","application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-powerpoint","application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "text/*","audio/*","video/*","application/zip","application/octet-stream"
        });
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivityForResult(picker,REQUEST_PICK);
        } catch (Exception error) {
            clearPending();
            if (callback != null) callback.complete(null,"Android could not open the file picker: "+safeMessage(error));
        }
    }

    static boolean handleActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PICK) return false;
        final Activity activity=pendingActivity;
        final String conversationId=pendingConversation;
        final Callback callback=pendingCallback;
        clearPending();
        if (callback == null) return true;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            callback.complete(null,"File selection was cancelled.");
            return true;
        }
        final Uri uri=data.getData();
        try { activity.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) { /* A transient picker grant is sufficient for this immediate upload. */ }
        Toast.makeText(activity,"Uploading Messenger attachment…",Toast.LENGTH_SHORT).show();
        new Thread(() -> upload(activity,conversationId,uri,callback)).start();
        return true;
    }

    private static void clearPending() {
        pendingActivity=null;
        pendingConversation=null;
        pendingCallback=null;
    }

    private static void upload(Activity activity,String conversationId,Uri uri,Callback callback) {
        HttpURLConnection connection=null;
        try {
            JSONObject credentials=AuthVault.read(activity);
            if (credentials == null) throw new IllegalStateException("Please sign in again before sending a file.");
            String fileName=queryFileName(activity,uri);
            fileName=safeFileName(fileName);
            byte[] bytes;
            try (InputStream input=activity.getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                if (input == null) throw new IllegalStateException("Android could not read the selected file.");
                byte[] buffer=new byte[8192];
                int count;
                while ((count=input.read(buffer))!=-1) {
                    if (output.size()+count>10L*1024L*1024L)
                        throw new IllegalArgumentException("Messenger files must be 10 MB or smaller.");
                    output.write(buffer,0,count);
                }
                bytes=output.toByteArray();
            }
            if (bytes.length==0) throw new IllegalArgumentException("The selected file is empty.");
            String mime=activity.getContentResolver().getType(uri);
            if (mime==null || !mime.matches("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+")) {
                String ext=fileExtension(fileName);
                String guessed=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                mime=guessed==null?"application/octet-stream":guessed;
            }
            String boundary="----PrimeTradeChat"+UUID.randomUUID().toString().replace("-","");
            String clientId=UUID.randomUUID().toString().replace("-","");
            ByteArrayOutputStream multipart=new ByteArrayOutputStream();
            writeField(multipart,boundary,"conversation_id",conversationId);
            writeField(multipart,boundary,"client_message_id",clientId);
            String headerName=fileName.replaceAll("[^A-Za-z0-9._-]","_");
            multipart.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+headerName+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            multipart.write(bytes);
            multipart.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
            byte[] requestBytes=multipart.toByteArray();

            connection=OfficialHttp.open(new URL("https://prime-trade-v14.hatchable.site/api/chat?action=send_file").toString());
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(45000);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept","application/json");
            connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
            connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
            connection.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            connection.setFixedLengthStreamingMode(requestBytes.length);
            try(OutputStream output=connection.getOutputStream()){output.write(requestBytes);}
            int code=connection.getResponseCode();
            String responseText=OfficialHttp.readBody(connection,OfficialHttp.MAX_API_RESPONSE_BYTES);
            if(code<200||code>=300)throw new IllegalStateException(OfficialHttp.safeErrorMessage(responseText,code));
            JSONObject response=OfficialHttp.parseJson(responseText);
            if(!response.optBoolean("ok",false))throw new IllegalStateException(response.optString("error","Official did not confirm the attachment."));
            JSONObject message=response.optJSONObject("message");
            if(message==null) {
                long messageId=response.optLong("message_id",0);
                message=new JSONObject();
                message.put("id",messageId);
                message.put("attachment_type","file");
                message.put("file_name",fileName);
            }
            JSONObject completed=message;
            activity.runOnUiThread(() -> callback.complete(completed,null));
        } catch(Exception error) {
            String message=safeMessage(error);
            activity.runOnUiThread(() -> callback.complete(null,message));
        } finally {
            if(connection!=null)connection.disconnect();
        }
    }

    private static void writeField(ByteArrayOutputStream out,String boundary,String key,String value) throws Exception {
        out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+key+"\"\r\n\r\n"+value+"\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static String queryFileName(Activity activity,Uri uri) {
        String name="";
        try(Cursor cursor=activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(cursor!=null&&cursor.moveToFirst()) {
                int index=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if(index>=0)name=cursor.getString(index);
            }
        } catch(Exception ignored) {}
        if(name==null||name.trim().isEmpty())name="prime-trade-attachment";
        return name;
    }

    private static String safeFileName(String value) {
        String name=value==null?"attachment":value.replaceAll("[\\\\/\\x00-\\x1f\\x7f]","_").replace("\"","_").trim();
        if(name.isEmpty())name="attachment";
        return name.length()>120?name.substring(0,120):name;
    }

    private static String fileExtension(String name) {
        int dot=name.lastIndexOf('.');
        return dot>=0&&dot<name.length()-1?name.substring(dot+1).toLowerCase(java.util.Locale.ROOT):"";
    }

    static void openAttachment(Context context,String conversationId,long messageId,String fileName,String mime) {
        openPrivateStream(context,"/api/chat?action=file_stream&conversation_id="+Uri.encode(conversationId)+"&message_id="+messageId,
                fileName,mime,"attachment");
    }

    static void openVoice(Context context,String conversationId,long messageId) {
        openPrivateStream(context,"/api/chat?action=audio_stream&conversation_id="+Uri.encode(conversationId)+"&message_id="+messageId,
                "prime-trade-voice-note.webm","audio/webm","voice");
    }

    private static void openPrivateStream(Context context,String path,String suggestedName,String fallbackMime,String kind) {
        if(!AuthVault.hasCredentials(context)) {
            Toast.makeText(context,"Please sign in again to open this private attachment.",Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(context,"Downloading private "+kind+"…",Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            HttpURLConnection connection=null;
            try {
                JSONObject credentials=AuthVault.read(context);
                connection=OfficialHttp.open(new URL("https://prime-trade-v14.hatchable.site"+path).toString());
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                connection.setRequestProperty("Accept","*/*");
                int code=connection.getResponseCode();
                if(code<200||code>=300) {
                    String body=OfficialHttp.readBody(connection,1024*1024);
                    throw new IllegalStateException(OfficialHttp.safeErrorMessage(body,code));
                }
                File folder=new File(context.getCacheDir(),"reports/chat");
                if(!folder.exists()&&!folder.mkdirs())throw new IllegalStateException("Could not create the secure attachment cache.");
                String safe=safeFileName(suggestedName);
                File target=new File(folder,"pt-"+System.currentTimeMillis()+"-"+safe);
                long total=0;
                try(InputStream input=connection.getInputStream();FileOutputStream output=new FileOutputStream(target)) {
                    byte[] buffer=new byte[8192];
                    int count;
                    while((count=input.read(buffer))!=-1) {
                        total+=count;
                        if(total>10L*1024L*1024L)throw new IllegalStateException("Attachment exceeds the 10 MB Messenger limit.");
                        output.write(buffer,0,count);
                    }
                }
                String mime=connection.getContentType();
                if(mime==null||mime.trim().isEmpty())mime=fallbackMime;
                int semicolon=mime.indexOf(';');
                if(semicolon>=0)mime=mime.substring(0,semicolon).trim();
                Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".fileprovider",target);
                Intent view=new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(uri,mime);
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    context.startActivity(Intent.createChooser(view,"Open PRIME TRADE attachment"));
                } catch(Exception noViewer) {
                    Intent share=new Intent(Intent.ACTION_SEND);
                    share.setType(mime);
                    share.putExtra(Intent.EXTRA_STREAM,uri);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    context.startActivity(Intent.createChooser(share,"Share PRIME TRADE attachment"));
                }
            } catch(Exception error) {
                String message=safeMessage(error);
                android.os.Handler handler=new android.os.Handler(context.getMainLooper());
                handler.post(() -> Toast.makeText(context,message,Toast.LENGTH_LONG).show());
            } finally {
                if(connection!=null)connection.disconnect();
            }
        }).start();
    }

    private static String safeMessage(Exception error) {
        String value=error.getMessage();
        return value==null||value.trim().isEmpty()?"Messenger attachment could not be completed.":value;
    }
}