#!/system/bin/sh
# Glance boot tweaks (runs once at boot as root via init's flash_recovery service).
# 1. Let the Glance app switch the backlight fully off at night.
chmod 666 /sys/class/disp/disp/attr/lcdbl
# 2. Snappier touch response: keep all four cores online and a 648 MHz floor
#    (the stock hot-plug wakes cores too slowly for 400 ms animations). The frame is always plugged in.
#    A stock init script re-enables hot-plug late in boot, so apply again after it.
tune() {
  echo 0 > /sys/kernel/autohotplug/enable
  for i in 1 2 3; do echo 1 > /sys/devices/system/cpu/cpu$i/online; done
  echo 648000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq
}
tune
(sleep 30; tune; sleep 60; tune) &
