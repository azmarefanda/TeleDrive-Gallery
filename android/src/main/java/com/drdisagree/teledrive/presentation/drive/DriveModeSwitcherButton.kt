package com.drdisagree.teledrive.presentation.drive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drdisagree.teledrive.presentation.AppI18n
import com.drdisagree.teledrive.presentation.AppThemeState

private val DrivePopupBg get() = if (AppThemeState.isLight) Color.White else Color(0xFF1C1C1E)
private val DrivePopupTitle get() = if (AppThemeState.isLight) Color(0xFF111114) else Color.White
private val DriveAccent = Color(0xFF0D84FF)
private val DriveTextSecondary get() = if (AppThemeState.isLight) Color(0xFF6E6E73) else Color(0xFFA0A0A8)

/**
 * Letakkan composable ini di kiri atas header GalleryActivity.
 * Ketika ditekan, memunculkan dialog konfirmasi rounded bertema gelap
 * dengan haptic feedback sebelum membuka layar Drive.
 */
@Composable
fun DriveModeSwitcherButton(
    onOpenDrive: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White.copy(alpha = 0.12f),
    contentColor: Color = Color.White
) {
    val view = LocalView.current
    val context = LocalContext.current
    var showConfirm by remember { mutableStateOf(false) }

    val animatedBg by animateColorAsState(
        targetValue = if (showConfirm) containerColor.copy(alpha = 0.24f) else containerColor,
        animationSpec = spring(stiffness = 500f),
        label = "driveBtnBg"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(animatedBg)
            .clickable {
                DriveHaptics.tap(view)
                showConfirm = true
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.FolderShared,
            contentDescription = "Drive",
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Drive",
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = DrivePopupBg,
            titleContentColor = DrivePopupTitle,
            textContentColor = DriveTextSecondary,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = AppI18n.tr("switch_drive_title"),
                    color = DrivePopupTitle,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = AppI18n.tr("switch_drive_desc"),
                    color = DriveTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DriveHaptics.confirmAction(context)
                        showConfirm = false
                        onOpenDrive()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DriveAccent,
                        contentColor = Color.White
                    )
                ) {
                    Text(AppI18n.tr("open_drive"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        DriveHaptics.tap(view)
                        showConfirm = false
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = DriveTextSecondary
                    )
                ) {
                    Text(AppI18n.tr("cancel"))
                }
            }
        )
    }
}
