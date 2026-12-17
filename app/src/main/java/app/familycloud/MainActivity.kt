package app.familycloud

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import app.familycloud.ui.FamilyCloudNav
import app.familycloud.ui.theme.FamilyCloudTheme

class MainActivity : ComponentActivity() {
    private val openRoute = mutableStateOf<String?>(null)
    private val sharedUris = mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRoute.value = intent?.getStringExtra(EXTRA_OPEN)
        val initialShared = extractSharedUris(intent)
        if (initialShared.isNotEmpty()) sharedUris.value = initialShared
        val app = application as FamilyCloudApp
        setContent {
            FamilyCloudTheme {
                FamilyCloudNav(
                    app = app,
                    open = openRoute.value,
                    sharedUris = sharedUris.value,
                    onConsumeShared = { sharedUris.value = emptyList() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRoute.value = intent.getStringExtra(EXTRA_OPEN)
        val incoming = extractSharedUris(intent)
        if (incoming.isNotEmpty()) sharedUris.value = incoming
    }

    private fun extractSharedUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val uris = linkedSetOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (stream != null) uris += stream
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty().filterNotNull().forEach { uris += it }
            }
            else -> return emptyList()
        }
        if (uris.isEmpty()) {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { uris += it }
                }
            }
        }
        return uris.toList()
    }

    companion object {
        const val EXTRA_OPEN = "open"
    }
}
