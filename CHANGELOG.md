# Changelog

## [1.0.0] - 2026-12-02
### Added
- **Cooldown Tracker Mode:** ระบบจับเวลาหลายรายการ แยกกลุ่มสี, แม่แบบ 1-Tap Preset, แก้ไข/ลบแบบปัดการ์ด, Glance Widget และ Floating Sidebar
- **Field Survey & Excel Logger Mode:** Wizard ตั้งค่าผลัด, สร้าง/นำเข้า/ส่งออกไฟล์ `.xlsx` โดยคงสูตรและสไตล์เดิมครบถ้วน, Offline ML Kit OCR (กล้อง/แกลเลอรี/แคปจอแท็บเล็ต), บันทึกเหตุการณ์เรียลไทม์ส่งต่อข้ามผลัด, และต่อเวลา `+30 นาที`
- **Settings & Alerts:** เลือกเสียงแจ้งเตือนที่มีในเครื่องพร้อมปุ่มฟังตัวอย่าง, ธีมสว่าง/มืด, ปรับความเข้มและฝั่งของ Sidebar
- **Quality & Testing:** ชุดทดสอบ JUnit 4 ครอบคลุม 28 เคสหลัก (Excel Mapper, OCR Parser, Patch Builder, Excel Reader)