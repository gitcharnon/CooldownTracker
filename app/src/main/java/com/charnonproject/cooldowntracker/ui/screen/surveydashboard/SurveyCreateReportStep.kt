package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

/**
 * Project: CooldownTracker
 * File: SurveyCreateReportStep
 * * Description: [...]
 * * Created by lakec on 11/29/2026 at 9:12 PM
 * * Update Logs:
 */

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.charnonproject.cooldowntracker.data.local.NewReportHeaderRequest
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun SurveyCreateReportStep(
    isCreating: Boolean,
    onBack: () -> Unit,
    onCreateReport: (NewReportHeaderRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    var siteName by remember { mutableStateOf("") }
    var siteCode by remember { mutableStateOf("") }
    var targetPoint by remember { mutableStateOf("") }
    var leaderName by remember { mutableStateOf("") }
    var pedestrianType by remember { mutableStateOf("") }
    var vehicleType by remember { mutableStateOf("") }
    var day1Date by remember { mutableStateOf(formatDefaultThaiDate(offsetDays = 0)) }
    var day2Date by remember { mutableStateOf(formatDefaultThaiDate(offsetDays = 1)) }

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "สร้างใบรายงานใหม่ (.xlsx)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "กรอกข้อมูลหัวตารางเริ่มต้นสำหรับผลัดแรก",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onBack, enabled = !isCreating) {
                Text("ย้อนกลับ")
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ข้อมูลไซต์งาน",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyberColors.Teal
                )

                OutlinedTextField(
                    value = siteName,
                    onValueChange = { siteName = it },
                    label = { Text("ชื่อไซต์ *") },
                    placeholder = { Text("ระบุชื่อสถานที่ / ชื่อไซต์") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = siteCode,
                        onValueChange = { siteCode = it },
                        label = { Text("รหัสจับตัวเลข") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetPoint,
                        onValueChange = { targetPoint = it },
                        label = { Text("จุดเป้าหมาย") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = leaderName,
                    onValueChange = { leaderName = it },
                    label = { Text("ชื่อหัวหน้าทีม") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "รูปแบบการนับ & วันที่ปฏิบัติงาน",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyberColors.Teal
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pedestrianType,
                        onValueChange = { pedestrianType = it },
                        label = { Text("รูปแบบจับคน") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vehicleType,
                        onValueChange = { vehicleType = it },
                        label = { Text("รูปแบบจับรถ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = day1Date,
                        onValueChange = { day1Date = it },
                        label = { Text("วันที่ 1") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = day2Date,
                        onValueChange = { day2Date = it },
                        label = { Text("วันที่ 2") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Button(
            onClick = {
                onCreateReport(
                    NewReportHeaderRequest(
                        siteCode = siteCode,
                        siteName = siteName,
                        targetPoint = targetPoint,
                        pedestrianType = pedestrianType,
                        vehicleType = vehicleType,
                        leaderName = leaderName,
                        day1Date = day1Date,
                        day2Date = day2Date
                    )
                )
            },
            enabled = !isCreating && siteName.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            if (isCreating) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text("กำลังสร้างไฟล์รายงาน...")
            } else {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "สร้างใบรายงาน & ไปตั้งค่าผลัด",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

private fun formatDefaultThaiDate(offsetDays: Int): String {
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offsetDays) }
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val monthStr = SimpleDateFormat("MMM", Locale.US).format(cal.time)
    val buddhistShortYear = (cal.get(Calendar.YEAR) + 543) % 100
    return String.format(Locale.US, "%02d-%s-%02d", day, monthStr, buddhistShortYear)
}