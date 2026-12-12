package io.github.opendrive.launcher.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract

/**
 * Calls from OpenDrive's own keypad, plus contacts and recent calls when the head unit shares them
 * with apps (many sync the paired phone's contacts into Android; some keep them inside BYD's phone app).
 */
object Calls {
    data class Contact(val name: String, val number: String)
    data class Recent(val name: String?, val number: String, val type: Int, val time: Long)

    private fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun contacts(c: Context, query: String = "", limit: Int = 200): List<Contact> {
        if (!has(c, Manifest.permission.READ_CONTACTS)) return emptyList()
        return runCatching {
            val out = ArrayList<Contact>()
            val sel = if (query.isBlank()) null else "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val args = if (query.isBlank()) null else arrayOf("%$query%")
            c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                sel, args, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cur ->
                val seen = HashSet<String>()
                while (cur.moveToNext() && out.size < limit) {
                    val name = cur.getString(0) ?: continue
                    val num = cur.getString(1) ?: continue
                    if (seen.add(name + num.filter { it.isDigit() })) out += Contact(name, num)
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun recents(c: Context, limit: Int = 30): List<Recent> {
        if (!has(c, Manifest.permission.READ_CALL_LOG)) return emptyList()
        return runCatching {
            val out = ArrayList<Recent>()
            c.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { cur ->
                while (cur.moveToNext() && out.size < limit) {
                    out += Recent(cur.getString(0), cur.getString(1) ?: continue, cur.getInt(2), cur.getLong(3))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /** Places the call through the car's Bluetooth phone. Returns false if nothing could take it. */
    fun call(c: Context, number: String): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        if (has(c, Manifest.permission.CALL_PHONE)) {
            runCatching { c.startActivity(Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true }
        }
        return runCatching { c.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }
}
