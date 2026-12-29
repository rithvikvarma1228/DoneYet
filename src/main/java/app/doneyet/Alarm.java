package app.doneyet;
import android.app.*;
import android.content.*;
import android.media.*;
import android.provider.Settings;
import java.time.*;
import org.json.*;
public class Alarm extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  PendingResult pending=goAsync();
  new Thread(()->{
   try{
    Store.sync(c,false);
    Store.change(c,new JSONObject());
   }catch(Exception e){android.util.Log.e("DoneYet","Alarm failed",e);}
   finally{pending.finish();}
  }).start();
 }
 static long at(String time){
  return LocalDate.now().atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
 }
 static void schedule(Context c,JSONObject s)throws Exception{
  long now=System.currentTimeMillis();
  long next=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
  if(!s.optString("user").isEmpty()){
   if(now>=s.optLong("poll"))s.put("poll",now+900000L);
   next=Math.min(next,s.getLong("poll"));
  }
  if(s.optBoolean("alerts")){
   JSONArray a=Store.rows(s);
   JSONObject sent=s.getJSONObject("events");
   StringBuilder report=new StringBuilder();
   for(int i=0;i<a.length();i++){
    JSONObject g=a.getJSONObject(i);
    String title=g.getString("title"),key=g.getString("id")+g.getString("time");
    boolean done=g.getInt("n")>=g.getInt("target");
    report.append(done?"✓ ":g.has("skip")?"Skipped · ":"Incomplete · ").append(title).append("\n");
    if(done||g.has("skip")){
     c.getSystemService(NotificationManager.class).cancel(key.hashCode());
     continue;
    }
    long due=at(g.getString("time"));
    if(due>now){next=Math.min(next,due);continue;}
    if(now-due>5400000L)continue;
    boolean stale=Store.linked(s,g)&&(s.optBoolean("error")||now-s.optLong("synced")>1200000L);
    if(!sent.has(key)){
     show(c,key.hashCode(),title,stale?"Check progress · LeetCode unavailable":g.getInt("n")+" / "+g.getInt("target")+" completed",false);
     sent.put(key,now);
    }
    if(s.optBoolean("calls")&&!s.optBoolean("ride")&&!sent.has(key+"ring")){
     long follow=sent.getLong(key)+s.optInt("delay",15)*60000L;
     if(follow>now)next=Math.min(next,follow);
     else if(!stale&&now>=at("08:00")&&now<at("22:00")){
      show(c,key.hashCode(),title,"Still pending · Tap to check in",true);
      sent.put(key+"ring",true);
     }
    }
   }
   long night=at(s.getString("review"));
   if(night>now)next=Math.min(next,night);
   else if(!sent.has("night")){
    show(c,121,"Daily review",report.toString(),false);
    sent.put("night",true);
   }
  }
  PendingIntent pi=PendingIntent.getBroadcast(c,1,new Intent(c,Alarm.class),PendingIntent.FLAG_IMMUTABLE);
  c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,pi);
 }
 static void show(Context c,int id,String title,String text,boolean ring){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  String channel=ring?"follow":"daily";
  NotificationChannel nc=new NotificationChannel(channel,ring?"Ringtone follow-ups":"Goals and reviews",ring?4:3);
  if(ring){
   nc.setSound(Settings.System.DEFAULT_RINGTONE_URI,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
   nc.enableVibration(true);
   nm.cancel(id);
  }
  nm.createNotificationChannel(nc);
  Notification.Builder b=new Notification.Builder(c,channel).setSmallIcon(R.drawable.tick).setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Setup.class),PendingIntent.FLAG_IMMUTABLE));
  if(ring)b.setTimeoutAfter(25000);
  nm.notify(id,b.build());
 }
}
