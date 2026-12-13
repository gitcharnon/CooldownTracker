# CooldownTracker

แอปพลิเคชัน Android แบบ **Offline-First** พัฒนาด้วย Kotlin และ Jetpack Compose รองรับการทำงาน 2 โหมดในแอปเดียว:

1. **Cooldown Tracker Mode** — จับเวลานับถอยหลังหลายรายการพร้อมกัน แยกกลุ่มสี แม่แบบด่วน (1-Tap Preset) แถบลอยข้างจอ (Floating Sidebar) และแจ้งเตือนตรงเวลาด้วยเสียงที่เลือกเองได้จากเครื่อง
2. **Field Survey & Excel Logger Mode** — ระบบช่วยบันทึกยอดนับคน/รถรายชั่วโมงหน้างานแบบ **Tactical HUD** (แสดง KPI สะสม, ผลต่างรายชั่วโมง, แถบ Peak-Hour และโหมดละเอียด/กระชับ), อ่านเลขด้วย Offline OCR (ML Kit), **หน้าต่าง Overlay ดูตาราง 10 คอลัมน์พร้อมคำนวณผลต่างรายชั่วโมงและแถวรวม**, พับจอพร้อมอนิเมชั่นเข้าแถบลอย, ส่งตัวเลข/ส่งต่อไฟล์และจบงานผ่านแถบลอย, แจ้งเตือนเปลี่ยนผลัด, จัดการเหตุการณ์เรียลไทม์, คลังสำรองใบรายงานอัตโนมัติ, รองรับ **Aero-Frost Light & Cyber Dark Theme** และนำเข้า/สร้าง/ส่งออกไฟล์ `.xlsx` โดยรักษาสูตรและสไตล์ต้นฉบับครบถ้วน

## Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose (Material 3)
- **Architecture:** MVI + Clean Architecture, Koin DI
- **Local Storage & Networking:** SQLDelight, Jetpack DataStore, Ktor Client (Offline-First Version Guard)
- **On-Device Capabilities:** ML Kit Text Recognition (Offline), AlarmManager, Foreground Service, Glance Widget
- **Testing:** JUnit 4 (JVM Unit Tests)

## Version
- Current Release: **v1.3.1** (`minSdk 33` / Android 13+)

## Copyright
Copyright © 2026 CharnonProject. All rights reserved.  
ไม่อนุญาตให้คัดลอก ดัดแปลง หรือเผยแพร่ซอร์สโค้ดและไฟล์ติดตั้งโดยไม่ได้รับอนุญาตจากเจ้าของลิขสิทธิ์