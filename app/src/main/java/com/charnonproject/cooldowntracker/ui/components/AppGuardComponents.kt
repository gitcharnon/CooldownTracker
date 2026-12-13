package com.charnonproject.cooldowntracker.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.charnonproject.cooldowntracker.domain.model.AppLifecycleState

@Composable
fun OptionalUpdateDialog(
    state: AppLifecycleState.OptionalUpdate,
    onDismissSkip: (Int) -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = { onDismissSkip(state.latestVersionCode) },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "มีเวอร์ชันใหม่ v${state.latestVersionName}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = state.message.ifBlank {
                    "แนะนำให้อัปเดตเป็นเวอร์ชันล่าสุดเพื่อความเสถียรและฟีเจอร์ใหม่"
                }
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, state.downloadUrl.toUri())
                        context.startActivity(intent)
                    }
                }
            ) {
                Text("อัปเดตตอนนี้")
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismissSkip(state.latestVersionCode) }) {
                Text("ไว้ทีหลัง")
            }
        }
    )
}

@Composable
fun AppBlockedScreen(
    isDiscontinued: Boolean,
    message: String,
    downloadUrl: String?,
    hasActiveShift: Boolean,
    onEmergencyExportShift: () -> Unit
) {
    // ล็อกปุ่มย้อนกลับของ Android ไม่ให้หลุดเข้าหน้าแอป
    BackHandler(enabled = true) {}

    val context = LocalContext.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (isDiscontinued) Icons.Rounded.Block else Icons.Rounded.SystemUpdate,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = if (isDiscontinued) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isDiscontinued) {
                    "ยุติการพัฒนาและให้บริการแล้ว"
                } else {
                    "จำเป็นต้องอัปเดตแอป"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!isDiscontinued && !downloadUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, downloadUrl.toUri())
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("ดาวน์โหลดเวอร์ชันล่าสุด")
                }
            }

            // กฎ Shift-Safe: ถ้ามีผลัดค้างอยู่ ให้ส่งออก .xlsx ได้ก่อนเสมอ
            if (hasActiveShift) {
                Spacer(modifier = Modifier.height(24.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "ตรวจพบข้อมูลผลัดที่ยังเปิดค้างอยู่",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "คุณสามารถส่งออกไฟล์ .xlsx ของผลัดปัจจุบันเก็บไว้ก่อนได้ เพื่อไม่ให้ข้อมูลหน้างานสูญหาย",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onEmergencyExportShift,
                            colors = ButtonDefaults.outlinedButtonColors(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ส่งออก .xlsx ผลัดปัจจุบัน")
                        }
                    }
                }
            }
        }
    }
}