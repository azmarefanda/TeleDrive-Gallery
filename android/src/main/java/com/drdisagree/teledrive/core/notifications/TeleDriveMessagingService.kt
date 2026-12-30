package com.drdisagree.teledrive.core.notifications

import com.drdisagree.teledrive.presentation.drive.ChatNotificationBridge
import com.drdisagree.teledrive.presentation.drive.DriveChatNotifPrefs
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class TeleDriveMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        if (data.isEmpty()) return

        val chatIdStr = data["chatId"] ?: return
        val chatId = chatIdStr.toLongOrNull() ?: return
        val roomName = data["roomName"] ?: "Shared Folder"
        val senderName = data["senderName"] ?: "Anggota"
        val text = data["text"] ?: "Ada mention baru di chat"
        val isEveryone = data["isEveryone"]?.toBooleanStrictOrNull() ?: true

        // Jangan tampilkan notif jika pengguna sedang membuka room yang sama
        if (ChatNotificationBridge.activeChatId == chatId) {
            return
        }

        // Panggil helper notifikasi chat yang sudah ada di DriveChatDialog.kt
        DriveChatNotifPrefs.postNotification(
            context = applicationContext,
            roomKey = chatIdStr,
            roomName = roomName,
            senderName = senderName,
            messageText = text,
            isMention = isEveryone
        )
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Tidak perlu dikirim ke server karena kita memakai FCM Topic per room
    }
}
