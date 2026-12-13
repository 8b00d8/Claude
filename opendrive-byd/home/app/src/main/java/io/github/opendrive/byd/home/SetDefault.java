package io.github.opendrive.byd.home;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Makes OpenDrive Home the car's home app. Uses Android's own "default home app" question
 * (RoleManager, Android 10 and later), which is not a Settings page. If the car does not offer it,
 * falls back to Android's home-app choice, which appears when no default is set.
 */
public class SetDefault extends Activity {
    private static final int ASK = 1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isDefault()) { done("OpenDrive Home is already the home app"); return; }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), ASK);
                    // Android lists every home app; ours has to be picked before "Set as default" works
                    Toast.makeText(this, "Tap \"OpenDrive Home\" in the list, then \"Set as default\"", Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (Exception ignored) { }
        }
        fallback();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (isDefault()) done("Done: the Home button now opens OpenDrive");
        else fallback();
    }

    private boolean isDefault() {
        ResolveInfo r = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && getPackageName().equals(r.activityInfo.packageName);
    }

    private void fallback() {
        ResolveInfo r = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        boolean noDefault = r == null || "android".equals(r.activityInfo.packageName);
        if (noDefault) {
            // with no default, Android asks which home to use
            try {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
            Toast.makeText(this, "Choose \"OpenDrive Home\", then tap Always", Toast.LENGTH_LONG).show();
            finish();
        } else {
            done("This car keeps its own home screen as the default. OpenDrive still opens when the car starts");
        }
    }

    private void done(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Intent.ACTION_MAIN)
                    .setClassName("io.github.opendrive.byd", "io.github.opendrive.byd.MainActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
        finish();
    }
}
