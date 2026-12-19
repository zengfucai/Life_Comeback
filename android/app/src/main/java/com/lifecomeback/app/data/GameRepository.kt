package com.lifecomeback.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 数据仓库：管理服务器地址、登录令牌、Retrofit 实例与 OkHttp WebSocket 实时连接。
 */
class GameRepository(context: Context) {

    private val prefs = context.getSharedPreferences("life_comeback", Context.MODE_PRIVATE)
    private val gson = Gson()

    var serverUrl: String
        get() = prefs.getString("server_url", DEFAULT_URL) ?: DEFAULT_URL
        set(value) {
            val normalized = if (value.endsWith("/")) value else "$value/"
            prefs.edit().putString("server_url", normalized).apply()
            retrofit = null
        }

    var token: String?
        get() = prefs.getString("token", null)
        set(value) {
            prefs.edit().putString("token", value).apply()
        }

    private var retrofit: Retrofit? = null
    private var cachedBaseUrl: String? = null
    private var webSocket: WebSocket? = null

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                token?.let { builder.header("Authorization", "Bearer $it") }
                chain.proceed(builder.build())
            }
            .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            .build()
    }

    val api: ApiService
        get() {
            val base = serverUrl
            if (retrofit == null || cachedBaseUrl != base) {
                retrofit = Retrofit.Builder()
                    .baseUrl(base)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create(gson))
                    .build()
                cachedBaseUrl = base
            }
            return retrofit!!.create(ApiService::class.java)
        }

    /** 建立 WebSocket 实时连接：ws://host:8080/ws/game?token=xxx */
    fun connectWebSocket(onWorldTick: (WorldView) -> Unit, onStatus: (String) -> Unit) {
        disconnectWebSocket()
        val currentToken = token ?: return
        val wsBase = serverUrl.replaceFirst("http://", "ws://").replaceFirst("https://", "wss://")
        val url = "${wsBase}ws/game?token=$currentToken"
        val request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStatus("实时连接已建立")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = gson.fromJson(text, JsonObject::class.java)
                    if (obj.get("type")?.asString == "TICK" && obj.has("world")) {
                        val world = gson.fromJson(obj.get("world"), WorldView::class.java)
                        onWorldTick(world)
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatus("实时连接断开: ${t.message}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatus("实时连接已关闭")
            }
        })
    }

    fun disconnectWebSocket() {
        webSocket?.close(1000, "bye")
        webSocket = null
    }

    fun clearToken() {
        disconnectWebSocket()
        prefs.edit().remove("token").apply()
    }

    companion object {
        /** Android 模拟器访问宿主机 localhost 的默认地址；真机请改成电脑局域网 IP */
        const val DEFAULT_URL = "http://10.0.2.2:8080/"
    }
}