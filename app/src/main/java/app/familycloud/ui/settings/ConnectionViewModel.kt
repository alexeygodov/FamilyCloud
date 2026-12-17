package app.familycloud.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.familycloud.R
import app.familycloud.data.settings.SettingsRepository
import app.familycloud.data.webdav.WebDavError
import app.familycloud.data.webdav.WebDavRepository
import app.familycloud.data.webdav.WebDavResult
import app.familycloud.sync.errorText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class ConnectionViewModel(
    app: Application,
    private val repository: WebDavRepository,
    settings: SettingsRepository,
) : AndroidViewModel(app) {
    val saved = settings.connection
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val attemptedUrl = MutableStateFlow<String?>(null)

    private val initial = settings.snapshot()
    val url = MutableStateFlow(initial?.baseUrl ?: "https://")
    val login = MutableStateFlow(initial?.login ?: "")
    val password = MutableStateFlow(initial?.password ?: "")
    val allowHttp = MutableStateFlow(initial?.allowHttp ?: false)
    private var userEdited = false

    init {
        viewModelScope.launch {
            settings.connection.collect { connection ->
                if (!userEdited && connection != null) {
                    url.value = connection.baseUrl
                    login.value = connection.login
                    password.value = connection.password
                    allowHttp.value = connection.allowHttp
                }
            }
        }
    }

    fun onUrlChange(value: String) {
        userEdited = true
        url.value = value
    }

    fun onLoginChange(value: String) {
        userEdited = true
        login.value = value
    }

    fun onPasswordChange(value: String) {
        userEdited = true
        password.value = value
    }

    fun onAllowHttpChange(value: Boolean) {
        userEdited = true
        allowHttp.value = value
    }

    fun submit(onDone: () -> Unit) {
        val rawUrl = url.value
        val rawLogin = login.value
        val rawPassword = password.value
        val httpAllowed = allowHttp.value
        viewModelScope.launch {
            busy.value = true
            error.value = null
            val target = repository.normalizedAddress(rawUrl)
            attemptedUrl.value = target
            if (rawUrl.trim().startsWith("http://", ignoreCase = true) && !httpAllowed) {
                error.value = getApplication<Application>().getString(R.string.error_http_off)
                busy.value = false
                return@launch
            }
            when (val result = repository.test(rawUrl, rawLogin.trim(), rawPassword, httpAllowed)) {
                is WebDavResult.Ok -> onDone()
                is WebDavResult.Err -> {
                    val app = getApplication<Application>()
                    error.value = if (result.error is WebDavError.Unauthorized) {
                        app.getString(R.string.error_unauthorized_short) + "\n" +
                            app.getString(R.string.error_lockout)
                    } else {
                        errorText(app, result.error)
                    }
                }
            }
            busy.value = false
        }
    }
}
