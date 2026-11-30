package it.tutortrading.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

/**
 * App "vera" per Android. Le 5 schede (Home, Mercati, Bot, Impara, Altro) sono caricate tutte all'apertura, una accanto
 * all'altra: lo scorrimento col dito lo fa Android, quindi segue il dito ed è istantaneo.
 */
public class MainActivity extends Activity {
    private static final String HOST = "tutor-trading-ale.streamlit.app";
    private static final String BASE = "https://" + HOST + "/~/+/";        // l'app senza la cornice di Streamlit Cloud
    private static final String[] PAGINE = {"home", "mercati", "chat", "impara", "altro"};
    private static final String PULIZIA =
        "(function(){var s=document.getElementById('tt-pulizia');if(!s){s=document.createElement('style');s.id='tt-pulizia';"
      + "s.textContent='[class*=\"viewerBadge\"],[data-testid=\"manage-app-button\"],[class*=\"profileContainer\"],"
      + "footer,[data-testid=\"stToolbar\"],[data-testid=\"stDecoration\"]{display:none!important}';"
      + "document.head.appendChild(s);}})();";

    private final WebView[] web = new WebView[PAGINE.length];
    private ViewPager2 pager;

    /** Chiamato dalla pagina: blocca lo scorrimento delle schede mentre muovi un grafico o la fila dei mercati. */
    public class Ponte {
        @JavascriptInterface public void blocca(boolean si) { runOnUiThread(() -> pager.setUserInputEnabled(!si)); }
        @JavascriptInterface public void vai(int i) { runOnUiThread(() -> { if (i >= 0 && i < PAGINE.length) pager.setCurrentItem(i, true); }); }
    }

    private WebView creaWeb(int i) {
        WebView w = new WebView(this);
        w.setBackgroundColor(Color.parseColor("#06070B"));
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " TutorTradingApp/2.0");
        w.addJavascriptInterface(new Ponte(), "TT");
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.getHost() != null && u.getHost().endsWith("streamlit.app")) return false;
                startActivity(new Intent(Intent.ACTION_VIEW, u));
                return true;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(PULIZIA, null);
                v.postDelayed(() -> v.evaluateJavascript(PULIZIA, null), 3000);
            }
        });
        w.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        w.loadUrl(BASE + "?pagina=" + PAGINE[i] + "&fisso=1");
        return w;
    }

    @Override
    protected void onCreate(Bundle stato) {
        super.onCreate(stato);
        for (int i = 0; i < PAGINE.length; i++) web[i] = creaWeb(i);
        pager = new ViewPager2(this);
        pager.setBackgroundColor(Color.parseColor("#06070B"));
        pager.setOffscreenPageLimit(PAGINE.length - 1);                       // tutte le schede restano pronte
        pager.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return PAGINE.length; }
            @Override public int getItemViewType(int p) { return p; }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup g, int tipo) {
                FrameLayout f = new FrameLayout(g.getContext());
                f.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                WebView w = web[tipo];
                if (w.getParent() != null) ((ViewGroup) w.getParent()).removeView(w);
                f.addView(w);
                return new RecyclerView.ViewHolder(f) {};
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int p) {}
        });
        setContentView(pager);
    }

    @Override
    public void onBackPressed() {
        WebView w = web[pager.getCurrentItem()];
        if (w.canGoBack()) w.goBack();
        else if (pager.getCurrentItem() != 0) pager.setCurrentItem(0, true);
        else super.onBackPressed();
    }
}
