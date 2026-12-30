package com.example.offlinechat

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy

class MainActivity : AppCompatActivity() {

    private val serviceId = "com.example.offlinechat"
    private val myName = "User" + (100..999).random()
    private val peers = mutableSetOf<String>()

    private lateinit var status: TextView
    private lateinit var chat: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText

    private val client by lazy { Nearby.getConnectionsClient(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        askPermissions()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        status = TextView(this).apply { text = "আমি: $myName | কাউকে খুঁজছি..." }
        chat = TextView(this).apply { textSize = 16f }
        scroll = ScrollView(this).apply {
            addView(chat)
        }
        root.addView(status)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        input = EditText(this).apply { hint = "মেসেজ লিখুন" }
        val send = Button(this).apply {
            text = "পাঠান"
            setOnClickListener { sendMessage() }
        }
        row.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(send)
        root.addView(row)
        setContentView(root)
    }

    private fun askPermissions() {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_ADVERTISE
            list += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            list += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33) {
            list += Manifest.permission.NEARBY_WIFI_DEVICES
        }
        ActivityCompat.requestPermissions(this, list.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults.all { it == 0 }) {
            startNearby()
        } else {
            status.text = "অনুমতি না দিলে অ্যাপ কাজ করবে না"
        }
    }

    private fun startNearby() {
        val strategy = Strategy.P2P_CLUSTER
        client.startAdvertising(
            myName, serviceId, connCallback,
            AdvertisingOptions.Builder().setStrategy(strategy).build()
        )
        client.startDiscovery(
            serviceId, discovery,
            DiscoveryOptions.Builder().setStrategy(strategy).build()
        )
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            // দুই ফোন একসাথে সংযোগ চাইলে ঝামেলা হয়, তাই শুধু বড় নামের ফোন চাইবে
            if (myName > info.endpointName) {
                client.requestConnection(myName, id, connCallback)
            }
        }
        override fun onEndpointLost(id: String) {}
    }

    private val connCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            client.acceptConnection(id, payloads)
        }
        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                peers.add(id)
                status.text = "আমি: $myName | সংযুক্ত: ${peers.size} জন"
            }
        }
        override fun onDisconnected(id: String) {
            peers.remove(id)
            status.text = "আমি: $myName | সংযুক্ত: ${peers.size} জন"
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            payload.asBytes()?.let { addLine(String(it)) }
        }
        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) {}
    }

    private fun sendMessage() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || peers.isEmpty()) return
        val full = "$myName: $text"
        client.sendPayload(peers.toList(), Payload.fromBytes(full.toByteArray()))
        addLine("আমি: $text")
        input.setText("")
    }

    private fun addLine(line: String) {
        runOnUiThread {
            chat.append(line + "\n")
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    override fun onDestroy() {
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        super.onDestroy()
    }
}
