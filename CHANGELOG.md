Changelog

[1.4.1] - 2026-12-24

Added

Report Template Validation & Alert Dialog (SurveyExcelReader, SurveySetupWizard, SurveyDashboardScreen & SurveyDashboardViewModel): เพิ่มการตรวจสอบนามสกุลไฟล์และโครงสร้างภายในของไฟล์ .xlsx (คอลัมน์เวลา, โครงสร้างวันที่ 2, คำสำคัญและสูตรของแบบฟอร์ม) เพื่อป้องกันการนำเข้าไฟล์ที่ไม่ตรงกับแบบฟอร์มงาน พร้อมเปลี่ยนการแจ้งเตือนจาก Toast เป็น AlertDialog แสดงชื่อไฟล์และสาเหตุชัดเจน พร้อมปุ่ม "เลือกไฟล์ใหม่" และ "ยกเลิก"

Fixed

Cross-Midnight Night Shift Scheduling (SurveyCellMapper): แก้ไขการคำนวณเวลาเริ่มกะสำหรับผลัดดึก/กะข้ามเที่ยงคืน (เช่น 22:30–06:30 หรือ 18:30–06:30) ที่กดเริ่มงานหลังเวลา 00:00 น. ให้ยึดวันเริ่มกะเป็นเมื่อวานโดยอัตโนมัติ เพื่อให้ ชม.1 พร้อมลงยอดและนับถอยหลังต่อไปยัง ชม.2 ตามเวลาจริง ไม่เด้งข้ามไป 23+ ชั่วโมง

Overlay Quick Log Save & Share (SurveySidebarContent): แก้ไขปุ่ม "บันทึก & ส่งให้เพื่อน (LINE / แชท)" บนแถบลอย Overlay ให้ตรวจสอบว่ามีตัวเลขอย่างน้อย 1 ช่องแล้วบันทึกยอดลงฐานข้อมูลให้ทันทีก่อนเปิดหน้าแชร์และพับแถบ ไม่ต้องกลับมากรอกซ้ำ

[1.4.0] - 2026-12-23

Fixed

Tablet Landscape Start Screen Scroll (WelcomeDropzoneStep): เพิ่ม verticalScroll ภายใน BoxWithConstraints ให้หน้าแรกของโหมด Field Survey บนแท็บเล็ตแนวนอนสามารถเลื่อนลงมากดปุ่ม "ข้าม · เริ่มผลัดแบบยังไม่ใช้ไฟล์ต้นฉบับ" ได้ครบถ้วน โดยยังคงการจัดกึ่งกลางในแนวตั้งเหมือนเดิม

Setup Wizard Rotation State Preservation (SurveySetupWizard & SurveyDashboardViewModel): ย้าย state ของขั้นตอนการตั้งค่าผลัด (SetupWizardDraft รวมถึงไฟล์ .xlsx ที่อ่านแล้วและค่าที่กรอกทั้งหมด) ไปเก็บใน SurveyDashboardViewModel และเปลี่ยน showArchiveScreen เป็น rememberSaveable เพื่อแก้ปัญหาหมุนหน้าจอแล้วเด้งกลับหน้าแรก

Overlay Data Viewer Close Behavior (OverlaySidebarService & SurveySidebarContent): แก้ไข surveyAlertTrigger ให้เป็น One-shot event โดยล้างค่าทันทีหลังรับแจ้งเตือนหรือเปิดหน้าตาราง ป้องกันไม่ให้กดปิดตารางข้อมูลบน Overlay แล้วเด้งเข้าหน้ากรอกตัวเลข (Quick Log) โดยอัตโนมัติ

Settings Opacity Slider (SettingsScreen): เปลี่ยนจาก rememberSliderState ที่ไม่ยอมอัปเดตตำแหน่งหัวสไลเดอร์เมื่อส่ง onValueChange เอง มาใช้ controlled Slider คู่กับ mutableFloatStateOf และบันทึกค่าลง DataStore ตอน onValueChangeFinished เพื่อให้ลากปรับความเข้มแถบลอย (30%–100%) ได้ลื่นไหล

[1.3.1] - 2026-12-13

Added

Tactical HUD Super Remake (Field Survey Mode): ยกเครื่องหน้า Dashboard ผลัดงานเป็น Telemetry HUD 4 โซน (ShiftCommandHeaderCard, NextRoundCockpitCard, EventMatrixGrid, HourlyTelemetryCard) พร้อมแสดงยอดสะสมคน/รถ, ตัวเลขรายชั่วโมง (Delta), แถบ Peak-Hour และสลับโหมดละเอียด/กระชับ

Shrink-to-Overlay Minimize Transition: ปุ่ม พับจอ ย่อหน้าจอแบบอนิเมชั่นวิ่งเข้าหาขอบแถบ Overlay อัตโนมัติ (พร้อมเปิด Sidebar ให้อัตโนมัติหากยังปิดอยู่)

Tactical Aero-Frost Light Theme: รีเมคโหมดสว่างใหม่ทั้งหมดด้วยคู่สี Aero-Frost และ Dynamic CyberColors ที่ปรับความคมชัดตามธีมสว่าง/มืดอัตโนมัติ

ScrollDownCue: เพิ่มแถบแจ้งเตือนพร้อมอนิเมชั่นลูกศรเด้งเมื่อมีเนื้อหาให้เลื่อนลงต่อ (แตะเพื่อเลื่อนลงได้ทันที)

Changed

รีเมค UI ของ Survey Setup Wizard, Archive Vault, Settings Screen (พร้อม System Readiness HUD) และ Survey Dialogs ให้เป็นสไตล์ Tactical HUD เดียวกันทั้งหมด

ปรับปรุงความลื่นไหลของการเลื่อนหน้า ActiveShiftView โดยแยกขอบเขต Recompose ของตัวนับเวลา 1 วินาที (LiveNextRoundCockpitSlot), เพิ่ม contentType ใน LazyColumn และใช้ GPU graphicsLayer กับ ScrollDownCue

[1.3.0] - 2026-12-13

Added

Overlay ดูข้อมูลตาราง 10 คอลัมน์ (SurveyDataViewerOverlay): ตรึงคอลัมน์ซ้าย (ชม. 1–8 และแถว รวม) ปัดแนวนอนดูยอด คนผ่าน / รถผ่าน (3 ช่อง + คอลัมน์สีแดง ผลต่างรายชั่วโมง) และ หมายเหตุ พร้อมดึงข้อมูลเก่าจากไฟล์ .xlsx ที่แนบมาแสดงครบทุกวัน/ผลัด

ไฮไลท์ชั่วโมงปัจจุบัน (▶) & แก้ไขในตัว: ไฮไลท์แถวชั่วโมงที่รอลงยอดปัจจุบัน ปุ่มสลับ วันที่ 1 ↔ วันที่ 2 แบบแตะทั้งแถบ Dropdown เลือกผลัด และแตะแถวหรือรายการเหตุการณ์เพื่อแก้ไขได้ทันทีบน Overlay

สูตรคำนวณตาราง Excel (CalculateSurveyTableUseCase): รีเซ็ตฐานเป็น 0 ทุกผลัดใน ชม.1 พร้อมรองรับข้อยกเว้น ผลัดบ่าย ชม.4→5 เฉพาะช่อง 1 (พนง.12ชม.) เริ่มนับใหม่โดยไม่ลบยอด ชม.4 ครบพร้อม Unit Test

Smart HUD ตอนจบงาน & ต่อเวลา: เมื่อลงยอดครบทุกรอบ จะสลับเป็นปุ่ม ดูไฟล์ Excel, ปุ่มรวม ส่งต่อไฟล์ & จบงาน (ส่งไฟล์เข้าแชทก่อนแล้วแสดงป้าย 🏁 จบงาน? เพื่อยืนยันสำรองเข้าคลัง) และกลุ่มปุ่มต่อเวลาทำงาน (+30 นาที / +1 ชม.)

แจ้งเตือนเปลี่ยนผลัดอัตโนมัติ: แจ้งเตือนเมื่อลงยอดครบในผลัดที่ต้องส่งต่องาน (เช้า, บ่าย, 12ชม. เช้า, ดึก วันที่ 1) และงดแจ้งเตือนอัตโนมัติในผลัดดึกวันสุดท้าย

ปุ่ม "พับจอ" บน Survey Dashboard: เพิ่มปุ่มพับแอปลงพื้นหลัง (moveTaskToBack) ข้างปุ่มเปิด Sidebar เพื่อสลับไปใช้งานผ่านแถบลอยได้ทันที

Changed

ปรับโฉม Survey Overlay HUD: จัดปุ่มเหตุการณ์เรียลไทม์เป็นตาราง 3×2 ให้เห็นครบทุกปุ่มโดยไม่ต้องเลื่อน ปรับปุ่มเข้าแอป (⛶) ปุ่มย่อ (−) และปุ่มเปิดตารางข้อมูล (‹ 📊) ให้เด่นและกดง่ายขึ้น

[1.2.0] - 2026-12-12

Added

Offline-First Version & EOL Guard: Checks version.json on GitHub in the background and caches status in DataStore (AppGuardPreferences) to enforce mandatory updates or end-of-life notices even when offline.

Shift-Safe Emergency Export: Allows exporting an active Field Survey .xlsx shift (isActive = 1) from AppBlockedScreen before locking the app.

Optional Update Dialog: Prompts users when a newer release is available with per-version skip support.

Kobweb-Ready Telemetry Client: Added Ktor (3.6.2) + kotlinx.serialization client for anonymous daily device compatibility pings (install_uuid, app version, Android SDK, device model).

[1.1.3] - 2026-12-12

Fixed

Settings Opacity Slider: Replaced broken slider state handling in SettingsScreen so the Floating Sidebar opacity slider (30%–100%) drags smoothly and persists reliably.

[1.1.2] - 2026-12-10

Changed

ปรับแถบลอยข้างจอ (Overlay) ตอนพับให้แสดง 2 บรรทัด: บรรทัดบนแสดงเวลานับถอยหลังรอบถัดไป และบรรทัดล่างแสดงไอคอนเหตุการณ์ที่กำลังเปิดค้างอยู่ (หากเปิดพร้อมกันมากกว่า 1 เหตุการณ์จะแสดงตัวเลขกำกับคู่กับไอคอนล่าสุด)

[1.1.1] - 2026-12-09

Added

เพิ่มหน้าจัดการเหตุการณ์เรียลไทม์และเหตุการณ์พิเศษในแอป แตะที่การ์ดสรุปเหตุการณ์เพื่อแก้ไขเวลาเริ่ม–จบ ข้อความ หรือลบรายการได้โดยตรง

เพิ่มปุ่ม ส่งตัวเลขให้เพื่อน (LINE / แชท) ในหน้าลงยอดด่วนบนแถบลอยข้างจอ (Overlay) พร้อมพรีวิวข้อความ "รถ xxx คน xxx", คัดลอกลงคลิปบอร์ด และพับแถบ Overlay อัตโนมัติเมื่อเปิดหน้าแชร์

เพิ่มระบบจัดการเหตุการณ์ค้างตอนจบผลัดดึกอัตโนมัติก่อนส่งออก/สำรองไฟล์: จบผลัดดึกวันที่ 1 จะโยนเหตุการณ์ที่เริ่มหลัง 00:00 และยังไม่ปิดไปลงคอลัมน์วันที่ 2 ส่วนจบผลัดดึกวันที่ 2 (วันสุดท้าย) จะใส่เวลาปิดจบให้อัตโนมัติ

เพิ่ม Unit Test ใน SurveyCellMapperTest สำหรับการแปลงเวลาแบบ Excel Serial Time และการคงข้อความเหตุการณ์พิเศษ/พักแบบไม่เติมเวลา

Fixed

แก้ไขบั๊กการอ่านเวลาเหตุการณ์จากไฟล์ .xlsx ที่ Excel เก็บเป็นเลขทศนิยม Serial Time (เช่น 06:30 เป็น 0.2708333333333333) แล้วแปลงเพี้ยนเป็น 00:27-...

แก้ไขบั๊กช่องเหตุการณ์พิเศษ (แถว 53) และช่องพักแบบข้อความล้วน (แถว 52) ที่เดิมถูกเติมเวลา HH:mm นำหน้าอัตโนมัติ ให้คงข้อความเดิมตามที่บันทึก

[1.1.0] - 2026-12-02

Added

เพิ่มระบบสำรองใบรายงาน .xlsx อัตโนมัติลงคลังในเครื่องทุกครั้งที่กดจบงาน (รองรับทั้งกรณีแนบไฟล์และกรณีข้ามไฟล์โดยสร้างจากเทมเพลตให้อัตโนมัติ)

เพิ่มหน้าคลังใบรายงานเก่าแบบ Grid การ์ด 2 คอลัมน์ พร้อมปุ่มเข้าถึงมุมบนซ้ายในหน้าเริ่มต้น รองรับการแตะเปิดดูในแอปอื่น, แชร์เข้า LINE ซ้ำ และลบรายไฟล์

เพิ่มส่วนแสดงจำนวน/ขนาดไฟล์และปุ่ม ล้างคลังใบรายงานเก่า (พร้อมไดอะล็อกยืนยัน) ในหน้าตั้งค่า (Settings)

เพิ่มระบบกวาดล้างข้อมูลเก่าอัตโนมัติ: จำกัดคลังไฟล์สูงสุด 30 ไฟล์ล่าสุด, ล้าง Session เก่าที่จบแล้วเกิน 15 รอบ และลบไฟล์แคชส่งออกที่เก่าเกิน 24 ชั่วโมง

เพิ่ม Unit Test สำหรับการคำนวณเวลามาสายและการข้ามรอบแจ้งเตือนที่ผ่านไปแล้วใน SurveyCellMapperTest

Changed

ปรับปุ่มเปิด/ปิด Floating Sidebar บน TopAppBar ของหน้า Field Survey เป็นปุ่ม Icon Toggle เพื่อให้แถบด้านบนโปร่งและไม่เบียดกัน

[1.0.1] - 2026-12-02

Added

เพิ่มตัวเลือกเวลามาสายแบบ Stepper ทีละ 30 นาที ในหน้าตั้งค่าเริ่มผลัด (Field Survey) พร้อมแสดงตัวอย่างเวลาที่จะลงในไฟล์ Excel แบบเรียลไทม์

เพิ่มข้อความ "สาย ..." ลงในช่องหมายเหตุของรอบแรกให้อัตโนมัติเมื่อเข้างานสาย และข้ามรอบแจ้งเตือนที่ผ่านไปแล้วก่อนเวลาเข้างานจริง

เพิ่มไดอะล็อกสรุปรายละเอียดก่อนเริ่มผลัด (ชื่อไฟล์/สถานะยังไม่เชื่อมไฟล์, ชื่อผู้ปฏิบัติงาน, เลขเครื่อง, ผลัดและเวลาจริง, เวลามาสาย, วันที่) รองรับทุกช่องทางการตั้งค่า

Changed

ปรับการผสานหมายเหตุจากไฟล์ต้นฉบับให้ต่อท้ายข้อความ "สาย ..." แทนการเขียนทับเมื่อมีหมายเหตุเดิมอยู่แล้ว

[1.0.0] - 2026-12-02

Added

Cooldown Tracker Mode: ระบบจับเวลาหลายรายการ แยกกลุ่มสี, แม่แบบ 1-Tap Preset, แก้ไข/ลบแบบปัดการ์ด, Glance Widget และ Floating Sidebar

Field Survey & Excel Logger Mode: Wizard ตั้งค่าผลัด, สร้าง/นำเข้า/ส่งออกไฟล์ .xlsx โดยคงสูตรและสไตล์เดิมครบถ้วน, Offline ML Kit OCR (กล้อง/แกลเลอรี/แคปจอแท็บเล็ต), บันทึกเหตุการณ์เรียลไทม์ส่งต่อข้ามผลัด, และต่อเวลา +30 นาที

Settings & Alerts: เลือกเสียงแจ้งเตือนที่มีในเครื่องพร้อมปุ่มฟังตัวอย่าง, ธีมสว่าง/มืด, ปรับความเข้มและฝั่งของ Sidebar

Quality & Testing: ชุดทดสอบ JUnit 4 ครอบคลุม 28 เคสหลัก (Excel Mapper, OCR Parser, Patch Builder, Excel Reader)