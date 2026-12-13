package io.github.opendrive.byd.vehicle

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager

/**
 * BYD's vehicle classes (android.hardware.bydauto.*) check BYDAUTO_* permissions on the Context
 * they are given, inside our own process, before they talk to the car. Those permissions are
 * reserved for BYD's own apps, and asking for them in the manifest makes the car refuse to install.
 *
 * This wrapper answers "granted" to those local checks only (names containing BYDAUTO); every other
 * permission is checked normally. The calls then go to the car's real vehicle service. The same
 * approach is used by the open-source byd-thaivoice project, which measured it working on BYD units.
 */
class BydPermissionContext(base: Context) : ContextWrapper(base) {
    private fun byd(p: String?) = p != null && "BYDAUTO" in p

    override fun enforceCallingOrSelfPermission(p: String, m: String?) { if (!byd(p)) super.enforceCallingOrSelfPermission(p, m) }
    override fun enforceCallingPermission(p: String, m: String?) { if (!byd(p)) super.enforceCallingPermission(p, m) }
    override fun enforcePermission(p: String, pid: Int, uid: Int, m: String?) { if (!byd(p)) super.enforcePermission(p, pid, uid, m) }
    override fun checkCallingOrSelfPermission(p: String) = if (byd(p)) PackageManager.PERMISSION_GRANTED else super.checkCallingOrSelfPermission(p)
    override fun checkCallingPermission(p: String) = if (byd(p)) PackageManager.PERMISSION_GRANTED else super.checkCallingPermission(p)
    override fun checkPermission(p: String, pid: Int, uid: Int) = if (byd(p)) PackageManager.PERMISSION_GRANTED else super.checkPermission(p, pid, uid)
    override fun checkSelfPermission(p: String) = if (byd(p)) PackageManager.PERMISSION_GRANTED else super.checkSelfPermission(p)
    override fun getApplicationContext(): Context = this
}
