package test.local.voiceprobe;
import android.app.Activity; import android.os.Bundle; import android.util.Log; import android.webkit.*; import java.io.*;
public class MainActivity extends Activity {
 private String variant;
 @Override public void onCreate(Bundle b){super.onCreate(b); variant=getIntent().getStringExtra("variant"); if(!"old".equals(variant))variant="new";
 WebView w=new WebView(this); w.getSettings().setJavaScriptEnabled(true); w.getSettings().setAllowFileAccess(false); w.getSettings().setAllowContentAccess(false); w.getSettings().setDomStorageEnabled(false);
 w.addJavascriptInterface(new Object(){ @JavascriptInterface public void result(int id,String text){Log.i("VoiceProbe","RESULT nonempty="+(!text.trim().isEmpty()));} @JavascriptInterface public void failure(int id,String stage){Log.e("VoiceProbe","FAIL category="+stage.replaceAll("[^A-Za-z0-9_-]", ""));} },"EvoSpeech");
 w.setWebChromeClient(new WebChromeClient(){public boolean onConsoleMessage(ConsoleMessage m){Log.e("VoiceProbe","CONSOLE line="+m.lineNumber()+" kind="+m.messageLevel());return true;}});
 w.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
 @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){String p=r.getUrl().getPath(); Log.i("VoiceProbe","RESOURCE "+(p.startsWith("/audio/")?"/audio/session":p)); try { if(!"https".equals(r.getUrl().getScheme())||!"localhost".equals(r.getUrl().getHost()))throw new Exception(); String asset=p.startsWith("/audio/")?"fixture.pcm":variant+p; String mime=p.endsWith(".js")?"text/javascript":p.endsWith(".html")?"text/html":p.endsWith(".wasm")?"application/wasm":"application/octet-stream"; return new WebResourceResponse(mime,null,getAssets().open(asset)); }catch(Exception e){return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}}
 @Override public void onPageFinished(WebView v,String url){Log.i("VoiceProbe","PAGE "+variant); v.evaluateJavascript("transcribe(1)",null);}
 }); setContentView(w); w.loadUrl("https://localhost/voice/index.html");
 }
}