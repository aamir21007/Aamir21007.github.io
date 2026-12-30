package io.github.aamir21007.dolls.doer

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import dolls.brain.App
import dolls.brain.Book
import dolls.brain.Person
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.sys

/** What the phone allows, and what is on it. */
object Phone {
    fun has(c: Context, permission: String) = c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun mic(c: Context) = has(c, Manifest.permission.RECORD_AUDIO)
    fun contacts(c: Context) = has(c, Manifest.permission.READ_CONTACTS)
    fun calls(c: Context) = has(c, Manifest.permission.CALL_PHONE)
    fun notes(c: Context) = Build.VERSION.SDK_INT < 33 || has(c, Manifest.permission.POST_NOTIFICATIONS)
    fun hands(c: Context): Boolean {
        if (Hands.now != null) return true
        val on = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return on.split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
    }
    fun brightness(c: Context) = Settings.System.canWrite(c)
    fun quiet(c: Context) = c.sys<NotificationManager>().isNotificationPolicyAccessGranted
    fun exact(c: Context) = Build.VERSION.SDK_INT < 31 || c.sys<AlarmManager>().canScheduleExactAlarms()
    fun awake(c: Context) = c.sys<PowerManager>().isIgnoringBatteryOptimizations(c.packageName)

    // Xiaomi and its sisters, and vivo, quietly stop apps from opening other apps until a switch of their own is on.
    private val maker = Build.MANUFACTURER.lowercase()
    private val xiaomi = maker in setOf("xiaomi", "redmi", "poco", "blackshark"); private val vivo = maker in setOf("vivo", "iqoo")
    val fussy = xiaomi || vivo || maker in setOf("oppo", "realme", "oneplus", "huawei", "honor", "tecno", "infinix", "itel")
    fun popup(c: Context): Boolean = runCatching {
        if (xiaomi) { val whole = Int::class.javaPrimitiveType; AppOpsManager::class.java.getMethod("checkOpNoThrow", whole, whole, String::class.java).invoke(c.sys<AppOpsManager>(), 10021, android.os.Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED }
        else if (vivo) c.contentResolver.query(Uri.parse("content://com.vivo.permissionmanager.provider.permission/start_bg_activity"), null, "pkgname = ?", arrayOf(c.packageName), null)?.use { q -> !q.moveToFirst() || q.getInt(q.getColumnIndexOrThrow("currentstate")) == 0 } ?: true
        else true
    }.getOrDefault(true)

    /** There is a way out into the internet, and it is not a hotel's login page. */
    fun online(c: Context): Boolean = runCatching { val m = c.sys<ConnectivityManager>(); val n = m.getNetworkCapabilities(m.activeNetwork); n != null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !n.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) }.getOrDefault(false)
    fun battery(c: Context): Int = c.sys<BatteryManager>().getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)

    /** Everything a command can refer to, freshly read. Slow; keep it off the main thread. */
    fun book(c: Context, store: Store): Book {
        val names = store.dolls.associate { d -> d.id to listOf(d.name, d.model.name).distinct() }
        return Book(apps(c), if (contacts(c)) people(c) else emptyList(), names, store.recipes)
    }

    /** Apps that play songs, as far as they are on this phone. YouTube comes last: it has everything. */
    fun players(c: Context) = among(c, listOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.jio.media.jiobeats", "com.gaana", "com.amazon.mp3", "com.apple.android.music", "com.soundcloud.android", "deezer.android.app", "com.aspiro.tidal", "com.hungama.myplay.activity", "com.sec.android.app.music", "com.miui.player", TUBE))
    /** The same for films and series. */
    fun cinemas(c: Context) = among(c, FILMS + TUBE)
    val FILMS = listOf("in.startv.hotstar", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "com.sonyliv", "com.graymatrix.did", "com.jio.media.ondemand", "com.disney.disneyplus", "com.mxtech.videoplayer.ad", "com.google.android.videos", "com.hulu.plus", "com.wbd.stream", "com.plexapp.android")
    const val TUBE = "com.google.android.youtube"
    private fun among(c: Context, packs: List<String>): List<App> { val all = launchers(c); return packs.mapNotNull { p -> all.firstOrNull { it.id.startsWith("$p/") } } }

    fun apps(c: Context): List<App> { val all = launchers(c); return all + roles(c, all) }

    /** "Open the calendar" works in every language of the phone: these are found by what they are for, if none of them has the English name. */
    private fun roles(c: Context, all: List<App>): List<App> {
        fun of(category: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)
        return listOf(
            "Phone" to Intent(Intent.ACTION_DIAL), "Messages" to of(Intent.CATEGORY_APP_MESSAGING), "Contacts" to of(Intent.CATEGORY_APP_CONTACTS), "Calendar" to of(Intent.CATEGORY_APP_CALENDAR), "Clock" to Intent(AlarmClock.ACTION_SHOW_ALARMS), "Calculator" to of(Intent.CATEGORY_APP_CALCULATOR),
            "Camera" to Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Gallery" to of(Intent.CATEGORY_APP_GALLERY), "Music" to of(Intent.CATEGORY_APP_MUSIC), "Email" to of(Intent.CATEGORY_APP_EMAIL), "Browser" to of(Intent.CATEGORY_APP_BROWSER), "Maps" to of(Intent.CATEGORY_APP_MAPS), "Settings" to Intent(Settings.ACTION_SETTINGS),
        ).filter { (name, _) -> all.none { it.label.equals(name, true) } }.mapNotNull { (name, i) ->
            val pack = runCatching { c.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName }.getOrNull(); all.firstOrNull { it.id.startsWith("$pack/") }?.let { App(name, it.id) }
        }
    }

    private fun launchers(c: Context): List<App> {
        val pm = c.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != c.packageName }
            .map { App(it.loadLabel(pm).toString(), "${it.activityInfo.packageName}/${it.activityInfo.name}") }.distinctBy { it.id }.sortedBy { it.label.lowercase() }
    }

    /** Countries this phone belongs to: that of its SIM card first, then where it is now. Empty for tablets without a phone part. */
    fun lands(c: Context): List<String> = runCatching { c.getSystemService(TelephonyManager::class.java)?.let { t -> listOf(t.simCountryIso, t.networkCountryIso) } }.getOrNull().orEmpty().filterNotNull().filter { it.length == 2 }.map { it.uppercase() }

    /** WhatsApp leaves an entry for calls with everyone it knows in the address book; opening it starts the call. */
    fun chatCall(c: Context, pack: String, number: String, video: Boolean): Intent? {
        if (!contacts(c) || !calls(c)) return null
        val kind = "vnd.android.cursor.item/vnd.$pack.${if (video) "video" else "voip"}.call"; val end = number.filter { it.isDigit() }.takeLast(9); if (end.length < 6) return null
        return runCatching {
            c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DATA1), "${ContactsContract.Data.MIMETYPE} = ?", arrayOf(kind), null)?.use { q ->
                var hit: Long? = null; while (hit == null && q.moveToNext()) if (q.getString(1).orEmpty().substringBefore('@').filter { it.isDigit() }.endsWith(end)) hit = q.getLong(0); hit
            }
        }.getOrNull()?.let { Intent(Intent.ACTION_VIEW).setDataAndType(android.content.ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, it), kind).setPackage(pack) }
    }

    private fun people(c: Context): List<Person> {
        val out = ArrayList<Person>(); val seen = HashSet<String>(); val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val columns = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL, ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
        val mails = HashMap<Long, String>()
        runCatching {
            c.contentResolver.query(ContactsContract.CommonDataKinds.Email.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Email.CONTACT_ID, ContactsContract.CommonDataKinds.Email.ADDRESS), null, null, null)?.use { q -> while (q.moveToNext()) mails.putIfAbsent(q.getLong(0), q.getString(1) ?: "") }
            c.contentResolver.query(p, columns, null, null, "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, ${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC")?.use { q ->
                while (q.moveToNext()) {
                    val name = q.getString(0) ?: continue; val number = q.getString(1) ?: continue
                    if (!seen.add(name + number.filter { it.isDigit() || it == '+' })) continue
                    out += Person(name, number, mails[q.getLong(4)].orEmpty(), ContactsContract.CommonDataKinds.Phone.getTypeLabel(c.resources, q.getInt(2), q.getString(3)).toString())
                }
            }
        }
        return out
    }

    // ---- Doors to the right page of the phone's settings ---------------------------------------------

    private fun own(c: Context) = Uri.fromParts("package", c.packageName, null)
    fun open(c: Context, vararg tries: Intent): Boolean { for (i in tries) if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true; return false }

    fun askOverlay(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, own(c)), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), about(c))
    fun askHands(c: Context): Boolean {
        val service = ComponentName(c, "${c.packageName}.hands.HandsService").flattenToString()
        // Some phones jump straight to the right row when they are told which service it is about.
        val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS); val b = android.os.Bundle().apply { putString(":settings:fragment_args_key", service) }
        return open(c, i.putExtra(":settings:fragment_args_key", service).putExtra(":settings:show_fragment_args", b), Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    fun about(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own(c))
    fun askPopup(c: Context) = if (xiaomi) open(c, Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", c.packageName), Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", c.packageName), about(c))
        else open(c, Intent("secure.intent.action.softPermissionDetail").setClassName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity").putExtra("packagename", c.packageName), about(c))
    fun askBrightness(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, own(c)), about(c))
    fun askQuiet(c: Context) = open(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), about(c))
    fun askExact(c: Context) = if (Build.VERSION.SDK_INT >= 31) open(c, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own(c)), about(c)) else true
    fun askNotes(c: Context) = open(c, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName), about(c))
    @android.annotation.SuppressLint("BatteryLife") fun askAwake(c: Context) = open(c, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own(c)), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), about(c))
}
