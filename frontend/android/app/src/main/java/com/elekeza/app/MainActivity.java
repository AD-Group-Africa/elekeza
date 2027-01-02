package com.elekeza.app;

import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;

public class MainActivity extends BridgeActivity {

    private SpeechBridge speech;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WebView page = getBridge().getWebView();
        speech = new SpeechBridge(this, page);
        page.addJavascriptInterface(speech, "ElekezaSpeech");

        // A test build starts on a page that asks for the server's address, so it
        // must stay in the app when that address opens. A release build knows its
        // one server and sends every other link to the phone's browser.
        boolean testBuild = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (testBuild) {
            getBridge().setWebViewClient(new BridgeWebViewClient(getBridge()) {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    String scheme = request.getUrl().getScheme();
                    if ("http".equals(scheme) || "https".equals(scheme)) return false;
                    return super.shouldOverrideUrlLoading(view, request);
                }
            });
        }
    }

    @Override
    public void onStop() {
        if (speech != null) speech.cancel();
        super.onStop();
    }

    @Override
    public void onDestroy() {
        if (speech != null) speech.close();
        super.onDestroy();
    }
}
