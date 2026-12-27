package zw.co.rideprofit;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import android.graphics.Rect;

public class MainActivity extends Activity {
    private static final int PICK=11, SAVE=12, FILE=13, OVERLAY=14;
    private static final String PAGE="file:///android_asset/index.html";
    private WebView web; private boolean ready=false;
    private Uri pendingImage; private String pendingExport; private ValueCallback<Uri[]> fileCallback;
    private TextRecognizer recognizer;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        web=new WebView(this); setContentView(web);
        WebSettings w=web.getSettings(); w.setJavaScriptEnabled(true); w.setDomStorageEnabled(true);
        w.setAllowFileAccess(false); w.setAllowContentAccess(true); w.setAllowFileAccessFromFileURLs(false); w.setAllowUniversalAccessFromFileURLs(false); w.setBlockNetworkLoads(true);
        web.addJavascriptInterface(new Bridge(),"RideNative");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r){return !PAGE.equals(r.getUrl().toString());}
            @Override public void onPageFinished(WebView v,String url){if(PAGE.equals(url)){ready=true;if(pendingImage!=null){Uri u=pendingImage;pendingImage=null;scan(u);}}}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null); fileCallback=cb;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                try{startActivityForResult(i,FILE);return true;}catch(Exception e){fileCallback.onReceiveValue(null);fileCallback=null;return false;}
            }
        });
        recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        acceptShare(getIntent()); web.loadUrl(PAGE);
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);acceptShare(i);}
    private void acceptShare(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())&&i.getType()!=null&&i.getType().startsWith("image/")){Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null){if(ready)scan(u);else pendingImage=u;}}}
    private void call(String name,String value){if(!isFinishing()&&web!=null)web.evaluateJavascript("window."+name+"("+JSONObject.quote(value)+")",null);}
    private void msg(String value){if(ready)call("rideNativeMessage",value);else Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
    private void scan(Uri uri){
        try{InputImage img=InputImage.fromFilePath(this,uri);msg("Reading screenshot on device…");
            recognizer.process(img).addOnSuccessListener(result->{
                ArrayList<com.google.mlkit.vision.text.Text.Line> lines=new ArrayList<>();
                for(com.google.mlkit.vision.text.Text.TextBlock block:result.getTextBlocks())lines.addAll(block.getLines());
                lines.sort(Comparator.comparingInt(l->{Rect r=l.getBoundingBox();return r==null?0:r.centerY();}));
                StringBuilder ordered=new StringBuilder();for(com.google.mlkit.vision.text.Text.Line l:lines)ordered.append(l.getText()).append('\n');
                call("receiveRideOCR",ordered.length()==0?result.getText():ordered.toString());
            }).addOnFailureListener(e->msg("Could not read screenshot. Enter the ride manually."));
        }catch(Exception e){msg("Could not open image. Choose a saved screenshot.");}
    }
    private void floating(){if(!Settings.canDrawOverlays(this)){try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY);}catch(Exception e){msg("Overlay permission is unavailable.");}}else startOverlay();}
    private void startOverlay(){try{startForegroundService(new Intent(this,FloatService.class));msg("Floating calculator enabled. Use only while parked.");}catch(Exception e){msg("Could not start floating calculator.");}}
    private class Bridge {
        @JavascriptInterface public void pickScreenshot(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),PICK);}catch(Exception e){msg("Image picker unavailable.");}});}
        @JavascriptInterface public void startFloating(){runOnUiThread(()->floating());}
        @JavascriptInterface public void setRates(String json){try{new JSONObject(json);getSharedPreferences("rideprofit",MODE_PRIVATE).edit().putString("rates",json).apply();}catch(Exception ignored){}}
        @JavascriptInterface public void exportFile(String name,String data,String mime){runOnUiThread(()->{try{pendingExport=data;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,SAVE);}catch(Exception e){pendingExport=null;msg("Export unavailable.");}});}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==OVERLAY){if(Settings.canDrawOverlays(this))startOverlay();else msg("Overlay permission not granted.");return;}
        Uri uri=data==null?null:data.getData();
        if(request==PICK&&result==RESULT_OK&&uri!=null)scan(uri);
        else if(request==FILE&&fileCallback!=null){fileCallback.onReceiveValue(result==RESULT_OK&&uri!=null?new Uri[]{uri}:null);fileCallback=null;}
        else if(request==SAVE){if(result==RESULT_OK&&uri!=null&&pendingExport!=null){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new Exception();out.write(pendingExport.getBytes(StandardCharsets.UTF_8));msg("Export saved.");}catch(Exception e){msg("Could not save export.");}}pendingExport=null;}
    }
    @Override protected void onDestroy(){if(recognizer!=null)recognizer.close();if(web!=null){web.removeJavascriptInterface("RideNative");web.destroy();web=null;}super.onDestroy();}
}
