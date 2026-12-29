package app.doneyet;
import android.app.*;
import android.content.*;
import android.os.*;
import android.webkit.*;
import android.view.WindowInsets;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.provider.Settings;
import java.util.*;
import org.json.*;
public class Setup extends Activity {
 WebView web;
 public void onCreate(Bundle b){
  super.onCreate(b);
  web=new WebView(this);
  web.setBackgroundColor(0xff101112);
  // Inset the container. WebView can ignore padding on the page itself.
  android.widget.FrameLayout frame=new android.widget.FrameLayout(this);
  frame.setBackgroundColor(0xff101112);
  frame.addView(web);
  if(Build.VERSION.SDK_INT>=30){
   // Let the outer frame own all safe-area spacing, including in landscape.
   getWindow().setDecorFitsSystemWindows(false);
   frame.setOnApplyWindowInsetsListener((v,in)->{
    int types=WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
    android.graphics.Insets safe=in.getInsetsIgnoringVisibility(types);
    int keyboard=in.getInsets(WindowInsets.Type.ime()).bottom;
    v.setPadding(safe.left,safe.top,safe.right,Math.max(safe.bottom,keyboard));
    return WindowInsets.CONSUMED;
   });
  }else{
   frame.setOnApplyWindowInsetsListener((v,in)->{
    int left=in.getSystemWindowInsetLeft(),top=in.getSystemWindowInsetTop();
    int right=in.getSystemWindowInsetRight(),bottom=in.getSystemWindowInsetBottom();
    if(Build.VERSION.SDK_INT>=28 && in.getDisplayCutout()!=null){
     android.view.DisplayCutout cutout=in.getDisplayCutout();
     left=Math.max(left,cutout.getSafeInsetLeft());
     top=Math.max(top,cutout.getSafeInsetTop());
     right=Math.max(right,cutout.getSafeInsetRight());
     bottom=Math.max(bottom,cutout.getSafeInsetBottom());
    }
    v.setPadding(left,top,right,bottom);
    return in.consumeSystemWindowInsets();
   });
  }
  setContentView(frame);
  frame.post(frame::requestApplyInsets);
  web.getSettings().setJavaScriptEnabled(true);
  web.getSettings().setDomStorageEnabled(true);
  web.getSettings().setAllowFileAccess(false);
  web.getSettings().setAllowContentAccess(false);
  web.setWebChromeClient(new WebChromeClient());
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest req){
    Uri uri=req.getUrl();
    if("https".equals(uri.getScheme())&&"leetcode.com".equals(uri.getHost()))try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception ignored){}
    return true;
   }
   public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest req){
    String name=req.getUrl().getPath().substring(1);
    if("appassets.androidplatform.net".equals(req.getUrl().getHost())&&name.matches("[a-z]+[.][a-z0-9]+"))try{
     String ext=name.split("[.]")[1];
     String type=ext.equals("js")?"application/javascript":ext.equals("svg")?"image/svg+xml":ext.equals("woff2")?"font/woff2":"text/"+ext;
     return new WebResourceResponse(type,ext.equals("woff2")?null:"UTF-8",getAssets().open(name));
    }catch(Exception ignored){}
    return new WebResourceResponse("text/plain","UTF-8",null);
   }
  });
  web.addJavascriptInterface(new Bridge(),"Device");
  web.loadUrl("https://appassets.androidplatform.net/index.html");
  if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
 }
 void refresh(){web.post(()->web.evaluateJavascript("window.refreshed && refreshed()",null));}
 public void onResume(){super.onResume();refresh();flush(false);}
 void flush(boolean force){new Thread(()->{Store.sync(this,force);refresh();}).start();}
 public void onRequestPermissionsResult(int code,String[] names,int[] results){super.onRequestPermissionsResult(code,names,results);refresh();}
 public void onBackPressed(){web.evaluateJavascript("if(document.querySelector('dialog[open]'))dlg.close();else if(page)go(0);else Device.leave()",null);}
 public class Bridge{
  @JavascriptInterface public void leave(){runOnUiThread(()->moveTaskToBack(true));}
  @JavascriptInterface public String request(String json){
   try{
    JSONObject b=new JSONObject(json);
    String result=Store.change(Setup.this,b);
    if("settings".equals(b.optString("action")))flush(true);
    return result;
   }catch(Exception e){android.util.Log.e("DoneYet","Update failed",e);return "null";}
  }
  @JavascriptInterface public void sync(){flush(true);}
  @JavascriptInterface public void notifications(){runOnUiThread(()->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));}
  @JavascriptInterface public void speak(){runOnUiThread(()->{
   try{startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true),2);}catch(Exception ignored){}
  });}
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code==2&&result==RESULT_OK&&data!=null){
   ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
   if(words!=null&&!words.isEmpty())web.evaluateJavascript("if(document.querySelector('[name=phrase]'))document.querySelector('[name=phrase]').value="+JSONObject.quote(words.get(0)),null);
  }
 }
}
