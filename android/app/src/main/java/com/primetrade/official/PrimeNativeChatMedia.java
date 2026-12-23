package com.primetrade.official;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Native Messenger media handling.
 *
 * Incoming attachments are fetched only into the app-private cache. Audio is
 * played in the chat UI. Images, PDFs and text are previewed in-app. Formats
 * that require another Android viewer are handed off temporarily and deleted
 * when the user returns to PRIME TRADE.
 */
final class PrimeNativeChatMedia {
    static final int REQUEST_PICK = 4310;
    interface Callback { void complete(JSONObject message, String error); }
    private interface CacheCallback { void complete(File file, String mime, String error); }

    private static final int NAVY=0xFF0C2937;
    private static final int TEAL=0xFF18776F;
    private static final int MUTED=0xFF6B8088;
    private static final int BORDER=0xFFDCE7E5;
    private static final int MAX_ATTACHMENT_BYTES=10*1024*1024;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());

    private static Activity pendingActivity;
    private static String pendingConversation;
    private static Callback pendingCallback;

    private static final List<File> externalPreviewFiles=new ArrayList<>();
    private static AudioSession activeAudio;

    private static final Runnable audioTicker=new Runnable() {
        @Override public void run() {
            AudioSession session=activeAudio;
            if(session==null||!session.playing||session.player==null)return;
            try {
                int position=session.player.getCurrentPosition();
                updateAudioControls(session,position);
                MAIN.postDelayed(this,250L);
            } catch(Exception error) {
                finishAudio(session,"Playback stopped.");
            }
        }
    };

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
        catch (Exception ignored) { /* A transient picker grant is enough for the immediate upload. */ }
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
            String fileName=safeFileName(queryFileName(activity,uri));
            byte[] bytes;
            try (InputStream input=activity.getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                if (input == null) throw new IllegalStateException("Android could not read the selected file.");
                byte[] buffer=new byte[8192];
                int count;
                while ((count=input.read(buffer))!=-1) {
                    if (output.size()+count>MAX_ATTACHMENT_BYTES)
                        throw new IllegalArgumentException("Messenger files must be 10 MB or smaller.");
                    output.write(buffer,0,count);
                }
                bytes=output.toByteArray();
            }
            if (bytes.length==0) throw new IllegalArgumentException("The selected file is empty.");
            String mime=activity.getContentResolver().getType(uri);
            if (mime==null || !mime.matches("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+")) mime="application/octet-stream";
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

            connection=OfficialHttp.open("https://prime-trade-v14.hatchable.site/api/chat?action=send_file");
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
                message=new JSONObject();
                message.put("id",response.optLong("message_id",0));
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

    private static String extension(String name) {
        int dot=name==null?-1:name.lastIndexOf('.');
        return dot>=0&&dot<name.length()-1?name.substring(dot+1).toLowerCase(java.util.Locale.ROOT):"";
    }

    private static String extensionForMime(String mime,String fallbackName) {
        String existing=extension(fallbackName);
        if(!existing.isEmpty())return "."+existing;
        String value=mime==null?"":mime.toLowerCase(java.util.Locale.ROOT);
        if(value.contains("webm"))return ".webm";
        if(value.contains("ogg"))return ".ogg";
        if(value.contains("mpeg")||value.contains("mp3"))return ".mp3";
        if(value.contains("wav"))return ".wav";
        if(value.contains("mp4")||value.contains("m4a"))return ".m4a";
        if(value.contains("pdf"))return ".pdf";
        if(value.contains("png"))return ".png";
        if(value.contains("jpeg")||value.contains("jpg"))return ".jpg";
        return ".bin";
    }

    static View createVoicePlayerView(Context context,String conversationId,long messageId,int durationSeconds) {
        LinearLayout card=new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context,10),dp(context,8),dp(context,10),dp(context,8));
        GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFF1F8F5,0xFFE6F2EE});
        background.setCornerRadius(dp(context,13));
        background.setStroke(dp(context,1),0xFFD4E5DD);
        card.setBackground(background);

        LinearLayout top=new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(context);
        title.setText("VOICE MESSAGE");
        title.setTextColor(NAVY);
        title.setTextSize(9);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        top.addView(title,new LinearLayout.LayoutParams(0,dp(context,26),1));

        Button speed=new Button(context);
        speed.setText("1×");
        speed.setAllCaps(false);
        speed.setTextSize(10);
        speed.setMinWidth(dp(context,48));
        speed.setMinHeight(dp(context,34));
        speed.setPadding(dp(context,5),0,dp(context,5),0);
        top.addView(speed);
        card.addView(top);

        SeekBar seek=new SeekBar(context);
        seek.setMax(Math.max(1000,Math.max(1,durationSeconds)*1000));
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(TEAL));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(TEAL));
        card.addView(seek,new LinearLayout.LayoutParams(-1,dp(context,30)));

        LinearLayout bottom=new LinearLayout(context);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        Button play=new Button(context);
        play.setText("▶ Play");
        play.setAllCaps(false);
        play.setTextSize(11);
        play.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        play.setTextColor(Color.WHITE);
        play.setBackground(roundDrawable(TEAL,dp(context,10)));
        play.setMinHeight(dp(context,40));
        bottom.addView(play,new LinearLayout.LayoutParams(dp(context,104),dp(context,40)));

        TextView elapsed=new TextView(context);
        elapsed.setText("00:00 / "+formatMillis(Math.max(1,durationSeconds)*1000));
        elapsed.setTextColor(MUTED);
        elapsed.setTextSize(9);
        elapsed.setGravity(Gravity.CENTER);
        bottom.addView(elapsed,new LinearLayout.LayoutParams(0,dp(context,38),1));

        Button remove=new Button(context);
        remove.setText("Remove copy");
        remove.setAllCaps(false);
        remove.setTextSize(9);
        remove.setTextColor(NAVY);
        remove.setBackground(roundDrawable(Color.WHITE,dp(context,9)));
        remove.setMinHeight(dp(context,36));
        remove.setPadding(dp(context,7),0,dp(context,7),0);
        bottom.addView(remove);
        card.addView(bottom);

        TextView state=new TextView(context);
        state.setText("Plays privately in this chat · temporary copy only");
        state.setTextColor(MUTED);
        state.setTextSize(8);
        state.setPadding(0,dp(context,3),0,0);
        card.addView(state);

        AudioControls controls=new AudioControls(play,remove,speed,seek,elapsed,state);
        String key=conversationId+":"+messageId;
        // Rendering the message list must not stop a different note that is currently playing.
        // A user tap on another note will explicitly replace the active player in toggleVoice().
        AudioSession session=activeAudio;
        if(session!=null&&session.key.equals(key)) {
            session.controls=controls;
            updateAudioControls(session,session.player==null?0:safePosition(session.player));
        } else {
            play.setText("▶ Play");
            remove.setEnabled(false);
        }

        play.setOnClickListener(v->toggleVoice(context,conversationId,messageId,durationSeconds,controls));
        remove.setOnClickListener(v->removeAudioCopy(key));
        speed.setOnClickListener(v->cyclePlaybackSpeed(key));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if(fromUser)elapsed.setText(formatMillis(progress)+" / "+formatMillis(Math.max(1,durationSeconds)*1000));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                AudioSession current=activeAudio;
                if(current!=null&&current.key.equals(key)&&current.prepared&&current.player!=null) {
                    try { current.player.seekTo(bar.getProgress()); } catch(Exception ignored) {}
                }
            }
        });
        return card;
    }

    private static void toggleVoice(Context context,String conversationId,long messageId,int duration,AudioControls controls) {
        String key=conversationId+":"+messageId;
        AudioSession active=activeAudio;
        if(active==null||!active.key.equals(key)) {
            stopAudioPlayback();
            active=new AudioSession(key,conversationId,messageId,duration);
            active.controls=controls;
            activeAudio=active;
        } else active.controls=controls;
        // The async private-stream callback must capture one stable match identity.
        final AudioSession session=active;

        if(session.loading)return;
        if(session.prepared&&session.player!=null) {
            try {
                if(session.player.isPlaying()) {
                    session.player.pause();
                    session.playing=false;
                    MAIN.removeCallbacks(audioTicker);
                    session.status="Paused · temporary audio stays in app cache";
                    updateAudioControls(session,safePosition(session.player));
                } else {
                    session.player.start();
                    session.playing=true;
                    session.status="Playing in chat";
                    MAIN.removeCallbacks(audioTicker);
                    MAIN.post(audioTicker);
                    updateAudioControls(session,safePosition(session.player));
                }
            } catch(Exception error) {
                finishAudio(session,"Audio playback stopped.");
            }
            return;
        }
        if(session.file!=null&&session.file.isFile()) {
            prepareAudioPlayer(session);
            return;
        }
        session.loading=true;
        session.status="Loading private voice note…";
        updateAudioControls(session,0);
        String path="/api/chat?action=audio_stream&conversation_id="+Uri.encode(conversationId)+"&message_id="+messageId;
        downloadPrivateToCache(context,path,"voice-note.webm","audio/webm",(file,mime,error)->{
            if(activeAudio!=session) {
                if(file!=null)file.delete();
                return;
            }
            session.loading=false;
            if(error!=null) {
                session.status=error;
                updateAudioControls(session,0);
                return;
            }
            session.file=file;
            session.mime=mime;
            session.status="Preparing audio…";
            updateAudioControls(session,0);
            prepareAudioPlayer(session);
        });
    }

    private static void prepareAudioPlayer(AudioSession session) {
        if(session.file==null||!session.file.isFile()) {
            session.status="Temporary audio copy is missing. Tap Play to fetch it again.";
            updateAudioControls(session,0);
            return;
        }
        try {
            MediaPlayer player=new MediaPlayer();
            session.player=player;
            player.setOnPreparedListener(prepared->{
                if(activeAudio!=session) {
                    try { prepared.release(); } catch(Exception ignored) {}
                    return;
                }
                session.prepared=true;
                session.totalMs=prepared.getDuration()>0?prepared.getDuration():Math.max(1,session.durationSeconds)*1000;
                session.playing=true;
                session.status="Playing in chat";
                try { prepared.start(); }
                catch(Exception error) { finishAudio(session,"This audio could not be played on this device.");return; }
                updateAudioControls(session,0);
                MAIN.removeCallbacks(audioTicker);
                MAIN.post(audioTicker);
            });
            player.setOnCompletionListener(done->{
                if(activeAudio==session)finishAudio(session,"✓ Listened · temporary audio removed");
                else try { done.release(); } catch(Exception ignored) {}
            });
            player.setOnErrorListener((failed,what,extra)->{
                if(activeAudio==session)finishAudio(session,"This audio format is not supported by this Android device.");
                return true;
            });
            player.setDataSource(session.file.getAbsolutePath());
            player.prepareAsync();
        } catch(Exception error) {
            finishAudio(session,"Voice note could not be played. Try again or update Android.");
        }
    }

    private static void cyclePlaybackSpeed(String key) {
        AudioSession session=activeAudio;
        if(session==null||!session.key.equals(key))return;
        session.speed=session.speed==1f?1.5f:session.speed==1.5f?2f:1f;
        if(session.controls!=null)session.controls.speed.setText(session.speed+"×");
        if(session.prepared&&session.player!=null) {
            try { session.player.setPlaybackParams(session.player.getPlaybackParams().setSpeed(session.speed)); }
            catch(Exception ignored) {}
        }
    }

    private static void removeAudioCopy(String key) {
        AudioSession session=activeAudio;
        if(session==null||!session.key.equals(key))return;
        MAIN.removeCallbacks(audioTicker);
        releaseAudioPlayer(session);
        deleteFile(session.file);
        session.file=null;
        session.prepared=false;
        session.loading=false;
        session.playing=false;
        session.status="Temporary copy removed · tap Play to listen again";
        updateAudioControls(session,0);
    }

    private static void finishAudio(AudioSession session,String message) {
        if(session==null)return;
        MAIN.removeCallbacks(audioTicker);
        releaseAudioPlayer(session);
        deleteFile(session.file);
        session.file=null;
        session.prepared=false;
        session.loading=false;
        session.playing=false;
        session.status=message;
        updateAudioControls(session,0);
    }

    private static void releaseAudioPlayer(AudioSession session) {
        MediaPlayer player=session.player;
        session.player=null;
        if(player!=null) {
            try { if(player.isPlaying())player.stop(); } catch(Exception ignored) {}
            try { player.reset(); } catch(Exception ignored) {}
            try { player.release(); } catch(Exception ignored) {}
        }
    }

    static void stopAudioPlayback() {
        AudioSession session=activeAudio;
        activeAudio=null;
        if(session==null)return;
        MAIN.removeCallbacks(audioTicker);
        releaseAudioPlayer(session);
        deleteFile(session.file);
        session.file=null;
        session.playing=false;
        session.loading=false;
        session.prepared=false;
        session.status="Playback stopped · temporary audio removed";
        updateAudioControls(session,0);
    }

    private static int safePosition(MediaPlayer player) {
        try { return player.getCurrentPosition(); } catch(Exception ignored) { return 0; }
    }

    private static void updateAudioControls(AudioSession session,int position) {
        AudioControls controls=session.controls;
        if(controls==null)return;
        int max=session.totalMs>0?session.totalMs:Math.max(1,session.durationSeconds)*1000;
        controls.seek.setMax(Math.max(1000,max));
        controls.seek.setProgress(Math.min(Math.max(0,position),Math.max(1000,max)));
        controls.elapsed.setText(formatMillis(position)+" / "+formatMillis(max));
        controls.play.setText(session.loading?"Loading…":session.playing?"Ⅱ Pause":"▶ Play");
        controls.play.setEnabled(!session.loading);
        controls.remove.setEnabled(session.file!=null||session.player!=null);
        controls.state.setText(session.status==null?"":session.status);
        controls.speed.setText(session.speed+"×");
    }

    private static String formatMillis(int millis) {
        int seconds=Math.max(0,millis)/1000;
        return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
    }

    static void openAttachment(Context context,String conversationId,long messageId,String fileName,String mime) {
        if(!(context instanceof Activity))return;
        String path="/api/chat?action=file_stream&conversation_id="+Uri.encode(conversationId)+"&message_id="+messageId;
        Toast.makeText(context,"Opening private preview…",Toast.LENGTH_SHORT).show();
        downloadPrivateToCache(context,path,fileName,mime,(file,actualMime,error)->{
            if(error!=null) {
                Toast.makeText(context,error,Toast.LENGTH_LONG).show();
                return;
            }
            showAttachmentPreview((Activity)context,file,safeFileName(fileName),actualMime);
        });
    }

    private static void downloadPrivateToCache(Context context,String path,String suggestedName,String fallbackMime,CacheCallback callback) {
        if(!AuthVault.hasCredentials(context)) {
            callback.complete(null,null,"Please sign in again to open this private attachment.");
            return;
        }
        new Thread(()->{
            HttpURLConnection connection=null;
            File target=null;
            try {
                JSONObject credentials=AuthVault.read(context);
                if(credentials==null)throw new IllegalStateException("Please sign in again to open this private attachment.");
                connection=OfficialHttp.open("https://prime-trade-v14.hatchable.site"+path);
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(45000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                connection.setRequestProperty("Accept","*/*");
                int code=connection.getResponseCode();
                if(code<200||code>=300) {
                    String body=OfficialHttp.readBody(connection,1024*1024);
                    throw new IllegalStateException(OfficialHttp.safeErrorMessage(body,code));
                }
                String mime=connection.getContentType();
                if(mime==null||mime.trim().isEmpty())mime=fallbackMime;
                int semicolon=mime.indexOf(';');
                if(semicolon>=0)mime=mime.substring(0,semicolon).trim();
                if(mime==null||mime.isEmpty())mime="application/octet-stream";

                File folder=new File(context.getCacheDir(),"chat-preview");
                if(!folder.exists()&&!folder.mkdirs())throw new IllegalStateException("Could not create private Messenger preview cache.");
                target=File.createTempFile("pt-chat-",extensionForMime(mime,suggestedName),folder);
                long total=0;
                try(InputStream input=connection.getInputStream();FileOutputStream output=new FileOutputStream(target)) {
                    byte[] buffer=new byte[8192];
                    int count;
                    while((count=input.read(buffer))!=-1) {
                        total+=count;
                        if(total>MAX_ATTACHMENT_BYTES)throw new IllegalStateException("Messenger attachments must be 10 MB or smaller.");
                        output.write(buffer,0,count);
                    }
                }
                if(target.length()==0)throw new IllegalStateException("The private attachment is empty.");
                File completed=target;
                String completedMime=resolveMime(mime,suggestedName);
                MAIN.post(()->callback.complete(completed,completedMime,null));
            } catch(Exception error) {
                deleteFile(target);
                String message=safeMessage(error);
                MAIN.post(()->callback.complete(null,null,message));
            } finally {
                if(connection!=null)connection.disconnect();
            }
        }).start();
    }

    private static String resolveMime(String mime,String fileName) {
        if(mime!=null&&!mime.equalsIgnoreCase("application/octet-stream"))return mime;
        String ext=extension(fileName);
        if("pdf".equals(ext))return "application/pdf";
        if("doc".equals(ext))return "application/msword";
        if("docx".equals(ext))return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if("xls".equals(ext))return "application/vnd.ms-excel";
        if("xlsx".equals(ext))return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if("ppt".equals(ext))return "application/vnd.ms-powerpoint";
        if("pptx".equals(ext))return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if("txt".equals(ext)||"csv".equals(ext)||"log".equals(ext))return "text/plain";
        if("jpg".equals(ext)||"jpeg".equals(ext))return "image/jpeg";
        if("png".equals(ext))return "image/png";
        if("gif".equals(ext))return "image/gif";
        if("webp".equals(ext))return "image/webp";
        return mime==null?"application/octet-stream":mime;
    }

    private static void showAttachmentPreview(Activity activity,File file,String fileName,String mime) {
        if(activity.isFinishing()||activity.isDestroyed()){deleteFile(file);return;}
        String type=resolveMime(mime,fileName);
        try {
            if(type.startsWith("image/")) {
                showImagePreview(activity,file,fileName);
            } else if("application/pdf".equals(type)||fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
                showPdfPreview(activity,file,fileName);
            } else if(type.startsWith("text/")||type.contains("csv")||type.contains("json")||type.contains("xml")) {
                showTextPreview(activity,file,fileName);
            } else if(isModernOfficeDocument(fileName)) {
                showOfficePreview(activity,file,fileName);
            } else {
                openWithExternalViewer(activity,file,fileName,type);
            }
        } catch(Exception error) {
            deleteFile(file);
            Toast.makeText(activity,"Preview could not be opened: "+safeMessage(error),Toast.LENGTH_LONG).show();
        }
    }

    private static boolean isModernOfficeDocument(String fileName) {
        String ext=extension(fileName);
        return "docx".equals(ext)||"xlsx".equals(ext)||"pptx".equals(ext);
    }

    /**
     * Read-only text extraction for modern Office Open XML files.
     * This is a private, temporary preview: macros are never executed and original layout is not changed.
     */
    private static void showOfficePreview(Activity activity,File file,String fileName) throws Exception {
        String content=extractOfficePreview(file,fileName);
        if(content==null||content.trim().isEmpty())throw new IllegalStateException("No readable text was found in this Office document.");
        ScrollView scroll=new ScrollView(activity);
        TextView text=new TextView(activity);
        text.setText(content);
        text.setTextColor(NAVY);
        text.setTextSize(12);
        text.setLineSpacing(dp(activity,3),1f);
        text.setTextIsSelectable(true);
        text.setPadding(dp(activity,14),dp(activity,12),dp(activity,14),dp(activity,12));
        scroll.addView(text);
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView note=new TextView(activity);
        note.setText("Private read-only Office text preview · original formatting and formulas are not edited · temporary copy is removed when closed");
        note.setTextColor(MUTED);
        note.setTextSize(8);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(activity,7),0,dp(activity,7),0);
        root.addView(note,new LinearLayout.LayoutParams(-1,dp(activity,38)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(fileName+" · Preview").setView(root).setNegativeButton("Close",null).create();
        dialog.setOnDismissListener(d->deleteFile(file));
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static String extractOfficePreview(File file,String fileName) throws Exception {
        String ext=extension(fileName);
        try(ZipFile zip=new ZipFile(file)) {
            if("docx".equals(ext)) {
                ZipEntry document=zip.getEntry("word/document.xml");
                if(document==null)throw new IllegalStateException("This Word file has no readable document body.");
                return extractXmlParagraphText(readZipEntry(zip,document,2*1024*1024),"p","t");
            }
            if("xlsx".equals(ext)) {
                List<String> shared=readXlsxSharedStrings(zip);
                List<ZipEntry> sheets=new ArrayList<>();
                Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()) {
                    ZipEntry entry=entries.nextElement();
                    String name=entry.getName();
                    if(name.matches("xl/worksheets/sheet[0-9]+\\.xml"))sheets.add(entry);
                }
                Collections.sort(sheets,(a,b)->officeEntryNumber(a.getName())-officeEntryNumber(b.getName()));
                if(sheets.isEmpty())throw new IllegalStateException("This Excel workbook has no readable sheets.");
                StringBuilder result=new StringBuilder();
                int count=Math.min(12,sheets.size());
                for(int i=0;i<count;i++) {
                    ZipEntry sheet=sheets.get(i);
                    result.append("SHEET ").append(officeEntryNumber(sheet.getName())).append("\n");
                    result.append(extractXlsxSheet(readZipEntry(zip,sheet,1024*1024),shared)).append("\n\n");
                    if(result.length()>200000)break;
                }
                if(sheets.size()>count)result.append("\nPreview limited to the first ").append(count).append(" sheets.");
                return result.toString();
            }
            if("pptx".equals(ext)) {
                List<ZipEntry> slides=new ArrayList<>();
                Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()) {
                    ZipEntry entry=entries.nextElement();
                    if(entry.getName().matches("ppt/slides/slide[0-9]+\\.xml"))slides.add(entry);
                }
                Collections.sort(slides,(a,b)->officeEntryNumber(a.getName())-officeEntryNumber(b.getName()));
                if(slides.isEmpty())throw new IllegalStateException("This PowerPoint file has no readable slides.");
                StringBuilder result=new StringBuilder();
                int count=Math.min(30,slides.size());
                for(int i=0;i<count;i++) {
                    ZipEntry slide=slides.get(i);
                    result.append("SLIDE ").append(officeEntryNumber(slide.getName())).append("\n");
                    result.append(extractXmlParagraphText(readZipEntry(zip,slide,512*1024),"p","t")).append("\n\n");
                    if(result.length()>200000)break;
                }
                if(slides.size()>count)result.append("\nPreview limited to the first ").append(count).append(" slides.");
                return result.toString();
            }
        }
        throw new IllegalStateException("This Office file format does not support native text preview.");
    }

    private static byte[] readZipEntry(ZipFile zip,ZipEntry entry,int maxBytes) throws Exception {
        if(entry.getSize()>maxBytes)throw new IllegalStateException("This document section is too large for a safe in-app preview.");
        try(InputStream input=zip.getInputStream(entry);ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192];
            int count;
            while((count=input.read(buffer))!=-1) {
                if(output.size()+count>maxBytes)throw new IllegalStateException("This document section is too large for a safe in-app preview.");
                output.write(buffer,0,count);
            }
            return output.toByteArray();
        }
    }

    private static String localXmlName(String name) {
        if(name==null)return "";
        int colon=name.indexOf(':');
        return colon>=0?name.substring(colon+1):name;
    }

    private static String extractXmlParagraphText(byte[] xml,String paragraphTag,String textTag) throws Exception {
        XmlPullParser parser=Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        parser.setInput(new ByteArrayInputStream(xml),"UTF-8");
        StringBuilder output=new StringBuilder();
        int event;
        while((event=parser.next())!=XmlPullParser.END_DOCUMENT) {
            if(event==XmlPullParser.START_TAG&&textTag.equals(localXmlName(parser.getName()))) {
                output.append(parser.nextText());
                if(output.length()>200000) {
                    output.append("\n\n[Preview text limit reached.]");
                    break;
                }
            } else if(event==XmlPullParser.END_TAG&&paragraphTag.equals(localXmlName(parser.getName()))) {
                output.append('\n');
            }
        }
        return output.toString();
    }

    private static List<String> readXlsxSharedStrings(ZipFile zip) throws Exception {
        List<String> shared=new ArrayList<>();
        ZipEntry entry=zip.getEntry("xl/sharedStrings.xml");
        if(entry==null)return shared;
        byte[] xml=readZipEntry(zip,entry,1024*1024);
        XmlPullParser parser=Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        parser.setInput(new ByteArrayInputStream(xml),"UTF-8");
        StringBuilder current=null;
        int event;
        while((event=parser.next())!=XmlPullParser.END_DOCUMENT) {
            String tag=localXmlName(parser.getName());
            if(event==XmlPullParser.START_TAG&&"si".equals(tag))current=new StringBuilder();
            else if(event==XmlPullParser.START_TAG&&"t".equals(tag)&&current!=null)current.append(parser.nextText());
            else if(event==XmlPullParser.END_TAG&&"si".equals(tag)&&current!=null) {
                shared.add(current.toString());
                current=null;
                if(shared.size()>50000)throw new IllegalStateException("This workbook contains too many text entries for a safe preview.");
            }
        }
        return shared;
    }

    private static String extractXlsxSheet(byte[] xml,List<String> shared) throws Exception {
        XmlPullParser parser=Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        parser.setInput(new ByteArrayInputStream(xml),"UTF-8");
        StringBuilder output=new StringBuilder();
        String cellRef="",cellType="";
        StringBuilder cellValue=null;
        int event;
        while((event=parser.next())!=XmlPullParser.END_DOCUMENT) {
            String tag=localXmlName(parser.getName());
            if(event==XmlPullParser.START_TAG&&"c".equals(tag)) {
                cellRef=parser.getAttributeValue(null,"r");
                cellType=parser.getAttributeValue(null,"t");
                cellValue=new StringBuilder();
            } else if(event==XmlPullParser.START_TAG&&cellValue!=null&&("v".equals(tag)||("t".equals(tag)&&"inlineStr".equals(cellType)))) {
                String value=parser.nextText();
                if("v".equals(tag)&&"s".equals(cellType)) {
                    try {
                        int index=Integer.parseInt(value.trim());
                        if(index>=0&&index<shared.size())cellValue.append(shared.get(index));
                    } catch(NumberFormatException ignored) {}
                } else cellValue.append(value);
            } else if(event==XmlPullParser.END_TAG&&"c".equals(tag)&&cellValue!=null) {
                if(cellValue.length()>0) {
                    if(output.length()>0&&output.charAt(output.length()-1)!='\n')output.append("   ");
                    if(cellRef!=null&&!cellRef.isEmpty())output.append(cellRef).append(": ");
                    output.append(cellValue);
                }
                cellValue=null;
            } else if(event==XmlPullParser.END_TAG&&"row".equals(tag)) {
                output.append('\n');
            }
            if(output.length()>200000) {
                output.append("\n[Preview text limit reached.]");
                break;
            }
        }
        return output.toString();
    }

    private static int officeEntryNumber(String path) {
        int start=path.lastIndexOf("sheet");
        if(start<0)start=path.lastIndexOf("slide");
        if(start<0)return Integer.MAX_VALUE;
        start+=path.startsWith("xl/")?5:5;
        int end=start;
        while(end<path.length()&&Character.isDigit(path.charAt(end)))end++;
        try { return Integer.parseInt(path.substring(start,end)); }
        catch(Exception ignored) { return Integer.MAX_VALUE; }
    }

    private static void showImagePreview(Activity activity,File file,String fileName) {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IllegalStateException("This image file is damaged or unsupported.");
        int maxWidth=activity.getResources().getDisplayMetrics().widthPixels*2;
        int maxHeight=activity.getResources().getDisplayMetrics().heightPixels*2;
        int sample=1;
        while(bounds.outWidth/sample>maxWidth||bounds.outHeight/sample>maxHeight)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        Bitmap bitmap=BitmapFactory.decodeFile(file.getAbsolutePath(),options);
        if(bitmap==null)throw new IllegalStateException("Android could not decode this image.");
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity,8),dp(activity,8),dp(activity,8),dp(activity,8));
        ImageView image=new ImageView(activity);
        image.setImageBitmap(bitmap);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        TextView note=new TextView(activity);
        note.setText("Private in-app preview · temporary copy is removed when closed");
        note.setTextColor(MUTED);
        note.setTextSize(9);
        note.setGravity(Gravity.CENTER);
        root.addView(note,new LinearLayout.LayoutParams(-1,dp(activity,30)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(fileName).setView(root).setNegativeButton("Close",null).create();
        dialog.setOnDismissListener(d->{if(!bitmap.isRecycled())bitmap.recycle();deleteFile(file);});
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static void showTextPreview(Activity activity,File file,String fileName) throws Exception {
        byte[] bytes;
        try(InputStream input=new FileInputStream(file);ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[4096];int count;
            while((count=input.read(buffer))!=-1) {
                if(output.size()+count>512*1024)break;
                output.write(buffer,0,count);
            }
            bytes=output.toByteArray();
        }
        String content=new String(bytes,StandardCharsets.UTF_8);
        ScrollView scroll=new ScrollView(activity);
        TextView text=new TextView(activity);
        text.setText(content);
        text.setTextColor(NAVY);
        text.setTextSize(12);
        text.setPadding(dp(activity,14),dp(activity,12),dp(activity,14),dp(activity,12));
        scroll.addView(text);
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView note=new TextView(activity);
        note.setText("Private in-app text preview · temporary copy is removed when closed");
        note.setTextColor(MUTED);
        note.setTextSize(9);
        note.setGravity(Gravity.CENTER);
        root.addView(note,new LinearLayout.LayoutParams(-1,dp(activity,30)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(fileName).setView(root).setNegativeButton("Close",null).create();
        dialog.setOnDismissListener(d->deleteFile(file));
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private static void showPdfPreview(Activity activity,File file,String fileName) throws Exception {
        ParcelFileDescriptor descriptor=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try { renderer=new PdfRenderer(descriptor); }
        catch(Exception error) { descriptor.close();throw error; }
        if(renderer.getPageCount()<=0) {
            renderer.close();descriptor.close();throw new IllegalStateException("This PDF has no readable pages.");
        }

        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity,8),dp(activity,8),dp(activity,8),dp(activity,8));
        ImageView image=new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(0xFFE7ECEA);
        root.addView(image,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout controls=new LinearLayout(activity);
        controls.setGravity(Gravity.CENTER);
        Button previous=new Button(activity);previous.setText("‹ Previous");previous.setAllCaps(false);
        TextView pageLabel=new TextView(activity);pageLabel.setTextColor(NAVY);pageLabel.setTextSize(10);pageLabel.setGravity(Gravity.CENTER);
        Button next=new Button(activity);next.setText("Next ›");next.setAllCaps(false);
        controls.addView(previous,new LinearLayout.LayoutParams(0,dp(activity,44),1));
        controls.addView(pageLabel,new LinearLayout.LayoutParams(dp(activity,76),dp(activity,44)));
        controls.addView(next,new LinearLayout.LayoutParams(0,dp(activity,44),1));
        root.addView(controls);
        TextView note=new TextView(activity);
        note.setText("Private PDF preview · temporary copy is removed when closed");
        note.setTextColor(MUTED);note.setTextSize(8);note.setGravity(Gravity.CENTER);
        root.addView(note,new LinearLayout.LayoutParams(-1,dp(activity,26)));

        PdfPreviewState state=new PdfPreviewState(renderer,descriptor,image,pageLabel);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(fileName).setView(root).setNegativeButton("Close",null).create();
        previous.setOnClickListener(v->{if(state.pageIndex>0){state.pageIndex--;renderPdfPage(activity,state);}});
        next.setOnClickListener(v->{if(state.pageIndex<renderer.getPageCount()-1){state.pageIndex++;renderPdfPage(activity,state);}});
        dialog.setOnDismissListener(d->{
            if(state.bitmap!=null&&!state.bitmap.isRecycled())state.bitmap.recycle();
            try { state.renderer.close(); } catch(Exception ignored) {}
            try { state.descriptor.close(); } catch(Exception ignored) {}
            deleteFile(file);
        });
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
        renderPdfPage(activity,state);
    }

    private static void renderPdfPage(Activity activity,PdfPreviewState state) {
        try(PdfRenderer.Page page=state.renderer.openPage(state.pageIndex)) {
            int availableWidth=Math.max(320,activity.getResources().getDisplayMetrics().widthPixels-dp(activity,38));
            int availableHeight=Math.max(480,activity.getResources().getDisplayMetrics().heightPixels-dp(activity,190));
            float scale=Math.min((float)availableWidth/page.getWidth(),(float)availableHeight/page.getHeight());
            int width=Math.max(1,Math.round(page.getWidth()*scale));
            int height=Math.max(1,Math.round(page.getHeight()*scale));
            Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            if(state.bitmap!=null&&!state.bitmap.isRecycled())state.bitmap.recycle();
            state.bitmap=bitmap;
            state.image.setImageBitmap(bitmap);
            state.pageLabel.setText((state.pageIndex+1)+" / "+state.renderer.getPageCount());
        } catch(Exception error) {
            Toast.makeText(activity,"Could not render this PDF page.",Toast.LENGTH_SHORT).show();
        }
    }

    private static void openWithExternalViewer(Activity activity,File file,String fileName,String mime) {
        try {
            Uri uri=FileProvider.getUriForFile(activity,activity.getPackageName()+".fileprovider",file);
            Intent view=new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(uri,mime==null||mime.isEmpty()?"application/octet-stream":mime);
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            externalPreviewFiles.add(file);
            activity.startActivity(Intent.createChooser(view,"Open "+fileName+" · temporary preview"));
            Toast.makeText(activity,"Opened in your document app. The temporary copy is cleared when you return.",Toast.LENGTH_LONG).show();
        } catch(Exception error) {
            externalPreviewFiles.remove(file);
            deleteFile(file);
            Toast.makeText(activity,"Install a compatible document viewer to open this file. No permanent download was saved.",Toast.LENGTH_LONG).show();
        }
    }

    static final class CacheStats {
        long bytes;
        int files;
    }

    interface StorageClearCallback {
        void complete(long freedBytes,int removedFiles);
    }

    /** Measures only private, temporary Messenger preview copies; never business/offline records. */
    static CacheStats getTemporaryPreviewCacheStats(Context context) {
        CacheStats stats=new CacheStats();
        if(context==null)return stats;
        collectCacheStats(new File(context.getCacheDir(),"chat-preview"),stats);
        // Older attachment previews from previous app versions used this private cache path.
        collectCacheStats(new File(context.getCacheDir(),"reports/chat"),stats);
        return stats;
    }

    private static void collectCacheStats(File file,CacheStats stats) {
        if(file==null||!file.exists())return;
        if(file.isDirectory()) {
            File[] children=file.listFiles();
            if(children!=null)for(File child:children)collectCacheStats(child,stats);
            return;
        }
        stats.bytes+=Math.max(0L,file.length());
        stats.files++;
    }

    /** Stops an active voice note and clears only temporary private chat-preview files. */
    static void clearTemporaryPreviewCache(Context context,StorageClearCallback callback) {
        if(context==null) {
            if(callback!=null)callback.complete(0L,0);
            return;
        }
        MAIN.post(()->{
            stopAudioPlayback();
            // External document viewers are closed before their temporary grants/copies are cleared.
            CacheStats externalRemoved=new CacheStats();
            for(File file:new ArrayList<>(externalPreviewFiles)) {
                if(file!=null&&file.exists()) {
                    long size=Math.max(0L,file.length());
                    deleteFile(file);
                    if(!file.exists()) {
                        externalRemoved.bytes+=size;
                        externalRemoved.files++;
                    }
                }
            }
            externalPreviewFiles.clear();
            Context app=context.getApplicationContext();
            new Thread(()->{
                CacheStats before=getTemporaryPreviewCacheStats(app);
                CacheStats removed=new CacheStats();
                mergeCacheStats(removed,deleteCacheTree(new File(app.getCacheDir(),"chat-preview")));
                mergeCacheStats(removed,deleteCacheTree(new File(app.getCacheDir(),"reports/chat")));
                long remaining=Math.max(0L,before.bytes-getTemporaryPreviewCacheStats(app).bytes);
                long freed=externalRemoved.bytes+Math.max(removed.bytes,remaining);
                int count=externalRemoved.files+Math.max(removed.files,before.files-getTemporaryPreviewCacheStats(app).files);
                MAIN.post(()->{if(callback!=null)callback.complete(freed,count);});
            },"PrimeTradeChatCacheCleanup").start();
        });
    }

    private static void mergeCacheStats(CacheStats target,CacheStats source) {
        if(target==null||source==null)return;
        target.bytes+=source.bytes;
        target.files+=source.files;
    }

    private static CacheStats deleteCacheTree(File file) {
        CacheStats removed=new CacheStats();
        if(file==null||!file.exists())return removed;
        if(file.isDirectory()) {
            File[] children=file.listFiles();
            if(children!=null)for(File child:children)mergeCacheStats(removed,deleteCacheTree(child));
            // Remove empty private cache folders only; a failed removal is harmless.
            try { file.delete(); } catch(Exception ignored) {}
        } else {
            long size=Math.max(0L,file.length());
            try {
                if(file.delete()) {
                    removed.bytes=size;
                    removed.files=1;
                }
            } catch(Exception ignored) {}
        }
        return removed;
    }

    /** Called when MainActivity returns from an external document viewer. */
    static void onHostResume(Context context) {
        Iterator<File> iterator=externalPreviewFiles.iterator();
        while(iterator.hasNext()) {
            File file=iterator.next();
            deleteFile(file);
            iterator.remove();
        }
        long cutoff=System.currentTimeMillis()-30L*60L*1000L;
        cleanOldCacheFiles(new File(context.getCacheDir(),"chat-preview"),cutoff);
        // Remove stale copies created by the older attachment opener in prior app versions.
        cleanOldCacheFiles(new File(context.getCacheDir(),"reports/chat"),cutoff);
    }

    private static void cleanOldCacheFiles(File folder,long cutoff) {
        File[] files=folder.listFiles();
        if(files==null)return;
        for(File file:files) {
            if(file.isDirectory())cleanOldCacheFiles(file,cutoff);
            else if(file.lastModified()<cutoff)deleteFile(file);
        }
    }

    private static GradientDrawable roundDrawable(int color,int radius) {
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);drawable.setCornerRadius(radius);return drawable;
    }

    private static int dp(Context context,float value) {
        return (int)(value*context.getResources().getDisplayMetrics().density+0.5f);
    }

    private static void deleteFile(File file) {
        if(file!=null&&file.exists())try { file.delete(); } catch(Exception ignored) {}
    }

    private static String safeMessage(Exception error) {
        String value=error.getMessage();
        return value==null||value.trim().isEmpty()?"Messenger attachment could not be completed.":value;
    }

    private static final class AudioSession {
        final String key,conversationId;
        final long messageId;
        final int durationSeconds;
        AudioControls controls;
        MediaPlayer player;
        File file;
        String mime,status="Ready to play";
        int totalMs;
        float speed=1f;
        boolean loading,prepared,playing;
        AudioSession(String key,String conversationId,long messageId,int duration) {
            this.key=key;this.conversationId=conversationId;this.messageId=messageId;this.durationSeconds=Math.max(1,duration);
            this.totalMs=this.durationSeconds*1000;
        }
    }

    private static final class AudioControls {
        final Button play,remove,speed;
        final SeekBar seek;
        final TextView elapsed,state;
        AudioControls(Button play,Button remove,Button speed,SeekBar seek,TextView elapsed,TextView state) {
            this.play=play;this.remove=remove;this.speed=speed;this.seek=seek;this.elapsed=elapsed;this.state=state;
        }
    }

    private static final class PdfPreviewState {
        final PdfRenderer renderer;
        final ParcelFileDescriptor descriptor;
        final ImageView image;
        final TextView pageLabel;
        int pageIndex=0;
        Bitmap bitmap;
        PdfPreviewState(PdfRenderer renderer,ParcelFileDescriptor descriptor,ImageView image,TextView pageLabel) {
            this.renderer=renderer;this.descriptor=descriptor;this.image=image;this.pageLabel=pageLabel;
        }
    }
}
