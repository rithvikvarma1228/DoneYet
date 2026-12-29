package app.doneyet;
import android.app.PendingIntent;
import android.appwidget.*;
import android.widget.RemoteViews;
import android.content.*;
import java.io.*;
import java.net.*;
import org.json.*;
public class Goals extends AppWidgetProvider {
 private static PendingIntent tap(Context c,int code,String id,String day){
  Intent i=new Intent(c,Goals.class).setAction("refresh").putExtra("id",id).putExtra("date",day);
  return PendingIntent.getBroadcast(c,code,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 }
 @Override public void onReceive(Context c,Intent i){
  if(!"refresh".equals(i.getAction())&&!AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(i.getAction()))return;
  try{
    Store.change(c,new JSONObject().put("action","progress").put("n",Integer.MAX_VALUE).put("id",i.getStringExtra("id")).put("date",i.getStringExtra("date")));
  }catch(Exception ignored){}
 }
 static void update(Context c,JSONObject data)throws Exception{
    if(AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,Goals.class)).length==0)return;
    RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.goals);
    view.setOnClickPendingIntent(R.id.status,tap(c,0,"",data.getString("date")));
    JSONArray goals=Store.rows(data);
    view.removeAllViews(R.id.list);
    for(int j=0;j<Math.min(5,goals.length());j++){
     JSONObject g=goals.getJSONObject(j);
     boolean complete=g.getInt("n")>=g.getInt("target");
     RemoteViews row=new RemoteViews(c.getPackageName(),R.layout.goal);
     row.setTextViewText(R.id.item,(complete?"✓  ":"○  ")+g.getString("title")+"   "+g.getInt("n")+"/"+g.getInt("target"));
     if(!complete&&!Store.linked(data,g))row.setOnClickPendingIntent(R.id.item,tap(c,j+1,g.getString("id"),data.getString("date")));
     view.addView(R.id.list,row);
    }
    AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c,Goals.class),view);
 }
}
