package com.doan.studyhub.user

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.doan.studyhub.core.data.PresenceSync
import com.doan.studyhub.user.databinding.ActivityMainBinding
import com.doan.studyhub.user.ui.chat.ChatDeepLink
import com.doan.studyhub.user.ui.chat.ChatTarget
import com.doan.studyhub.user.ui.chat.MessageNotifier
import com.doan.studyhub.user.ui.notification.ActivityNotifier
import com.doan.studyhub.user.ui.notification.NotificationDeepLink

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* Notifications simply stay off if denied. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PresenceSync.attach()
        MessageNotifier.attach(this)
        ActivityNotifier.attach(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        requestNotificationPermissionIfNeeded()
        // A recreated activity must not replay the tap that originally launched it.
        if (savedInstanceState == null) routeNotificationTap(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeNotificationTap(intent)
    }

    private fun routeNotificationTap(intent: Intent?) {
        NotificationDeepLink.post(intent)
        ChatTarget.from(intent)?.let {
            ChatDeepLink.post(it)
            MessageNotifier.clear(this, it.conversationId)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
