package com.example.offlinemesh

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.offlinemesh.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), MeshManager.MeshListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var meshManager: MeshManager
    private val messages = mutableListOf<ChatMessage>()
    private lateinit var adapter: MessageAdapter

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            meshManager.start()
            binding.statusText.text = "Looking for nearby devices…"
        } else {
            binding.statusText.text = "Nearby-device permissions are required to chat offline"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val userName = "User${(1000..9999).random()}"
        title = "Offline Mesh Chat"

        meshManager = MeshManager(this, userName, this)
        adapter = MessageAdapter(messages, meshManager.localId)
        binding.messageList.layoutManager = LinearLayoutManager(this)
        binding.messageList.adapter = adapter

        binding.sendButton.setOnClickListener { sendCurrentInput() }

        requestNeededPermissions()
    }

    private fun sendCurrentInput() {
        val text = binding.messageInput.text.toString().trim()
        if (text.isEmpty()) return
        meshManager.sendMessage(text)
        // Show our own outgoing message immediately in the list too.
        onMessageReceived(
            ChatMessage(senderId = meshManager.localId, senderName = "You", text = text)
        )
        binding.messageInput.text.clear()
    }

    private fun requestNeededPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.CHANGE_WIFI_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions += Manifest.permission.BLUETOOTH_ADVERTISE
            permissions += Manifest.permission.BLUETOOTH_CONNECT
            permissions += Manifest.permission.BLUETOOTH_SCAN
        } else {
            permissions += Manifest.permission.BLUETOOTH
            permissions += Manifest.permission.BLUETOOTH_ADMIN
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.NEARBY_WIFI_DEVICES
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            meshManager.start()
            binding.statusText.text = "Looking for nearby devices…"
        } else {
            requestPermissions.launch(missing.toTypedArray())
        }
    }

    override fun onMessageReceived(message: ChatMessage) {
        runOnUiThread {
            messages.add(message)
            adapter.notifyItemInserted(messages.size - 1)
            binding.messageList.scrollToPosition(messages.size - 1)
        }
    }

    override fun onPeerCountChanged(count: Int) {
        // status text is updated via onStatusChanged
    }

    override fun onStatusChanged(status: String) {
        runOnUiThread { binding.statusText.text = status }
    }

    override fun onDestroy() {
        super.onDestroy()
        meshManager.stop()
    }
}
