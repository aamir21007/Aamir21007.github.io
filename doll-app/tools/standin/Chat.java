package standin;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A chat in which the words from a link are waiting to be sent. Every message that goes out is written to the log. */
public class Chat extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); open(getIntent()); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); open(i); }

    private void open(Intent i) {
        Uri u = i.getData();
        if (u == null) { TextView t = new TextView(this); t.setText("Chats"); t.setPadding(60, 200, 60, 60); setContentView(t); return; }
        // The number is looked up first, and that takes a moment.
        TextView wait = new TextView(this); wait.setText("Please wait a moment"); wait.setGravity(Gravity.CENTER); setContentView(wait);
        new Handler(Looper.getMainLooper()).postDelayed(() -> chat(u.getQueryParameter("phone"), u.getQueryParameter("text")), 1600);
    }

    private void chat(String who, String text) {
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(40, 160, 40, 160);
        TextView name = new TextView(this); name.setText("+" + who); name.setTextSize(22); page.addView(name);
        LinearLayout said = new LinearLayout(this); said.setOrientation(LinearLayout.VERTICAL); page.addView(said, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); page.addView(row);
        EditText entry = new EditText(this); entry.setId(id("entry")); entry.setHint("Message"); entry.setText(text); row.addView(entry, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton send = new ImageButton(this); send.setId(id("send")); send.setContentDescription("Send"); send.setImageResource(android.R.drawable.ic_menu_send); row.addView(send);
        send.setOnClickListener(v -> {
            Log.i("standin", "sent to " + who + ": " + entry.getText());
            TextView one = new TextView(this); one.setText(entry.getText()); one.setPadding(20, 20, 20, 20); said.addView(one); entry.setText(""); send.setVisibility(View.GONE);
        });
        // As in the real thing, the button is only there while there is something to send.
        entry.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { send.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE); }
        });
        setContentView(page);
    }
    private int id(String name) { return getResources().getIdentifier(name, "id", getPackageName()); }
}
