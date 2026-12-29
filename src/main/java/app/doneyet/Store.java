package app.doneyet;
import android.content.*;
import android.app.*;
import org.json.*;
import java.time.*;
import java.util.*;
import java.io.*;
import java.net.*;
class Store {
 static String day(){return LocalDate.now().toString();}
 static JSONObject load(Context c)throws Exception{
  String raw=c.getSharedPreferences("local",0).getString("data",null);
  JSONObject s;
  if(raw==null){
   s=new JSONObject("{days:{},templates:[],solved:{},ideas:[],user:'',review:'22:00',delay:15}");
   // IDs 1 and 2 belonged to the retired starter goals.
   String[] items={"Solve LeetCode problems|Coding|19:00","Evening workout|Fitness|18:00","Read 10 pages|Learning|21:00"};
   for(int j=0;j<items.length;j++){
    String[] v=items[j].split("[|]");
    s.getJSONArray("templates").put(new JSONObject().put("title",v[0]).put("cat",v[1]).put("time",v[2]).put("id",j==0?"0":String.valueOf(j+2)).put("target",j==0?3:1).put("daily",true).put("auto",j==0).put("n",0));
   }
  }else s=new JSONObject(raw);
  String d=day();
  if(!d.equals(s.optString("date"))){
   s.put("date",d).put("events",new JSONObject());
   if(!s.getJSONObject("days").has(d))s.getJSONObject("days").put(d,new JSONArray(s.getJSONArray("templates").toString()));
  }
  if(!s.optBoolean("starterCleanup")){
   removeRetired(c,s.getJSONArray("templates"));
   removeRetired(c,rows(s));
   s.put("starterCleanup",true);
  }
  return s.put("now",LocalTime.now().toString().substring(0,5)).put("alerts",c.getSystemService(NotificationManager.class).areNotificationsEnabled()).put("ready",true);
 }
 // Leave history, user-created goals and renamed starters alone.
 static void removeRetired(Context c,JSONArray list)throws Exception{
  for(int i=list.length()-1;i>=0;i--){
   JSONObject g=list.getJSONObject(i);
   String id=g.optString("id"),title=g.optString("title");
   if(("1".equals(id)&&"Shoot a motovlog".equals(title))||
      ("2".equals(id)&&"Edit ride footage".equals(title))){
    c.getSystemService(NotificationManager.class).cancel((id+g.optString("time")).hashCode());
    list.remove(i);
   }
  }
 }
 static JSONArray rows(JSONObject s)throws Exception{return s.getJSONObject("days").getJSONArray(s.getString("date"));}
 static boolean linked(JSONObject s,JSONObject g){return g.optBoolean("auto")&&!s.optString("user").isEmpty();}
 static void save(Context c,JSONObject s)throws Exception{
  JSONArray a=rows(s), solved=s.getJSONObject("solved").optJSONArray(day());
  for(int j=0;j<a.length();j++){
   JSONObject g=a.getJSONObject(j);
   if(linked(s,g))g.put("n",solved==null?0:solved.length());
  }
  Alarm.schedule(c,s);
  c.getSharedPreferences("local",0).edit().putString("data",s.toString()).apply();
  Goals.update(c,s);
 }
 static synchronized String change(Context c,JSONObject b)throws Exception{
  JSONObject s=load(c);
  if(b.has("date")&&!day().equals(b.getString("date")))return s.put("changed",true).toString();
  String act=b.optString("action"),id=b.optString("id");
  JSONArray a=rows(s),templates=s.getJSONArray("templates");
  JSONObject g=null;
  int index=-1;
  for(int j=0;j<a.length();j++)if(id.equals(a.getJSONObject(j).getString("id"))){g=a.getJSONObject(j);index=j;}
  if(b.has("ideas"))s.put("ideas",b.getJSONArray("ideas"));
  if(act.equals("settings")){
   String user=b.getString("user").trim();
   if(!user.matches("[a-zA-Z0-9_-]{0,50}"))throw new Exception("Bad name");
   if(!user.equals(s.getString("user"))){
    s.put("user",user).put("solved",new JSONObject()).put("error",false);s.remove("synced");
   }
   for(String k:new String[]{"ride","review","calls","delay"})s.put(k,b.get(k));
  }
  if(act.equals("edit")||act.equals("delete")){
   for(int j=templates.length()-1;j>=0;j--)if(id.equals(templates.getJSONObject(j).optString("id")))templates.remove(j);
   if(act.equals("delete")){if(index>=0)a.remove(index);}
   else{
    JSONObject t=new JSONObject().put("n",0).put("id",g==null?UUID.randomUUID().toString():id).put("target",Math.max(1,b.getInt("target")));
    for(String key:new String[]{"title","time","cat","auto","daily"})t.put(key,b.get(key));
    if(t.getBoolean("daily"))templates.put(t);
    JSONObject row=new JSONObject(t.toString());
    if(g==null)a.put(row);else{
     row.put("n",Math.min(g.getInt("n"),t.getInt("target"))).put("checks",g.opt("checks"));
     a.put(index,row);
    }
   }
  }
  if(g!=null){
   if(act.equals("progress")&&!linked(s,g)){
    g.put("n",Math.min(g.getInt("target"),Math.max(0,b.getInt("n"))));g.remove("skip");
   }
   if(b.has("checks"))g.put("checks",b.get("checks"));
   if(act.equals("skip")){
    if(b.optString("time").isEmpty())g.put("skip",b.get("reason"));
    else{g.remove("skip");g.put("time",b.getString("time")).put("reason",b.get("reason"));}
   }
  }
  save(c,s);return s.toString();
 }
 static boolean busy;
 static void sync(Context c,boolean force){
  String user;
  synchronized(Store.class){
   try{
    JSONObject s=load(c);user=s.getString("user");
    if(user.isEmpty()||busy||(!force&&System.currentTimeMillis()-s.optLong("synced")<300000))return;
    busy=true;
   }catch(Exception e){return;}
  }
  JSONArray data=null;
  try{
   HttpURLConnection conn=(HttpURLConnection)new URL("https://leetcode.com/graphql/").openConnection();
   conn.setConnectTimeout(3000);conn.setReadTimeout(4000);conn.setDoOutput(true);
   conn.setRequestProperty("Content-Type","application/json");
   conn.setRequestProperty("Referer","https://leetcode.com/");
   String query="{matchedUser(username:\""+user+"\"){username} recentAcSubmissionList(username:\""+user+"\",limit:20){titleSlug timestamp}}";
   try(OutputStream out=conn.getOutputStream()){out.write(new JSONObject().put("query",query).toString().getBytes("UTF-8"));}
   try(Scanner scanner=new Scanner(conn.getInputStream(),"UTF-8")){
    JSONObject result=new JSONObject(scanner.useDelimiter("\\A").next()).getJSONObject("data");
    if(!result.isNull("matchedUser"))data=result.getJSONArray("recentAcSubmissionList");
   }
  }catch(Exception ignored){}
  synchronized(Store.class){
   busy=false;
   try{
    JSONObject s=load(c);
    if(!user.equals(s.getString("user")))return;
    s.put("error",data==null);
    if(data!=null){
     JSONObject solved=s.getJSONObject("solved");
     for(int i=0;i<data.length();i++){
      JSONObject submission=data.getJSONObject(i);
      String d=Instant.ofEpochSecond(submission.getLong("timestamp")).atZone(ZoneId.systemDefault()).toLocalDate().toString();
      String slug=submission.getString("titleSlug");
      if(!solved.has(d))solved.put(d,new JSONArray());
      JSONArray list=solved.getJSONArray(d);
      boolean seen=false;
      for(int k=0;k<list.length();k++)if(slug.equals(list.getString(k)))seen=true;
      if(!seen)list.put(slug);
     }
     s.put("synced",System.currentTimeMillis());
    }
    save(c,s);
   }catch(Exception e){android.util.Log.e("DoneYet","Sync failed",e);}
  }
 }
}
