# Outer Voice 1.6.4

Build 18, signed with the retained Outer Voice certificate. Install over the existing version to retain settings and paired 靈動貼.

- Fixes a scan-pause latch when the car resumes without delivering Bluetooth STATE_ON. Both selectable pairing transports use the wake recovery, with polling/suspend detection and duplicate-signal coalescing.
- Adds **設定 → 靈動貼 → 連線診斷**, with Bluetooth/scan/GATT/power/permission status and a bounded event journal retained across App restarts.
- Adds **標記剛才無反應** to preserve the failure scene before recovery, **更新狀態**, **儲存診斷檔**, **分享診斷檔** and **複製摘要**. Android 13 full files are saved under **下載／OuterVoice**.
- Adds **重新建立接收**, rebuilding only Outer Voice's own receiver/scan/GATT while retaining binding, actions and the independent on-screen speaking mode.

For a recurrence, mark the problem before switching the car's Bluetooth off/on. Afterwards update and save/share the full report. No vehicle diagnosis or Bluetooth permission bypass is implied. See [investigation](sleep-investigation-v1.6.4.md) and [validation](validation-v1.6.4.md); physical-car confirmation is still needed.
