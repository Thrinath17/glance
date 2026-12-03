# The frame

Built and tested on a **Dragon Touch Classic 10** digital photo frame (Joyhong board): Allwinner A33
(4× Cortex-A7), Mali-400 MP2, 1 GB RAM, 16 GB, 1280×800 IPS, 2.4 GHz Wi-Fi, speaker, accelerometer, no
Bluetooth. It runs an Android 4.4.2 *eng* build, so `adb shell` is root over Wi-Fi (port 5555).
Any similar Android 4.4+ frame or tablet should work; the GPU notes below are specific to this one.

## Optional hardening (what I did to mine)
Back up first (`dd` the boot/recovery partitions to /sdcard and pull them). Then:

| Change | Why | Undo |
|---|---|---|
| `ro.adb.secure=1` in /system/build.prop + your Mac's key in /data/misc/adb/adb_keys | only your computer can use adb | restore build.prop |
| Block the vendor's OTA hosts in /system/etc/hosts | no surprise firmware pushes | restore hosts |
| `pm disable` the stock photo app, OTA updater and factory test apps | Glance is the home screen | `pm enable <pkg>` |
| `frame-setup/install-recovery.sh` → /system/etc/ (runs as root at boot) | backlight writable (true off at night), 4 cores online, 648 MHz floor | delete it |

Edit /system with `adb shell mount -o remount,rw /system` … `mount -o remount,ro /system`.

## Performance notes (measured on the frame)
- Native views hold 60 fps; WebView and GeckoView dropped frames (`docs/ENGINE-TEST.md`).
- Budget: about three full-screen texture blends per frame, including the panel's 270° rotation pass.
- Pages keep GPU layers; the transparent Home page draws without one (a transparent full-screen layer costs ~12 fps).
- Frosted widgets sample a pre-blurred copy of the wallpaper (no runtime blur).
- Measure with `scripts/swipetest.py` (49 gestures, all orientations) and `scripts/tapperf.sh`.
