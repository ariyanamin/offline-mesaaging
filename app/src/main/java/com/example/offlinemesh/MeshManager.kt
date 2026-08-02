package com.example.offlinemesh

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.Collections
import java.util.UUID

/**
 * Handles all peer-to-peer networking: no internet, no cell data, no server.
 * Devices talk directly over Bluetooth / BLE / Wi-Fi Direct via Google's
 * Nearby Connections API, and this class adds a thin mesh-relay layer on
 * top so a message can hop through other connected phones to reach someone
 * outside your direct radio range.
 */
class MeshManager(
    context: Context,
    private val localUserName: String,
    private val listener: MeshListener
) {
    interface MeshListener {
        fun onMessageReceived(message: ChatMessage)
        fun onPeerCountChanged(count: Int)
        fun onStatusChanged(status: String)
    }

    companion object {
        // Any two builds of this app with the same SERVICE_ID can find each other.
        private const val SERVICE_ID = "com.example.offlinemesh.SERVICE"
        private val STRATEGY = Strategy.P2P_CLUSTER
    }

    val localId: String = UUID.randomUUID().toString()

    private val connectionsClient: ConnectionsClient = Nearby.getConnectionsClient(context)
    private val connectedEndpoints = Collections.synchronizedSet(mutableSetOf<String>())
    private val endpointNames = mutableMapOf<String, String>()
    private val seenMessageIds = Collections.synchronizedSet(mutableSetOf<String>())

    fun start() {
        startAdvertising()
        startDiscovery()
    }

    fun stop() {
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        connectionsClient.stopAllEndpoints()
        connectedEndpoints.clear()
    }

    fun connectedPeerCount(): Int = connectedEndpoints.size

    /** Send a message that originates on this phone. */
    fun sendMessage(text: String) {
        val message = ChatMessage(senderId = localId, senderName = localUserName, text = text)
        seenMessageIds.add(message.id)
        broadcast(message, excludeEndpoint = null)
    }

    private fun broadcast(message: ChatMessage, excludeEndpoint: String?) {
        val targets = connectedEndpoints.filter { it != excludeEndpoint }
        if (targets.isEmpty()) return
        val payload = Payload.fromBytes(message.toWire().toByteArray(Charsets.UTF_8))
        connectionsClient.sendPayload(targets, payload)
    }

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        connectionsClient.startAdvertising(localUserName, SERVICE_ID, connectionLifecycleCallback, options)
            .addOnFailureListener { listener.onStatusChanged("Advertising failed: ${it.message}") }
    }

    private fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        connectionsClient.startDiscovery(SERVICE_ID, endpointDiscoveryCallback, options)
            .addOnFailureListener { listener.onStatusChanged("Discovery failed: ${it.message}") }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            connectionsClient.requestConnection(localUserName, endpointId, connectionLifecycleCallback)
        }

        override fun onEndpointLost(endpointId: String) {
            // onDisconnected below covers cleanup once the link actually drops.
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Auto-accept for a simple trusted-nearby-group chat. For anything
            // more sensitive, show info.authenticationDigits to both users and
            // require a manual confirm before calling acceptConnection.
            endpointNames[endpointId] = info.endpointName
            connectionsClient.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                connectedEndpoints.add(endpointId)
                listener.onPeerCountChanged(connectedEndpoints.size)
                listener.onStatusChanged("Connected to ${connectedEndpoints.size} nearby device(s)")
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            listener.onPeerCountChanged(connectedEndpoints.size)
            listener.onStatusChanged("Connected to ${connectedEndpoints.size} nearby device(s)")
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            val message = ChatMessage.fromWire(String(bytes, Charsets.UTF_8)) ?: return

            if (!seenMessageIds.add(message.id)) return // already seen -> drop, prevents loops/dupes

            listener.onMessageReceived(message)

            // Relay onward so the message can keep hopping toward phones
            // that aren't in direct range of whoever sent it.
            if (message.ttl > 0) {
                broadcast(message.copy(ttl = message.ttl - 1), excludeEndpoint = endpointId)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }
}
