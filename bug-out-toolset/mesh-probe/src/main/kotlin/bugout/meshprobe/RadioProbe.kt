package bugout.meshprobe

// Skeleton (not built). Read-only capability probe; never pairs, connects or sends.
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.provider.Settings
import org.json.JSONObject

object RadioProbe {
    fun run(ctx: Context): JSONObject {
        val pm = ctx.packageManager
        return JSONObject().apply {
            put("probeVersion", 1)
            put("device", JSONObject().put("model", Build.MODEL).put("sdk", Build.VERSION.SDK_INT))
            put("ble", JSONObject().put("supported", pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)))
            put("wifiAware", JSONObject().put("feature", pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)))
            put("wifiDirect", JSONObject().put("feature", pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)))
            put("nfc", JSONObject().put("present", pm.hasSystemFeature(PackageManager.FEATURE_NFC)))
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            put("connectivity", JSONObject()
                .put("active", when {
                    caps == null -> "none"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                    else -> "other" })
                .put("internet", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
                .put("validated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
                .put("airplane", Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1))
            put("wifi", JSONObject().put("enabled", ctx.getSystemService(WifiManager::class.java)?.isWifiEnabled == true))
            val locOn = if (Build.VERSION.SDK_INT >= 28) ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true else null
            put("location", JSONObject().put("servicesOn", locOn ?: JSONObject.NULL))
            // TODO: 10 s passive BLE scan count (needs permission check + callback; see spec)
            // TODO per spec: advertise/scan detail, Aware isAvailable, Nearby, battery, background, perms map.
        }
    }
}
