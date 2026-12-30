package com.drdisagree.teledrive.core.notifications

import com.drdisagree.teledrive.presentation.drive.ChatNotificationBridge
import com.drdisagree.teledrive.presentation.drive.DriveChatNotifPrefs
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class TeleDriveMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        val notif = remoteMessage.notification

        val chatIdStr = data["chatId"].orEmpty()
        val chatId = chatIdStr.toLongOrNull()
        val roomName = data["roomName"] ?: notif?.title ?: "Shared Folder"
        val senderName = data["senderName"] ?: "Anggota"
        val text = data["text"] ?: notif?.body ?: "Ada mention baru di chat"
        val isEveryone = data["isEveryone"]?.toBooleanStrictOrNull() ?: true

        // Skip hanya jika pengguna sedang aktif membuka room chat yang sama
        if (chatId != null && ChatNotificationBridge.activeChatId == chatId) {
            return
        }

        // Hormati mode mute (MODE_NONE) jika chatId diketahui
        val roomKey = chatIdStr.ifBlank { roomName }
        val mode = DriveChatNotifPrefs.getMode(applicationContext, roomKey)
        if (mode == DriveChatNotifPrefs.MODE_NONE) {
            return
        }

        DriveChatNotifPrefs.postNotification(
            context = applicationContext,
            roomKey = roomKey,
            roomName = roomName,
            senderName = senderName,
            messageText = text,
            isMention = isEveryone
        )
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Menggunakan FCM Topic per room (room_<chatId>)
    }
}
