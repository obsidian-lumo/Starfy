package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SubscriptionRepository
import com.example.data.VpnQuickStore
import com.example.model.AppSettings
import com.example.model.ConnectionState
import com.example.model.DpiBypassMode
import com.example.model.LteMtuMode
import com.example.model.ServerCategory
import com.example.model.SubscriptionInfo
import com.example.model.VpnServer
import com.example.model.VpnTrafficStats
import com.example.service.StarfyTileService
import com.example.service.StarfyVpnService
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.SpeedUnit
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.vpn.SubscriptionLinkParser
import com.example.vpn.VpnBypassEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class VpnViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("starfy_prefs", Context.MODE_PRIVATE)
    private val repository: SubscriptionRepository = SubscriptionRepository(application)

    companion object {
        private const val PREF_SUBSCRIPTION_URL = "pref_subscription_url"
        private const val PREF_SUBSCRIPTIONS_JSON = "pref_subscriptions_json"
        private const val PREF_ACTIVE_SUBSCRIPTION_ID = "pref_active_subscription_id"
        private const val PREF_THEME_COLOR = "pref_theme_color"
        private const val PREF_THEME_MODE = "pref_theme_mode"
        private const val PREF_BYPASS_RU = "pref_bypass_ru"
        private const val PREF_BYPASS_RU_IPS = "pref_bypass_ru_ips"
        private const val PREF_BYPASS_RU_APPS = "pref_bypass_ru_apps"
        private const val PREF_DPI_BYPASS_MODE = "pref_dpi_bypass_mode"
        private const val PREF_LTE_MTU_MODE = "pref_lte_mtu_mode"
        private const val PREF_BLOCK_QUIC = "pref_block_quic"
        private const val PREF_BLOCK_ADS = "pref_block_ads"
        private const val PREF_IPV6_ENABLED = "pref_ipv6_enabled"
        private const val PREF_KILL_SWITCH = "pref_kill_switch"
        private const val PREF_AUTO_CONNECT = "pref_auto_connect"
        private const val PREF_DNS_PROVIDER = "pref_dns_provider"
        private const val PREF_PROTOCOL_MODE = "pref_protocol_mode"
        private const val PREF_NOTIF_ENABLED = "pref_notif_enabled"
        private const val PREF_AMOLED_MODE = "pref_amoled_mode"
        private const val PREF_DYNAMIC_COLOR = "pref_dynamic_color"
        private const val PREF_CORNER_STYLE = "pref_corner_style"
        private const val PREF_UI_STYLE = "pref_ui_style"
        private const val PREF_SPEED_UNIT = "pref_speed_unit"
        private const val PREF_HAPTIC = "pref_haptic"
        private const val PREF_SHOW_GRAPH = "pref_show_graph"
        private const val PREF_STARFIELD = "pref_starfield"

        private val EUROPE_CODES = setOf("AT", "DE", "NL", "PL", "LT", "SE", "EE", "EU", "GB", "FR", "CH", "FI")
    }

    val connectionState: StateFlow<ConnectionState> = StarfyVpnService.connectionState
    val trafficStats: StateFlow<VpnTrafficStats> = StarfyVpnService.trafficStats

    private val _servers = MutableStateFlow<List<VpnServer>>(emptyList())
    val servers: StateFlow<List<VpnServer>> = _servers.asStateFlow()

    private val _selectedServer = MutableStateFlow<VpnServer?>(null)
    val selectedServer: StateFlow<VpnServer?> = _selectedServer.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<SubscriptionInfo>>(emptyList())
    val subscriptions: StateFlow<List<SubscriptionInfo>> = _subscriptions.asStateFlow()

    private val _activeSubscriptionId = MutableStateFlow<String?>(null)
    val activeSubscriptionId: StateFlow<String?> = _activeSubscriptionId.asStateFlow()

    private val _subscriptionInfo = MutableStateFlow(SubscriptionInfo(url = ""))
    val subscriptionInfo: StateFlow<SubscriptionInfo> = _subscriptionInfo.asStateFlow()

    private val savedThemeMode = try {
        ThemeMode.valueOf(prefs.getString(PREF_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
    } catch (_: Exception) {
        ThemeMode.SYSTEM
    }

    private val savedThemeColor = try {
        val raw = AppThemeColor.valueOf(
            prefs.getString(PREF_THEME_COLOR, AppThemeColor.MONOCHROME_WHITE.name)
                ?: AppThemeColor.MONOCHROME_WHITE.name
        )
        when (savedThemeMode) {
            ThemeMode.DARK -> raw.compatibleWith(isDarkTheme = true)
            ThemeMode.LIGHT -> raw.compatibleWith(isDarkTheme = false)
            ThemeMode.SYSTEM -> raw
        }
    } catch (_: Exception) {
        AppThemeColor.MONOCHROME_WHITE
    }

    private val savedCornerStyle = try {
        CornerStyle.valueOf(prefs.getString(PREF_CORNER_STYLE, CornerStyle.ROUNDED.name) ?: CornerStyle.ROUNDED.name)
    } catch (_: Exception) {
        CornerStyle.ROUNDED
    }

    private val savedUiStyle = try {
        UiStyle.valueOf(prefs.getString(PREF_UI_STYLE, UiStyle.STANDARD.name) ?: UiStyle.STANDARD.name)
    } catch (_: Exception) {
        UiStyle.STANDARD
    }

    private val savedSpeedUnit = try {
        SpeedUnit.valueOf(prefs.getString(PREF_SPEED_UNIT, SpeedUnit.BYTES.name) ?: SpeedUnit.BYTES.name)
    } catch (_: Exception) {
        SpeedUnit.BYTES
    }

    private val savedDpiBypassMode = try {
        DpiBypassMode.valueOf(
            prefs.getString(PREF_DPI_BYPASS_MODE, DpiBypassMode.BALANCED.name)
                ?: DpiBypassMode.BALANCED.name
        )
    } catch (_: Exception) {
        DpiBypassMode.BALANCED
    }

    private val savedLteMtuMode = try {
        LteMtuMode.valueOf(
            prefs.getString(PREF_LTE_MTU_MODE, LteMtuMode.AUTO.name) ?: LteMtuMode.AUTO.name
        )
    } catch (_: Exception) {
        LteMtuMode.AUTO
    }

    private val _appSettings = MutableStateFlow(
        AppSettings(
            bypassRussianDomains = prefs.getBoolean(PREF_BYPASS_RU, true),
            bypassRussianIps = prefs.getBoolean(PREF_BYPASS_RU_IPS, true),
            bypassRussianApps = prefs.getBoolean(PREF_BYPASS_RU_APPS, true),
            dpiBypassMode = savedDpiBypassMode,
            lteMtuMode = savedLteMtuMode,
            blockQuic = prefs.getBoolean(PREF_BLOCK_QUIC, true),
            blockAds = prefs.getBoolean(PREF_BLOCK_ADS, false),
            ipv6Enabled = prefs.getBoolean(PREF_IPV6_ENABLED, false),
            killSwitch = prefs.getBoolean(PREF_KILL_SWITCH, false),
            autoConnect = prefs.getBoolean(PREF_AUTO_CONNECT, false),
            dnsProvider = prefs.getString(PREF_DNS_PROVIDER, VpnBypassEngine.DNS_OPTIONS.first())
                ?: VpnBypassEngine.DNS_OPTIONS.first(),
            protocolMode = prefs.getString(PREF_PROTOCOL_MODE, VpnBypassEngine.PROTOCOL_OPTIONS.first())
                ?: VpnBypassEngine.PROTOCOL_OPTIONS.first(),
            notificationsEnabled = prefs.getBoolean(PREF_NOTIF_ENABLED, true),
            themeColor = savedThemeColor,
            themeMode = savedThemeMode,
            amoledMode = prefs.getBoolean(PREF_AMOLED_MODE, false),
            dynamicColor = prefs.getBoolean(PREF_DYNAMIC_COLOR, false),
            cornerStyle = savedCornerStyle,
            uiStyle = savedUiStyle,
            speedUnit = savedSpeedUnit,
            hapticFeedback = prefs.getBoolean(PREF_HAPTIC, true),
            showLiveGraph = prefs.getBoolean(PREF_SHOW_GRAPH, true),
            starfieldEnabled = prefs.getBoolean(PREF_STARFIELD, true)
        )
    )
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _selectedCategory = MutableStateFlow(ServerCategory.ALL)
    val selectedCategory: StateFlow<ServerCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshingSub = MutableStateFlow(false)
    val isRefreshingSub: StateFlow<Boolean> = _isRefreshingSub.asStateFlow()

    private val _isTestingAllPings = MutableStateFlow(false)
    val isTestingAllPings: StateFlow<Boolean> = _isTestingAllPings.asStateFlow()

    val filteredServers: StateFlow<List<VpnServer>> = combine(
        _servers,
        _selectedCategory,
        _searchQuery
    ) { allServers, category, query ->
        val trimmedQuery = query.trim()
        allServers.filter { server ->
            val matchesCategory = when (category) {
                ServerCategory.ALL -> true
                ServerCategory.FAST -> server.category == ServerCategory.FAST || server.name.contains("⚡")
                ServerCategory.GAMING -> server.category == ServerCategory.GAMING || server.protocol.contains("Hysteria", ignoreCase = true)
                ServerCategory.LTE -> server.category == ServerCategory.LTE ||
                    server.name.contains("LTE", ignoreCase = true) ||
                    server.network.equals("xhttp", ignoreCase = true) ||
                    server.network.equals("ws", ignoreCase = true)
                ServerCategory.EUROPE -> server.category == ServerCategory.EUROPE || server.countryCode in EUROPE_CODES
                ServerCategory.USA -> server.category == ServerCategory.USA || server.countryCode == "US"
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                server.name.contains(trimmedQuery, ignoreCase = true) ||
                server.countryCode.contains(trimmedQuery, ignoreCase = true) ||
                server.protocol.contains(trimmedQuery, ignoreCase = true) ||
                server.network.contains(trimmedQuery, ignoreCase = true) ||
                server.address.contains(trimmedQuery, ignoreCase = true)

            matchesCategory && matchesQuery
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        val loadedSubs = loadSubscriptionsFromPrefs().toMutableList()
        if (loadedSubs.isEmpty()) {
            val legacyUrl = prefs.getString(PREF_SUBSCRIPTION_URL, "")?.trim().orEmpty()
            if (legacyUrl.isNotBlank()) {
                val migratedId = "sub_default"
                loadedSubs.add(
                    SubscriptionInfo(
                        id = migratedId,
                        url = legacyUrl,
                        title = "Starfy ✦"
                    )
                )
                val legacyServers = VpnQuickStore.loadCachedServers(application)
                if (legacyServers.isNotEmpty()) {
                    VpnQuickStore.saveSubscriptionServers(application, migratedId, legacyServers)
                }
            }
        }

        if (loadedSubs.isNotEmpty()) {
            _subscriptions.value = loadedSubs
            val savedActiveId = prefs.getString(PREF_ACTIVE_SUBSCRIPTION_ID, null)
            val active = loadedSubs.find { it.id == savedActiveId } ?: loadedSubs.first()
            _activeSubscriptionId.value = active.id
            _subscriptionInfo.value = active
            persistSubscriptions(loadedSubs, active.id)

            val cachedForActive = VpnQuickStore.loadSubscriptionServers(application, active.id)
                .ifEmpty { VpnQuickStore.loadCachedServers(application) }
            if (cachedForActive.isNotEmpty()) {
                _servers.value = cachedForActive
                val cachedSelected = VpnQuickStore.loadSelectedServer(application)
                val chosen = cachedSelected?.let { sel ->
                    cachedForActive.find { it.id == sel.id || it.address == sel.address }
                } ?: cachedForActive.first()
                _selectedServer.value = chosen
                VpnQuickStore.saveCachedServers(application, cachedForActive)
                VpnQuickStore.saveSelectedServer(application, chosen)
            }
            refreshAllSubscriptions()
        }
    }

    fun selectServer(server: VpnServer) {
        _selectedServer.value = server
        VpnQuickStore.saveSelectedServer(getApplication(), server)
        StarfyTileService.requestSync(getApplication())
    }

    fun setCategory(category: ServerCategory) {
        _selectedCategory.value = category
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSubscriptionUrl(newUrl: String) {
        addSubscriptions(newUrl)
    }

    fun addSubscriptions(rawInput: String) {
        val entries = SubscriptionLinkParser.splitSubscriptionInputs(rawInput)
        if (entries.isEmpty()) return

        val app = getApplication<Application>()
        val currentList = _subscriptions.value.toMutableList()
        val targetSubs = mutableListOf<SubscriptionInfo>()

        for (entry in entries) {
            val existing = currentList.find { it.url == entry }
            if (existing != null) {
                val refreshedPlaceholder = existing.copy(isLoading = true, errorMessage = null)
                val idx = currentList.indexOfFirst { it.id == existing.id }
                if (idx >= 0) currentList[idx] = refreshedPlaceholder
                targetSubs.add(refreshedPlaceholder)
            } else {
                val newId = "sub_${UUID.randomUUID().toString().take(8)}"
                val placeholder = SubscriptionInfo(
                    id = newId,
                    url = entry,
                    title = "Загрузка...",
                    isLoading = true
                )
                currentList.add(placeholder)
                targetSubs.add(placeholder)
            }
        }

        val targetActiveId = targetSubs.first().id
        _subscriptions.value = currentList
        _activeSubscriptionId.value = targetActiveId
        _subscriptionInfo.value = currentList.first { it.id == targetActiveId }
        persistSubscriptions(currentList, targetActiveId)

        viewModelScope.launch {
            _isRefreshingSub.value = true
            try {
                val fetchedPairs = coroutineScope {
                    targetSubs.map { sub ->
                        async(Dispatchers.IO) {
                            sub.id to repository.fetchSubscription(sub.url, sub.id)
                        }
                    }.awaitAll()
                }

                val updatedList = _subscriptions.value.toMutableList()
                fetchedPairs.forEach { (id, result) ->
                    val idx = updatedList.indexOfFirst { it.id == id }
                    val previous = if (idx >= 0) updatedList[idx] else null
                    val mergedInfo = mergeFetchResult(previous, result.info, result.isSuccess)
                    if (idx >= 0) {
                        updatedList[idx] = mergedInfo
                    }
                    if (result.isSuccess && result.servers.isNotEmpty()) {
                        VpnQuickStore.saveSubscriptionServers(app, id, result.servers)
                    }
                    if (id == _activeSubscriptionId.value) {
                        _subscriptionInfo.value = mergedInfo
                        if (result.isSuccess && result.servers.isNotEmpty()) {
                            applyActiveServerList(result.servers)
                        } else if (!result.isSuccess && VpnQuickStore.loadSubscriptionServers(app, id).isEmpty()) {
                            _servers.value = emptyList()
                            _selectedServer.value = null
                        }
                    }
                }
                _subscriptions.value = updatedList
                persistSubscriptions(updatedList, _activeSubscriptionId.value)
            } catch (e: Exception) {
                val activeId = _activeSubscriptionId.value
                _subscriptionInfo.value = _subscriptionInfo.value.copy(
                    isLoading = false,
                    errorMessage = e.localizedMessage
                )
                if (activeId != null) {
                    _subscriptions.value = _subscriptions.value.map { sub ->
                        if (sub.id == activeId) sub.copy(isLoading = false, errorMessage = e.localizedMessage) else sub
                    }
                }
            } finally {
                _isRefreshingSub.value = false
            }
        }
    }

    fun updateActiveSubscriptionUrl(rawInput: String) {
        val entries = SubscriptionLinkParser.splitSubscriptionInputs(rawInput)
        if (entries.isEmpty()) return

        val activeId = _activeSubscriptionId.value
        if (activeId == null) {
            addSubscriptions(rawInput)
            return
        }

        val primaryUrl = entries.first()
        val updatedList = _subscriptions.value.map { sub ->
            if (sub.id == activeId) {
                sub.copy(url = primaryUrl, errorMessage = null, isLoading = true)
            } else {
                sub
            }
        }
        _subscriptions.value = updatedList
        updatedList.find { it.id == activeId }?.let { _subscriptionInfo.value = it }
        persistSubscriptions(updatedList, activeId)
        refreshSubscription(activeId)

        if (entries.size > 1) {
            addSubscriptions(entries.drop(1).joinToString("\n"))
        }
    }

    fun selectSubscription(subscriptionId: String) {
        val target = _subscriptions.value.find { it.id == subscriptionId } ?: return
        _activeSubscriptionId.value = target.id
        _subscriptionInfo.value = target
        persistSubscriptions(_subscriptions.value, target.id)

        val app = getApplication<Application>()
        val cached = VpnQuickStore.loadSubscriptionServers(app, target.id)
        if (cached.isNotEmpty()) {
            applyActiveServerList(cached)
        } else {
            refreshSubscription(target.id)
        }
    }

    fun removeSubscription(subscriptionId: String? = null) {
        val targetId = subscriptionId ?: _activeSubscriptionId.value ?: return
        val app = getApplication<Application>()
        VpnQuickStore.deleteSubscriptionServers(app, targetId)

        val remaining = _subscriptions.value.filterNot { it.id == targetId }
        _subscriptions.value = remaining

        if (remaining.isEmpty()) {
            _activeSubscriptionId.value = null
            _subscriptionInfo.value = SubscriptionInfo(url = "")
            _servers.value = emptyList()
            _selectedServer.value = null
            persistSubscriptions(emptyList(), null)
            VpnQuickStore.clear(app)
            StarfyTileService.requestSync(app)
            return
        }

        val nextActive = if (_activeSubscriptionId.value == targetId) {
            remaining.first()
        } else {
            remaining.find { it.id == _activeSubscriptionId.value } ?: remaining.first()
        }

        _activeSubscriptionId.value = nextActive.id
        _subscriptionInfo.value = nextActive
        persistSubscriptions(remaining, nextActive.id)

        val cached = VpnQuickStore.loadSubscriptionServers(app, nextActive.id)
        if (cached.isNotEmpty()) {
            applyActiveServerList(cached)
        } else {
            _servers.value = emptyList()
            _selectedServer.value = null
            refreshSubscription(nextActive.id)
        }
    }

    fun refreshSubscription(subscriptionId: String? = null) {
        val targetId = subscriptionId ?: _activeSubscriptionId.value
        val targetSub = _subscriptions.value.find { it.id == targetId } ?: return
        val currentUrl = targetSub.url.trim()
        if (currentUrl.isBlank()) return

        val app = getApplication<Application>()
        viewModelScope.launch {
            _isRefreshingSub.value = true
            _subscriptions.value = _subscriptions.value.map { sub ->
                if (sub.id == targetSub.id) sub.copy(isLoading = true, errorMessage = null) else sub
            }
            if (_activeSubscriptionId.value == targetSub.id) {
                _subscriptionInfo.value = _subscriptionInfo.value.copy(isLoading = true, errorMessage = null)
            }
            try {
                val result = repository.fetchSubscription(currentUrl, targetSub.id)
                val mergedInfo = mergeFetchResult(targetSub, result.info, result.isSuccess)
                val updatedList = _subscriptions.value.map { sub ->
                    if (sub.id == targetSub.id) mergedInfo else sub
                }
                _subscriptions.value = updatedList
                if (result.isSuccess && result.servers.isNotEmpty()) {
                    VpnQuickStore.saveSubscriptionServers(app, targetSub.id, result.servers)
                }
                if (_activeSubscriptionId.value == targetSub.id) {
                    _subscriptionInfo.value = mergedInfo
                    if (result.isSuccess && result.servers.isNotEmpty()) {
                        applyActiveServerList(result.servers)
                    }
                }
                persistSubscriptions(updatedList, _activeSubscriptionId.value)
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "Сетевая ошибка при обновлении"
                _subscriptions.value = _subscriptions.value.map { sub ->
                    if (sub.id == targetSub.id) sub.copy(isLoading = false, errorMessage = errMsg) else sub
                }
                if (_activeSubscriptionId.value == targetSub.id) {
                    _subscriptionInfo.value = _subscriptionInfo.value.copy(isLoading = false, errorMessage = errMsg)
                }
            } finally {
                _isRefreshingSub.value = false
            }
        }
    }

    fun refreshAllSubscriptions() {
        val list = _subscriptions.value
        if (list.isEmpty()) return

        val app = getApplication<Application>()
        viewModelScope.launch {
            _isRefreshingSub.value = true
            try {
                val fetchedPairs = coroutineScope {
                    list.map { sub ->
                        async(Dispatchers.IO) {
                            sub.id to repository.fetchSubscription(sub.url, sub.id)
                        }
                    }.awaitAll()
                }
                val fetchedMap = fetchedPairs.toMap()
                val updatedList = _subscriptions.value.map { sub ->
                    val fetched = fetchedMap[sub.id]
                    if (fetched != null) {
                        val mergedInfo = mergeFetchResult(sub, fetched.info, fetched.isSuccess)
                        if (fetched.isSuccess && fetched.servers.isNotEmpty()) {
                            VpnQuickStore.saveSubscriptionServers(app, sub.id, fetched.servers)
                        }
                        if (sub.id == _activeSubscriptionId.value) {
                            _subscriptionInfo.value = mergedInfo
                            if (fetched.isSuccess && fetched.servers.isNotEmpty()) {
                                applyActiveServerList(fetched.servers)
                            }
                        }
                        mergedInfo
                    } else {
                        sub
                    }
                }
                _subscriptions.value = updatedList
                persistSubscriptions(updatedList, _activeSubscriptionId.value)
            } finally {
                _isRefreshingSub.value = false
            }
        }
    }

    private fun mergeFetchResult(
        previous: SubscriptionInfo?,
        incoming: SubscriptionInfo,
        isSuccess: Boolean
    ): SubscriptionInfo {
        if (isSuccess) return incoming.copy(isLoading = false, errorMessage = null)
        // Preserve previous valid traffic/title metadata when refresh fails so user sees both cached info and exact error
        return if (previous != null && previous.lastUpdated > 0L) {
            previous.copy(
                isLoading = false,
                errorMessage = incoming.errorMessage ?: "Ошибка обновления"
            )
        } else {
            incoming.copy(isLoading = false)
        }
    }

    private fun applyActiveServerList(updatedServers: List<VpnServer>) {
        val app = getApplication<Application>()
        _servers.value = updatedServers
        val currentSelected = _selectedServer.value
        val stillExists = currentSelected?.let { sel ->
            updatedServers.find { it.id == sel.id || it.address == sel.address }
        }
        val chosen = stillExists ?: updatedServers.first()
        _selectedServer.value = chosen
        VpnQuickStore.saveCachedServers(app, updatedServers)
        VpnQuickStore.saveSelectedServer(app, chosen)
        StarfyTileService.requestSync(app)
    }

    private fun persistSubscriptions(list: List<SubscriptionInfo>, activeId: String?) {
        val array = JSONArray()
        list.forEach { sub ->
            array.put(
                JSONObject().apply {
                    put("id", sub.id)
                    put("url", sub.url)
                    put("title", sub.title)
                    put("uploadBytes", sub.uploadBytes)
                    put("downloadBytes", sub.downloadBytes)
                    put("totalBytes", sub.totalBytes)
                    put("expireTimestamp", sub.expireTimestamp)
                    put("refillTimestamp", sub.refillTimestamp)
                    put("announcement", sub.announcement)
                    put("supportUrl", sub.supportUrl)
                    put("websiteUrl", sub.websiteUrl)
                    put("lastUpdated", sub.lastUpdated)
                }
            )
        }
        val activeUrl = list.find { it.id == activeId }?.url.orEmpty()
        prefs.edit()
            .putString(PREF_SUBSCRIPTIONS_JSON, array.toString())
            .apply {
                if (activeId != null) {
                    putString(PREF_ACTIVE_SUBSCRIPTION_ID, activeId)
                } else {
                    remove(PREF_ACTIVE_SUBSCRIPTION_ID)
                }
                if (activeUrl.isNotBlank()) {
                    putString(PREF_SUBSCRIPTION_URL, activeUrl)
                } else {
                    remove(PREF_SUBSCRIPTION_URL)
                }
            }
            .apply()
    }

    private fun loadSubscriptionsFromPrefs(): List<SubscriptionInfo> {
        val raw = prefs.getString(PREF_SUBSCRIPTIONS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<SubscriptionInfo>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isBlank()) continue
                result.add(
                    SubscriptionInfo(
                        id = obj.optString("id", "sub_$i"),
                        url = url,
                        title = obj.optString("title", "Starfy ✦"),
                        uploadBytes = obj.optLong("uploadBytes", 0L),
                        downloadBytes = obj.optLong("downloadBytes", 0L),
                        totalBytes = obj.optLong("totalBytes", 0L),
                        expireTimestamp = obj.optLong("expireTimestamp", 0L),
                        refillTimestamp = obj.optLong("refillTimestamp", 0L),
                        announcement = obj.optString("announcement", ""),
                        supportUrl = obj.optString("supportUrl", ""),
                        websiteUrl = obj.optString("websiteUrl", ""),
                        lastUpdated = obj.optLong("lastUpdated", 0L)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleVpn(context: Context) {
        val server = _selectedServer.value
        if (server == null && connectionState.value == ConnectionState.DISCONNECTED) {
            return
        }

        when (connectionState.value) {
            ConnectionState.CONNECTED -> {
                StarfyVpnService.stopVpn(context)
            }
            ConnectionState.DISCONNECTED -> {
                if (server != null) {
                    StarfyVpnService.startVpn(context, server)
                }
            }
            else -> {}
        }
    }

    fun testServerPing(server: VpnServer) {
        viewModelScope.launch {
            _servers.value = _servers.value.map {
                if (it.id == server.id) it.copy(isTestingPing = true) else it
            }
            val latency = repository.measurePing(server)
            _servers.value = _servers.value.map {
                if (it.id == server.id) it.copy(isTestingPing = false, pingMs = latency) else it
            }
            if (_selectedServer.value?.id == server.id) {
                _selectedServer.value = _selectedServer.value?.copy(pingMs = latency)
            }
        }
    }

    fun testAllPings() {
        if (_isTestingAllPings.value) return
        viewModelScope.launch {
            _isTestingAllPings.value = true
            try {
                val currentList = _servers.value
                val semaphore = Semaphore(6)
                val updatedMap = coroutineScope {
                    currentList.map { srv ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                srv.id to repository.measurePing(srv)
                            }
                        }
                    }.awaitAll().toMap()
                }

                _servers.value = _servers.value.map { srv ->
                    updatedMap[srv.id]?.let { srv.copy(pingMs = it, isTestingPing = false) } ?: srv
                }
                _selectedServer.value?.let { selected ->
                    updatedMap[selected.id]?.let { latency ->
                        _selectedServer.value = selected.copy(pingMs = latency)
                    }
                }
            } finally {
                _isTestingAllPings.value = false
            }
        }
    }

    fun setThemeColor(color: AppThemeColor) {
        updateSettings { it.copy(themeColor = color, dynamicColor = false) }
    }

    fun setThemeMode(mode: ThemeMode, systemIsDark: Boolean = true) {
        updateSettings { current ->
            val targetDark = when (mode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemIsDark
            }
            current.copy(
                themeMode = mode,
                themeColor = current.themeColor.compatibleWith(targetDark)
            )
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        updateSettings { it.copy(dynamicColor = enabled) }
    }

    fun setAmoledMode(enabled: Boolean) {
        updateSettings { it.copy(amoledMode = enabled) }
    }

    fun setCornerStyle(style: CornerStyle) {
        updateSettings { it.copy(cornerStyle = style) }
    }

    fun setUiStyle(style: UiStyle) {
        updateSettings { it.copy(uiStyle = style) }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        updateSettings { it.copy(speedUnit = unit) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        updateSettings { it.copy(hapticFeedback = enabled) }
    }

    fun setShowLiveGraph(enabled: Boolean) {
        updateSettings { it.copy(showLiveGraph = enabled) }
    }

    fun setStarfieldEnabled(enabled: Boolean) {
        updateSettings { it.copy(starfieldEnabled = enabled) }
    }

    fun setDpiBypassMode(mode: DpiBypassMode) {
        updateSettings { it.copy(dpiBypassMode = mode) }
    }

    fun setLteMtuMode(mode: LteMtuMode) {
        updateSettings { it.copy(lteMtuMode = mode) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val newSettings = transform(_appSettings.value)
        _appSettings.value = newSettings
        prefs.edit()
            .putBoolean(PREF_BYPASS_RU, newSettings.bypassRussianDomains)
            .putBoolean(PREF_BYPASS_RU_IPS, newSettings.bypassRussianIps)
            .putBoolean(PREF_BYPASS_RU_APPS, newSettings.bypassRussianApps)
            .putString(PREF_DPI_BYPASS_MODE, newSettings.dpiBypassMode.name)
            .putString(PREF_LTE_MTU_MODE, newSettings.lteMtuMode.name)
            .putBoolean(PREF_BLOCK_QUIC, newSettings.blockQuic)
            .putBoolean(PREF_BLOCK_ADS, newSettings.blockAds)
            .putBoolean(PREF_IPV6_ENABLED, newSettings.ipv6Enabled)
            .putBoolean(PREF_KILL_SWITCH, newSettings.killSwitch)
            .putBoolean(PREF_AUTO_CONNECT, newSettings.autoConnect)
            .putString(PREF_DNS_PROVIDER, newSettings.dnsProvider)
            .putString(PREF_PROTOCOL_MODE, newSettings.protocolMode)
            .putBoolean(PREF_NOTIF_ENABLED, newSettings.notificationsEnabled)
            .putString(PREF_THEME_COLOR, newSettings.themeColor.name)
            .putString(PREF_THEME_MODE, newSettings.themeMode.name)
            .putBoolean(PREF_AMOLED_MODE, newSettings.amoledMode)
            .putBoolean(PREF_DYNAMIC_COLOR, newSettings.dynamicColor)
            .putString(PREF_CORNER_STYLE, newSettings.cornerStyle.name)
            .putString(PREF_UI_STYLE, newSettings.uiStyle.name)
            .putString(PREF_SPEED_UNIT, newSettings.speedUnit.name)
            .putBoolean(PREF_HAPTIC, newSettings.hapticFeedback)
            .putBoolean(PREF_SHOW_GRAPH, newSettings.showLiveGraph)
            .putBoolean(PREF_STARFIELD, newSettings.starfieldEnabled)
            .apply()
    }
}
