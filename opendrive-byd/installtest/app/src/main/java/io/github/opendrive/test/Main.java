package io.github.opendrive.test;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class Main extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        t.setTextSize(28);
        t.setPadding(60, 60, 60, 60);
        t.setText(getString(R.string.name) + " installed fine. You can uninstall it.");
        setContentView(t);
    }
}
