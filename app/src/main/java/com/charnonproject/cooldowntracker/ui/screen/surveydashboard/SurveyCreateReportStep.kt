/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.charnonproject.cooldowntracker.data.excel.NewReportHeaderRequest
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
    BackHandler(enabled = !isCreating) { onBack() }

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

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onBack,
                enabled = !isCreating,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                Text(
                    text = "กลับ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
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
                    .weight(3f)
                    .height(54.dp)
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("กำลังสร้างไฟล์...")
                } else {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "สร้างใบรายงาน",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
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