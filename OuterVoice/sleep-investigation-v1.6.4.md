# Sleep and Bluetooth investigation, 1.6.4

Investigated on 2026-11-30. The car report is intermittent button inactivity after sleep, cleared by manually switching the head-unit Bluetooth off and on. Both selected pairing transports may be affected. No original failure trace is available.

## Reproducible App defect

In 1.6.3, a Bluetooth TURNING_OFF event sets both the controller's scan-pause flag and the scanner's link-pause flag. A subsequent SCREEN_ON calls scanner.wake(), but neither layer clears those pause flags. USER_PRESENT alone does not resume a short screen-dark cycle if the 40-second park timer has not fired. The implementation therefore depends on receiving STATE_ON to release that pause. A missing OEM STATE_ON event can leave an otherwise available adapter unused. Manually toggling Bluetooth can deliver the missing transition.

1.6.4 clears both pause flags on a valid wake and replaces the app's stale GATT session before restarting its selected scanner. SCREEN_ON, USER_PRESENT, interactive/radio polling transitions and elapsedRealtime-minus-uptime suspend gaps provide recovery signals. Duplicate wake signals are coalesced; a newly observed pause is always eligible for recovery. The existing scan registration budget, cleanup gap and wake settlement still apply. GATT-close cleanup runs before applying the Bluetooth-off pause, so it cannot undo the scanner's new pause state.

This identifies an App defect consistent with the symptom. It does not prove that every car occurrence comes from this defect: an OEM Bluetooth service, stale binder, permissions, process death or peripheral behavior can produce similar symptoms.

## Reference comparison

Reviewed dts88/zeekr-shortcut-car origin/main `2ff32d376159d770af6677d8b22be61df29e75cc`. Its scanner handles park/screen/head-unit wake, checks Bluetooth every two seconds because vehicle broadcasts can be missing, waits after wake, and repairs dead in-process GATT wrappers. Outer Voice keeps the two independently selectable transports introduced in 1.6.3. Recovery acts on the selected transport; it does not silently change the user's selection or toggle global Bluetooth.

## Diagnostic evidence

設定 → 靈動貼 → 連線診斷 shows the selected method, permissions, Bluetooth adapter/profiles, power/idle state, read-only GATT binder health, controller pause/wake flags, scan registration/failure counts and saved-device reception state. Request acceptance, receiver self-checks and real button results remain distinct. Idle GATT disconnection can be normal when advertisements carry presses.

The private journal rotates between two 256 KiB files and survives ordinary App-process restarts. Events include both elapsed and uptime clocks, system/poll wake evidence, scan starts/stops/errors, advertisement counters, action acceptance and GATT progress. Storage and pending work are bounded. Diagnostic queries have timeouts and run outside the UI; an unresponsive Bluetooth service is reported as unavailable rather than being described as healthy.

「標記剛才無反應」 preserves a separate snapshot before recovery. 「重新建立接收」 first marks the scene, then rebuilds only this App's scan/GATT, preserving saved binding/actions and controller-owned recording. It cannot guarantee recovery of a hung system Bluetooth service. No automatic system Bluetooth toggle or new privileged permission is added.

On Android 10+, full UTF-8 reports save to Downloads/OuterVoice using an App-created MediaStore entry, with a read-granted content URI for user-controlled sharing. Android 9 uses a document picker for full-file saving. Full Bluetooth addresses are masked; configured custom button names are replaced in exported reports. No recording, coordinates, VIN, pairing secret or bonded-phone list is collected. Old records rotate away; uninstalling/clearing App data removes private history.

When the problem recurs: open diagnostics and mark it before toggling Bluetooth. Try App-only receiver rebuilding if useful. If a global Bluetooth toggle is still needed, do it after the mark, return and update the report, then save/share the complete file. That captures the failure and the recovered state together.
