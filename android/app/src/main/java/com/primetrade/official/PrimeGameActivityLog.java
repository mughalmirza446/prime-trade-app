package com.primetrade.official;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
/** Device-local game achievements and player-only notifications. */
public final class PrimeGameActivityLog {
 private static final String PREFS="pt_game_activity",KEY="events",CHANNEL="prime_trade_game_activity";
 private static final int MAX_EVENTS=40;
 private PrimeGameActivityLog(){}
 public static void record(Context context,String game,String title,String detail){
  if(context==null)return;
  try{
   Context app=context.getApplicationContext();SharedPreferences prefs=app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
   JSONArray old=new JSONArray(prefs.getString(KEY,"[]")),next=new JSONArray();JSONObject event=new JSONObject();
   event.put("game",safe(game,48));event.put("title",safe(title,100));event.put("detail",safe(detail,220));
   event.put("created_at",System.currentTimeMillis());next.put(event);
   for(int i=0;i<old.length()&&next.length()<MAX_EVENTS;i++){JSONObject row=old.optJSONObject(i);if(row!=null)next.put(row);}
   prefs.edit().putString(KEY,next.toString()).apply();
   postPlayerNotification(app,safe(game,48)+" · "+safe(title,100),safe(detail,220));
  }catch(Exception ignored){}
 }
 public static void recordAppUpdateIfNew(Context context,String version){
  if(context==null||version==null||version.trim().isEmpty())return;
  try{
   SharedPreferences prefs=context.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);
   String clean=safe(version,32);if(clean.equals(prefs.getString("last_update_notice","")))return;
   prefs.edit().putString("last_update_notice",clean).apply();
   record(context,"PRIME TRADE","New app update available","Version "+clean+" is ready. Open Game App Settings to install it.");
  }catch(Exception ignored){}
 }
 private static void postPlayerNotification(Context context,String title,String detail){
  try{
   if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
   NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);if(manager==null)return;
   if(Build.VERSION.SDK_INT>=26){NotificationChannel channel=new NotificationChannel(CHANNEL,"Game achievements & updates",NotificationManager.IMPORTANCE_DEFAULT);
    channel.setDescription("Personal PRIME TRADE game achievements and app updates only.");manager.createNotificationChannel(channel);}
   Intent launch=context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());PendingIntent pi=null;
   if(launch!=null){launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    pi=PendingIntent.getActivity(context,Math.abs((title+detail).hashCode()),launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
   Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
   b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText(detail)
    .setStyle(new Notification.BigTextStyle().bigText(detail)).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS);
   if(pi!=null)b.setContentIntent(pi);manager.notify((int)(System.currentTimeMillis()&0x7fffffff),b.build());
  }catch(Exception ignored){}
 }
 public static JSONArray read(Context context){
  if(context==null)return new JSONArray();
  try{JSONArray rows=new JSONArray(context.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"[]"));
   JSONArray safe=new JSONArray();for(int i=0;i<rows.length()&&i<MAX_EVENTS;i++){JSONObject row=rows.optJSONObject(i);if(row!=null)safe.put(row);}return safe;
  }catch(Exception ignored){return new JSONArray();}
 }
 private static String safe(String value,int max){String s=String.valueOf(value==null?"":value).trim();return s.length()>max?s.substring(0,max):s;}
}
