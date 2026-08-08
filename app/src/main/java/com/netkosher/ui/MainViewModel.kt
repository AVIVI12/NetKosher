package com.netkosher.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.netkosher.NetKosherApp
import com.netkosher.data.AppRepository
import com.netkosher.data.HistoryItem
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.netfree.NetFreeConnectionChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(
    private val prefs: PrefsManager,
    val repository: AppRepository
) : ViewModel() {

    val language: String get() = prefs.language
    val isRtl: Boolean get() = LocaleManager.isRtl(prefs.language)
    val onboardingCompleted: Boolean get() = prefs.onboardingCompleted
    val homepage: String get() = prefs.homepage
    val desktopMode: Boolean get() = prefs.desktopMode
    val privateMode: Boolean get() = prefs.privateMode

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _currentUrl = MutableStateFlow("")
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _pageTitle = MutableStateFlow("")
    val pageTitle: StateFlow<String> = _pageTitle.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _progress = MutableStateFlow(0)
    val progress: StateFlow<Int> = _progress.asStateFlow()

    private val checker = NetFreeConnectionChecker(prefs)

    sealed class ConnectionState {
        object Idle : ConnectionState()
        object Checking : ConnectionState()
        object Allowed : ConnectionState()
        object Blocked : ConnectionState()
    }

    fun setLanguage(lang: String) {
        prefs.language = lang
    }

    fun setDesktopMode(enabled: Boolean) {
        prefs.desktopMode = enabled
    }

    fun setPrivateMode(enabled: Boolean) {
        prefs.privateMode = enabled
    }

    fun completeOnboarding() {
        prefs.onboardingCompleted = true
    }

    fun acceptPrivacyPolicy() {
        prefs.privacyPolicyAccepted = true
    }

    fun setTlsOptIn(enabled: Boolean) {
        prefs.tlsInspectionOptIn = enabled
    }

    fun checkConnection() {
        _connectionState.value = ConnectionState.Checking
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                checker.check()
            }
            when (result) {
                is NetFreeConnectionChecker.Result.Allowed -> {
                    _connectionState.value = ConnectionState.Allowed
                }
                is NetFreeConnectionChecker.Result.Blocked -> {
                    _connectionState.value = ConnectionState.Blocked
                }
                is NetFreeConnectionChecker.Result.Error -> {
                    _connectionState.value = ConnectionState.Blocked
                }
            }
        }
    }

    fun updateUrl(url: String) { _currentUrl.value = url }
    fun updatePageTitle(title: String) { _pageTitle.value = title }
    fun setLoading(loading: Boolean) { _isLoading.value = loading }
    fun setProgress(p: Int) { _progress.value = p }
    fun setNavState(back: Boolean, forward: Boolean) {
        _canGoBack.value = back
        _canGoForward.value = forward
    }

    fun addHistory(title: String, url: String) {
        if (!prefs.privateMode) {
            viewModelScope.launch {
                repository.addHistoryItem(title, url)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun removeHistoryItem(item: HistoryItem) {
        viewModelScope.launch { repository.removeHistoryItem(item.timestamp) }
    }

    companion object {
        val Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = NetKosherApp.instance
                return MainViewModel(app.prefs, app.repository) as T
            }
        }
    }
}
