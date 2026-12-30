package standin;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A film app that puts everything in the way that the real ones do. What is pressed is written to the log. */
public class Films extends Activity {
    private final Handler later = new Handler(Looper.getMainLooper());
    private AudioTrack sound;
    /** What the search finds for any words: an advertisement first, things that only sound like it, and in between the film itself. */
    private String[] found(String words) { String w = Character.toUpperCase(words.charAt(0)) + words.substring(1); return new String[] { "Sponsored · Shoes for every weather", w + " · Trailer · 2 min", w + " · Film · 2019 · 1 h 52 min", "The making of " + w + " · 24 min", "Cooking with lanterns · Show" }; }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); LinearLayout p = page(); title(p, "Who's watching?"); for (String n : new String[] { "Mia", "Ben", "Kids" }) button(p, n, v -> { log("profile " + n); home(true); }); button(p, "Add profile", v -> log("wrong: add profile")); show(p); }
    @Override protected void onDestroy() { quiet(); super.onDestroy(); }

    private void home(boolean offer) {
        LinearLayout p = page(); title(p, "Tonight"); for (String f : new String[] { "Red Harbour", "Night Train to Nowhere", "Paper Moons" }) button(p, f, v -> log("wrong: " + f));
        LinearLayout tabs = new LinearLayout(this); for (String t : new String[] { "Home", "Search", "Downloads", "Profile" }) { ImageButton b = new ImageButton(this); b.setContentDescription(t); b.setImageResource(t.equals("Search") ? android.R.drawable.ic_menu_search : android.R.drawable.ic_menu_view); b.setOnClickListener(v -> { log("tab " + t); if (t.equals("Search")) search(); }); tabs.addView(b, new LinearLayout.LayoutParams(0, 170, 1)); }
        FrameLayout all = new FrameLayout(this); all.addView(p); all.addView(tabs, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); tabs.setPadding(0, 0, 0, 130);
        if (offer) { LinearLayout o = page(); o.setBackgroundColor(0xff20242c); o.setClickable(true); title(o, "Hear about new films first?"); button(o, "Allow", v -> log("wrong: allow")); button(o, "Not now", v -> { log("offer gone"); home(false); }); all.removeAllViews(); all.addView(o); }
        show(all);
    }

    private void search() {
        LinearLayout p = page(); EditText line = new EditText(this); line.setHint("Search for movies and shows"); line.setSingleLine(true); line.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); p.addView(line);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); p.addView(list); entry(list, "Popular searches", null);
        line.setOnEditorActionListener((v, action, key) -> {
            if (key != null && key.getAction() == KeyEvent.ACTION_UP) return true; String words = line.getText().toString().trim(); log("searched " + words); list.removeAllViews(); if (words.isEmpty()) return true;
            // Nothing for a moment, as over a slow connection.
            later.postDelayed(() -> { for (String f : found(words)) entry(list, f, x -> { log("opened " + f); film(f); }); }, 1700); return true;
        });
        show(p); line.requestFocus();
    }

    private void film(String name) {
        LinearLayout p = page(); title(p, name); button(p, "Rent for ₹149", v -> log("wrong: rent")); button(p, "Play", v -> play(name)); button(p, "Watchlist", v -> log("wrong: watchlist")); show(p);
    }

    private void play(String name) {
        log("playing " + name); LinearLayout p = page(); title(p, "Your film starts in a moment"); show(p);
        int rate = 22050; short[] s = new short[rate]; for (int i = 0; i < s.length; i++) s[i] = (short) (Math.sin(i * 0.06) * 2500);
        sound = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(), new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(), s.length * 2, AudioTrack.MODE_STATIC, 0);
        sound.write(s, 0, s.length); sound.setLoopPoints(0, s.length, -1); sound.play();
        later.postDelayed(() -> button(p, "Skip ad", v -> { log("skipped the ad"); v.setVisibility(View.GONE); }), 4000);
    }
    private void quiet() { if (sound != null) { sound.release(); sound = null; } }

    private void log(String what) { Log.i("standin", what); }
    private LinearLayout page() { LinearLayout p = new LinearLayout(this); p.setOrientation(LinearLayout.VERTICAL); p.setPadding(50, 180, 50, 60); return p; }
    private void show(View v) { if (v instanceof LinearLayout) { ScrollView s = new ScrollView(this); s.addView(v); setContentView(s); } else setContentView(v); }
    private void title(LinearLayout p, String t) { TextView v = new TextView(this); v.setText(t); v.setTextSize(24); v.setPadding(0, 0, 0, 40); p.addView(v); }
    private void button(LinearLayout p, String t, View.OnClickListener on) { Button b = new Button(this); b.setAllCaps(false); b.setText(t); b.setOnClickListener(on); p.addView(b); }
    private void entry(LinearLayout p, String t, View.OnClickListener on) { TextView v = new TextView(this); v.setText(t); v.setTextSize(18); v.setPadding(20, 50, 20, 50); if (on != null) v.setOnClickListener(on); p.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
}
