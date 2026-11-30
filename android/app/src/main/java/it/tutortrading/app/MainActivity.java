package it.tutortrading.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** App "vera" per Android: mostra il Tutor di Trading a schermo intero, senza i pulsanti di Streamlit. */
public class MainActivity extends Activity {
    // "/~/+/" è l'indirizzo dell'app vera e propria, senza la cornice di Streamlit Cloud
    private static final String HOST = "tutor-trading-ale.streamlit.app";
    private static final String URL = "https://" + HOST + "/~/+/";
    // se comunque compare qualcosa di Streamlit (marchio, "Gestisci app", piè di pagina), lo nascondo
    private static final String PULIZIA =
        "(function(){var s=document.getElementById('tt-pulizia');if(!s){s=document.createElement('style');s.id='tt-pulizia';"
      + "s.textContent='[class*=\"viewerBadge\"],[data-testid=\"manage-app-button\"],[class*=\"profileContainer\"],"
      + "footer,[data-testid=\"stToolbar\"],[data-testid=\"stDecoration\"],[class*=\"_link_\"][href*=\"streamlit.io\"]{display:none!important}';"
      + "document.head.appendChild(s);}"
      + "document.querySelectorAll('a[href*=\"streamlit.io\"]').forEach(function(a){var e=a;for(var i=0;i<4&&e.parentElement;i++){"
      + "if(getComputedStyle(e).position==='fixed'){e.style.display='none';break;}e=e.parentElement;}});})();";

    private WebView web;

    @Override
    protected void onCreate(Bundle stato) {
        super.onCreate(stato);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B0D12"));
        WebSettings w = web.getSettings();
        w.setJavaScriptEnabled(true);
        w.setDomStorageEnabled(true);
        w.setMediaPlaybackRequiresUserGesture(true);
        w.setUserAgentString(w.getUserAgentString() + " TutorTradingApp/1.0");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost()) || (u.getHost() != null && u.getHost().endsWith("streamlit.app"))) return false;
                startActivity(new Intent(Intent.ACTION_VIEW, u));      // Capital.com, notizie, Telegram: nel browser
                return true;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(PULIZIA, null);
                v.postDelayed(() -> v.evaluateJavascript(PULIZIA, null), 2500);
                v.postDelayed(() -> v.evaluateJavascript(PULIZIA, null), 8000);
            }
        });
        setContentView(web);
        if (stato != null) web.restoreState(stato); else web.loadUrl(URL);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
