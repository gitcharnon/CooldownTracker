# CooldownTracker

แอปพลิเคชัน Android แบบ **Offline-First** พัฒนาด้วย Kotlin และ Jetpack Compose รองรับการทำงาน 2 โหมดในแอปเดียว:

1. **Cooldown Tracker Mode** — จับเวลานับถอยหลังหลายรายการพร้อมกัน แยกกลุ่มสี แม่แบบด่วน (1-Tap Preset) แถบลอยข้างจอ (Floating Sidebar) และแจ้งเตือนตรงเวลาด้วยเสียงที่เลือกเองได้จากเครื่อง
2. **Field Survey & Excel Logger Mode** — ระบบช่วยบันทึกยอดนับคน/รถรายชั่วโมงหน้างาน อ่านเลขด้วย Offline OCR (ML Kit), ส่งตัวเลขด่วนให้เพื่อนผ่าน Overlay, จัดการเหตุการณ์เรียลไทม์ข้ามผลัด, คลังสำรองใบรายงานอัตโนมัติ และนำเข้า/สร้าง/ส่งออกไฟล์ `.xlsx` โดยรักษาสูตรและสไตล์ต้นฉบับครบถ้วน

## Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose (Material 3)
- **Architecture:** MVI + Clean Architecture, Koin DI
- **Local Storage:** SQLDelight, Jetpack DataStore
- **On-Device Capabilities:** ML Kit Text Recognition (Offline), AlarmManager, Foreground Service, Glance Widget
- **Testing:** JUnit 4 (32 JVM Unit Tests)

## Version
- Current Release: **v1.1.1** (`minSdk 33` / Android 13+)

## Copyright
Copyright © 2026 CharnonProject. All rights reserved.  
ไม่อนุญาตให้คัดลอก ดัดแปลง หรือเผยแพร่ซอร์สโค้ดและไฟล์ติดตั้งโดยไม่ได้รับอนุญาตจากเจ้าของลิขสิทธิ์