package com.dremarc.zafiro.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pregunta única «¿hay internet de verdad?». Las pruebas ponen una falsa. */
fun interface OnlineCheck {
    fun isOnline(): Boolean
}

/** Lógica pura (sin Android) del estado en línea: lo último que se supo, y nada se guarda en disco. */
internal class OnlineModel(private val check: OnlineCheck) {
    private val _online = MutableStateFlow(false)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    /** Vuelve a preguntar (p. ej. al registrar el aviso de red). */
    fun refresh() {
        _online.value = runCatching { check.isOnline() }.getOrDefault(false)
    }

    /** La red por defecto cambió de capacidades: solo cuenta la que Android validó como con salida a internet. */
    fun onValidated(validated: Boolean) {
        _online.value = validated
    }

    /** Se perdió la red por defecto. */
    fun onLost() {
        _online.value = false
    }
}

/**
 * Estado de conexión de todo el proceso. Automático, sin ajuste. Usa lo mismo que el motor local
 * de IA: NET_CAPABILITY_VALIDATED. El aviso de red se registra la primera vez que se lee [online].
 */
class OnlineState private constructor(context: Context) : OnlineCheck {
    private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val model = OnlineModel(this)
    private var callback: ConnectivityManager.NetworkCallback? = null

    override fun isOnline(): Boolean {
        val m = manager ?: return false
        val network = runCatching { m.getNetworkCapabilities(m.activeNetwork) }.getOrNull() ?: return false
        return network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Se mantiene al día con la red. Registra el aviso al primer uso. */
    val online: StateFlow<Boolean>
        get() {
            register()
            return model.online
        }

    @Synchronized
    private fun register() {
        if (callback != null) return
        model.refresh()
        val m = manager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                model.onValidated(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }

            override fun onLost(network: Network) = model.onLost()
        }
        if (runCatching { m.registerDefaultNetworkCallback(cb) }.isSuccess) callback = cb
    }

    /** Suelta el aviso de red (no hace falta en uso normal: vive lo que el proceso). */
    @Synchronized
    fun close() {
        val cb = callback ?: return
        callback = null
        runCatching { manager?.unregisterNetworkCallback(cb) }
    }

    companion object {
        @Volatile private var instance: OnlineState? = null

        fun get(context: Context): OnlineState =
            instance ?: synchronized(this) { instance ?: OnlineState(context.applicationContext).also { instance = it } }
    }
}
