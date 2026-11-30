package it.tutortrading.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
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

    private static final String SCORRI =
        "(function(dir,x,y){if(Date.now()-(window.__ttUltimo||0)<800)return;window.__ttUltimo=Date.now();var docs=[document];document.querySelectorAll('iframe').forEach(function(f){try{if(f.contentDocument)docs.push(f.contentDocument)}catch(e){}});"
      + "for(var k=0;k<docs.length;k++){var d=docs[k];var b=[].slice.call(d.querySelectorAll('.st-key-navbar button'));if(!b.length)continue;"
      + "var el=d.elementFromPoint(x,y);if(el&&el.closest&&el.closest('.st-key-carosello,.js-plotly-plot,input,textarea,[data-baseweb=\"slider\"]'))return;"
      + "var i=-1;for(var n=0;n<b.length;n++){if(b[n].getAttribute('aria-checked')==='true')i=n;}var j=i+dir;if(j>=0&&j<b.length)b[j].click();return;}})(DIR,PX,PY);";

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
        w.setUserAgentString(w.getUserAgentString() + " TutorTradingApp/1.2");
        w.setTextZoom(100);                 // il carattere grande di Android non deve sballare l'impaginazione
        w.setUseWideViewPort(true);
        w.setLoadWithOverviewMode(true);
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
        // scorrere col dito a destra/sinistra = scheda precedente/successiva
        final float densita = getResources().getDisplayMetrics().density;
        final GestureDetector gesti = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || b == null) return false;
                float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                if (Math.abs(dx) < 70 * densita || Math.abs(dx) < Math.abs(dy) * 1.6f || Math.abs(vx) < 500) return false;
                String js = SCORRI.replace("DIR", dx < 0 ? "1" : "-1")
                        .replace("PX", String.valueOf(a.getX() / densita)).replace("PY", String.valueOf(a.getY() / densita));
                web.evaluateJavascript(js, null);
                return false;
            }
        });
        web.setOnTouchListener((v, ev) -> { gesti.onTouchEvent(ev); return false; });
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
