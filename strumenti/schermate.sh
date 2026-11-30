#!/usr/bin/env bash
# Installa l'app nell'emulatore, la apre e fotografa ogni scheda (scorrendo col dito come una persona).
set -x
mkdir -p schermate
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb shell settings put system font_scale 1.0
adb shell am start -n it.tutortrading.app/.MainActivity
sleep 45                                   # tempo per scaricare memoria del bot e prezzi
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); X=${W%x*}; Y=${W#*x}
foto() { adb exec-out screencap -p > "schermate/$1.png"; }
foto 1_home
adb shell input swipe $((X/2)) $((Y*2/3)) $((X/2)) $((Y/4)) 400; sleep 2; foto 1_home_sotto
for n in 2_mercati 3_bot 4_impara 5_altro; do
  adb shell input swipe $((X*4/5)) $((Y/2)) $((X/6)) $((Y/2)) 250; sleep 4; foto $n
done
# Mercati: apre il primo mercato della lista
adb shell input swipe $((X/6)) $((Y/2)) $((X*4/5)) $((Y/2)) 250; sleep 1
adb shell input swipe $((X/6)) $((Y/2)) $((X*4/5)) $((Y/2)) 250; sleep 1
adb shell input swipe $((X/6)) $((Y/2)) $((X*4/5)) $((Y/2)) 250; sleep 3
adb shell input tap $((X/2)) $((Y*3/4)); sleep 8; foto 6_mercato
adb shell input swipe $((X/2)) $((Y*3/4)) $((X/2)) $((Y/5)) 400; sleep 2; foto 7_mercato_sotto
adb logcat -d | grep -iE "AndroidRuntime|FATAL|tutortrading" | tail -60 > schermate/log.txt || true
