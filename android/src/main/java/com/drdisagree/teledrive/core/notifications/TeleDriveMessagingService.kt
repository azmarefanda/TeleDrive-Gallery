package com.drdisagree.teledrive.core.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class TeleDriveMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        if (data.isEmpty()) return

        val chatId = data["chatId"]?.toLongOrNull() ?: return
        val roomName = data["roomName"] ?: "Shared Folder"
        val senderName = data["senderName"] ?: "Anggota"
        val text = data["text"] ?: "Ada mention baru di chat"

        // Jangan tampilkan notif jika pengguna sedang membuka room yang sama
        if (ChatNotificationBridge.activeRoomKey == chatId.toString()) {
            return
        }

        // Panggil fungsi notifikasi yang sudah ada di proyek TeleDrive
        DriveChatNotifPrefs.postNotification(
            context = applicationContext,
            chatId = chatId,
            roomName = roomName,
            senderName = senderName,
            text = text
        )
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Tidak perlu dikirim ke server karena kita memakai FCM Topic per room
    }
}
