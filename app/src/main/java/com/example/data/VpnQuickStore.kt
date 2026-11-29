package com.example.data

import android.content.Context
import com.example.model.ServerCategory
import com.example.model.VpnServer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists the currently selected [VpnServer] and cached subscription server list so that
 * Quick Settings Control Panel tiles ([com.example.service.StarfyTileService]) and home-screen
 * shortcuts can toggle the VPN immediately in the background even when the UI is not running.
 */
object VpnQuickStore {

    private const val PREFS_NAME = "starfy_prefs"
    private const val PREF_SUBSCRIPTION_URL = "pref_subscription_url"
    private const val SELECTED_SERVER_FILE = "selected_server_cache.json"
    private const val SERVERS_LIST_FILE = "servers_list_cache.json"

    fun isSubscriptionConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(PREF_SUBSCRIPTION_URL, "").isNullOrBlank()
    }

    fun saveSelectedServer(context: Context, server: VpnServer?) {
        val file = File(context.filesDir, SELECTED_SERVER_FILE)
        if (server == null) {
            file.delete()
            return
        }
        try {
            file.writeText(serverToJson(server).toString())
        } catch (_: Exception) {
            // Best-effort local cache
        }
    }

    fun loadSelectedServer(context: Context): VpnServer? {
        val file = File(context.filesDir, SELECTED_SERVER_FILE)
        if (!file.exists()) return null
        return try {
            jsonToServer(JSONObject(file.readText()))
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedServers(context: Context, servers: List<VpnServer>) {
        val file = File(context.filesDir, SERVERS_LIST_FILE)
        if (servers.isEmpty()) {
            file.delete()
            return
        }
        try {
            val array = JSONArray()
            servers.forEach { srv -> array.put(serverToJson(srv)) }
            file.writeText(array.toString())
        } catch (_: Exception) {
            // Best-effort local cache
        }
    }

    fun loadCachedServers(context: Context): List<VpnServer> {
        val file = File(context.filesDir, SERVERS_LIST_FILE)
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            val list = ArrayList<VpnServer>(array.length())
            for (i in 0 until array.length()) {
                list.add(jsonToServer(array.getJSONObject(i)))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSubscriptionServers(context: Context, subscriptionId: String, servers: List<VpnServer>) {
        val file = File(context.filesDir, subscriptionServersFileName(subscriptionId))
        if (servers.isEmpty()) {
            file.delete()
            return
        }
        try {
            val array = JSONArray()
            servers.forEach { srv -> array.put(serverToJson(srv)) }
            file.writeText(array.toString())
        } catch (_: Exception) {
            // Best-effort local cache
        }
    }

    fun loadSubscriptionServers(context: Context, subscriptionId: String): List<VpnServer> {
        val file = File(context.filesDir, subscriptionServersFileName(subscriptionId))
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            val list = ArrayList<VpnServer>(array.length())
            for (i in 0 until array.length()) {
                list.add(jsonToServer(array.getJSONObject(i)))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun deleteSubscriptionServers(context: Context, subscriptionId: String) {
        File(context.filesDir, subscriptionServersFileName(subscriptionId)).delete()
    }

    private fun subscriptionServersFileName(subscriptionId: String): String {
        val safe = subscriptionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "servers_sub_$safe.json"
    }

    fun resolveQuickConnectServer(context: Context): VpnServer? {
        if (!isSubscriptionConfigured(context)) return null
        return loadSelectedServer(context) ?: loadCachedServers(context).firstOrNull()
    }

    fun clear(context: Context) {
        File(context.filesDir, SELECTED_SERVER_FILE).delete()
        File(context.filesDir, SERVERS_LIST_FILE).delete()
    }

    private fun serverToJson(server: VpnServer): JSONObject {
        return JSONObject().apply {
            put("id", server.id)
            put("name", server.name)
            put("countryCode", server.countryCode)
            put("flag", server.flag)
            put("protocol", server.protocol)
            put("network", server.network)
            put("security", server.security)
            put("address", server.address)
            put("port", server.port)
            put("category", server.category.name)
            put("trafficMultiplier", server.trafficMultiplier)
            if (server.pingMs != null) put("pingMs", server.pingMs)
            if (!server.rawConfig.isNullOrBlank()) put("rawConfig", server.rawConfig)
        }
    }

    private fun jsonToServer(obj: JSONObject): VpnServer {
        val categoryName = obj.optString("category", ServerCategory.ALL.name)
        val category = try {
            ServerCategory.valueOf(categoryName)
        } catch (_: Exception) {
            ServerCategory.ALL
        }
        return VpnServer(
            id = obj.optString("id", "srv_default"),
            name = obj.optString("name", "Starfy"),
            countryCode = obj.optString("countryCode", "EU"),
            flag = obj.optString("flag", "✦"),
            protocol = obj.optString("protocol", "VLESS"),
            network = obj.optString("network", "tcp"),
            security = obj.optString("security", "reality"),
            address = obj.optString("address", "185.242.19.9"),
            port = obj.optInt("port", 443),
            category = category,
            trafficMultiplier = obj.optString("trafficMultiplier", "x1"),
            pingMs = if (obj.has("pingMs")) obj.optInt("pingMs") else null,
            rawConfig = obj.optString("rawConfig", "").takeIf { it.isNotBlank() }
        )
    }
}
