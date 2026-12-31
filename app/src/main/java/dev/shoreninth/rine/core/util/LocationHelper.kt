package dev.shoreninth.rine.core.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.data.entity.LocationEntity
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 记账定位（原版 `m3.e` + `q2.i` 的精简版）。
 *
 * - 只申请 COURSE 权限即可（原版也只检查 ACCESS_COARSE_LOCATION）；
 * - 优先用 NETWORK provider（室内/模拟器可用），否则 GPS；
 * - 命中 10 秒内的缓存直接复用（原版同样有 10s 缓存）；
 * - 坐标反查地址失败时只留经纬度，不打断记账。
 *
 * ⚠️ 会阻塞（最多约 8 秒），必须在后台线程调用（Dispatchers.IO）。
 */
object LocationHelper {

    private const val CACHE_TTL = 10_000L
    private const val MAX_AGE = 60_000L
    private const val WAIT_SECONDS = 8L

    @Volatile
    private var cached: LocationEntity? = null

    @Volatile
    private var cachedAt = 0L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** 取当前位置；失败返回 null（调用方不要因此阻断记账）。 */
    fun current(context: Context): LocationEntity? {
        val now = System.currentTimeMillis()
        cached?.let { if (now - cachedAt <= CACHE_TTL) return it }
        val location = requestLocation(context) ?: return null
        val entity = toEntity(context, location)
        cached = entity
        cachedAt = now
        return entity
    }

    private fun requestLocation(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        // 优先 GPS：模拟器的 geo fix 只喂 GPS provider，真机上 GPS 精度也更适合记账位置；
        // GPS 不可用时再退回网络定位。
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return null
        }
        // 缓存位置从两个 provider 里都找一遍，谁新用谁
        val last = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time <= MAX_AGE) return last

        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<Location>(1)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                holder[0] = location
                latch.countDown()
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit
        }
        val started = runCatching {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            true
        }.getOrDefault(false)
        if (started) {
            runCatching { latch.await(WAIT_SECONDS, TimeUnit.SECONDS) }
            runCatching { manager.removeUpdates(listener) }
        }
        return holder[0] ?: last
    }

    private fun toEntity(context: Context, location: Location): LocationEntity {
        var address: String? = null
        var detail: String? = null
        runCatching {
            @Suppress("DEPRECATION")
            val list = Geocoder(context, Locale.getDefault())
                .getFromLocation(location.latitude, location.longitude, 1)
            list?.firstOrNull()?.let { item ->
                address = listOfNotNull(item.locality, item.subLocality, item.thoroughfare)
                    .joinToString("")
                    .ifEmpty { null }
                detail = item.getAddressLine(0)
            }
        }
        return LocationEntity(
            address = address,
            addressDetail = detail,
            latitude = location.latitude,
            longitude = location.longitude
        )
    }
}
