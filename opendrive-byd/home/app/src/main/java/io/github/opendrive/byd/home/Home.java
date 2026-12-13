package io.github.opendrive.byd.home;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Home button: open OpenDrive's home page. If OpenDrive is missing, open its download page. */
public class Home extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); go(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); go(); }

    private void go() {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .setClassName("io.github.opendrive.byd", "io.github.opendrive.byd.MainActivity")
                .putExtra("page", "home")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/8b00d8/Claude/releases/latest"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
