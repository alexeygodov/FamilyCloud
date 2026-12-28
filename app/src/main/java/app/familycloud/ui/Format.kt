package app.familycloud.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.familycloud.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun formatEpoch(epochMs: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = java.time.LocalDate.now(zone)
    val date = time.toLocalDate()
    val clock = DateTimeFormatter.ofPattern("HH:mm", locale).format(time)
    return when {
        date == today -> clock
        date == today.minusDays(1) -> stringResource(R.string.date_yesterday, clock)
        date.year == today.year -> DateTimeFormatter.ofPattern("d MMM, HH:mm", locale).format(time)
        else -> DateTimeFormatter.ofPattern("dd.MM.yyyy", locale).format(time)
    }
}

@Composable
fun formatByteSize(bytes: Long): String {
    if (bytes < 1024) return stringResource(R.string.size_bytes, bytes)
    val units = listOf(
        stringResource(R.string.unit_kb),
        stringResource(R.string.unit_mb),
        stringResource(R.string.unit_gb),
        stringResource(R.string.unit_tb),
    )
    var value = bytes.toDouble()
    var unit = units.first()
    for (candidate in units) {
        value /= 1024.0
        unit = candidate
        if (value < 1024) break
    }
    return stringResource(R.string.size_unit, value, unit)
}

internal fun failureLabel(context: Context, code: String): String {
    val http = code.removePrefix("HTTP_")
    return when (code) {
        "NETWORK" -> context.getString(R.string.error_network)
        "TIMEOUT" -> context.getString(R.string.error_timeout)
        "SSL" -> context.getString(R.string.error_ssl)
        "HTTP_DISABLED" -> context.getString(R.string.error_http_off)
        "UNAUTHORIZED" -> context.getString(R.string.error_unauthorized_short)
        "UNAUTHORIZED_BASIC" -> context.getString(R.string.error_unauthorized_short)
        "UNAUTHORIZED_DIGEST" -> context.getString(R.string.error_unauthorized_short)
        "UNAUTHORIZED_SCHEME" -> context.getString(R.string.error_unauthorized_unsupported)
        "FORBIDDEN" -> context.getString(R.string.error_forbidden)
        "NOT_FOUND" -> context.getString(R.string.error_not_found)
        "METHOD" -> context.getString(R.string.error_method)
        "CONFLICT" -> context.getString(R.string.error_conflict)
        "LOCKED" -> context.getString(R.string.error_locked)
        "STORAGE" -> context.getString(R.string.error_storage)
        "BAD_URL" -> context.getString(R.string.error_url)
        "NO_CONNECTION" -> context.getString(R.string.error_no_connection)
        "MEDIA_PERMISSION" -> context.getString(R.string.error_media_permission)
        "BAD_FOLDER" -> context.getString(R.string.error_bad_folder)
        "LOCAL_FILE" -> context.getString(R.string.error_open_file)
        else -> if (code.startsWith("HTTP_") && http.toIntOrNull() != null) {
            context.getString(R.string.error_http, http.toInt())
        } else {
            code
        }
    }
}

@Composable
internal fun failureLabel(code: String): String = failureLabel(LocalContext.current, code)
