package com.mintontrip.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.mintontrip.app/push")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "createChannels" -> {
                        createChannels()
                        result.success(null)
                    }
                    "clearDelivered" -> {
                        notifications.cancelAll()
                        result.success(null)
                    }
                    // Android 12 이하에는 알림 권한 창이 없다.
                    "hasPermissionDialog" ->
                        result.success(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    else -> result.notImplemented()
                }
            }
    }

    private val notifications
        get() = getSystemService(NotificationManager::class.java)

    /** 서버가 보내는 이름과 같아야 한다. 한 번 만든 종류의 중요도는 앱이 바꿀 수 없다. */
    private fun createChannels() {
        notifications.createNotificationChannels(
            listOf(
                NotificationChannel("meetup_news", "모임 소식", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(
                    "seat_alert",
                    "빈자리 알림",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            ),
        )
    }
}
