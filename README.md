# eARC Atmos Fix for TCL Google TVs

A tiny Android TV app that makes **eARC actually pass Dolby Atmos / surround** on TCL TVs whose firmware
downmixes everything to **stereo PCM** as soon as eARC is turned on.

## The problem

I got a Sonos Arc Ultra, plugged it into the eARC port of my TCL TV, and everything played in
**2.0 PCM**: Apple TV, Netflix, all of it. Every setting was right (eARC on, Digital Audio Out =
Pass Through, Apple TV on Auto). With **eARC turned off** (plain ARC) I got Dolby Digital 5.1. So the
soundbar and cables were fine, but eARC itself was broken.

### What's actually going on

When a soundbar connects, the TV is supposed to read its list of supported formats (the
**SADs**, Short Audio Descriptors: "I can do Atmos, DD+, DTS, 7.1 PCM…") and pass that list to
the audio chip so it knows what it may send.

On this firmware the TV's HDMI service does that correctly in **ARC** mode, but in **eARC** mode it
sends the audio driver an **empty list**:

```
TclHdmiControlService: updateAudioCapabilities:sadInfo=tcl_audio_avr_arc_port=3;tcl_audio_avr_arc_mode=1;
                       tcl_audio_avr_sadbyte=0;tcl_audio_avr_sad_rawdata=[];...
TclAudioServiceEx:     audioSadRawData1=[9, 127, 7]   avrCapability=0      <- fallback: 2-ch LPCM only
```

With no formats listed, the audio driver plays it safe and converts everything to stereo PCM.
A factory reset doesn't help. It's in the firmware, and the bootloader is locked, so you can't
downgrade.

### The fix

The audio driver accepts that same parameter string from **any app** through the public
`AudioManager.setParameters()` API (only the normal `MODIFY_AUDIO_SETTINGS` permission, no root).
So this app simply sends the **correct** list again:

```
tcl_audio_avr_arc_port=3;tcl_audio_avr_arc_mode=1;tcl_audio_avr_sadbyte=15;
tcl_audio_avr_sad_rawdata=[103 126 3 87 7 3 21 7 80 61 4 -64 15 7 7];...
```

That's the Arc Ultra's real eARC capability list: **Dolby MAT (Atmos/TrueHD), Dolby Digital Plus
(incl. Atmos), Dolby Digital, DTS 5.1 and 8-channel PCM**. The driver immediately switches to
passthrough, and the soundbar shows Dolby Atmos.

The TV re-sends its empty list every time eARC reconnects (power on, wake from standby, input
changes), so the app runs a small background service that re-applies the fix:

- at boot,
- when the eARC audio device appears or an HDMI audio plug event fires,
- when the screen turns on,
- and every 20 seconds as a safety net, but **only while the TV is outputting to eARC**.

Re-applying it is harmless: there's no audio dropout during playback.

## Tested on

| | |
|---|---|
| TV | TCL 55" 4K Google TV, 2024 (Realtek platform `G10`), Android TV 14, firmware `AU02` |
| Soundbar | Sonos Arc Ultra |
| Source | Apple TV 4K (Netflix, Apple TV app) |

Result: Sonos reports **Dolby Atmos** over eARC, and it survives reboots and standby.

Other TCL models on the same Realtek software probably have the same bug. If yours logs
`tcl_audio_avr_sadbyte=0` with eARC on (see *Troubleshooting*), this will likely work.

## Install

You need a computer with [`adb`](https://developer.android.com/tools/releases/platform-tools)
and the TV on the same network.

1. **Turn on developer mode on the TV.** Settings → System → About → click *Android TV OS build*
   7 times. Then Settings → System → Developer options → turn on **USB debugging** (and
   **Network debugging** / ADB over network, if your model shows it separately).
2. **Connect** (replace with your TV's IP; accept the prompt on the TV the first time):
   ```sh
   adb connect 192.168.1.50:5555
   ```
3. **Install** the APK from the [Releases](../../releases) page:
   ```sh
   adb install earcfix.apk
   ```
4. **Allow it to start at boot.** This one is required, or Android 14 kills it at boot:
   ```sh
   adb shell dumpsys deviceidle whitelist +com.local.earcfix.cts
   ```
5. **Open it once.** "eARC Atmos Fix" in your apps list, or:
   ```sh
   adb shell am start -n com.local.earcfix.cts/com.local.earcfix.MainActivity
   ```
6. Make sure the TV is set to **eARC: On** and **Digital Audio Out: Pass Through** (or Auto).
   Play something in Atmos/5.1. Your soundbar should now show it.

That's it. It starts on its own after reboots from now on.

### Uninstall

```sh
adb uninstall com.local.earcfix.cts
```

## Optional: keep the TV offline without "No internet" warnings

If you put the TV on a network with no internet access (recommended: no telemetry, ads or
surprise firmware updates), Android TV complains that the network has no internet. Since v1.3
the app also runs a tiny server on the TV at `127.0.0.1:8204` that answers Android's internet
check with the expected `204 No Content`. To use it, point the check at the app:

```sh
U=http://127.0.0.1:8204/generate_204
adb shell settings put global captive_portal_use_https 0
for k in captive_portal_http_url captive_portal_https_url captive_portal_fallback_url captive_portal_other_fallback_urls; do
  adb shell settings put global $k $U
done
```

Reconnect Wi-Fi (or reboot) and the network shows as connected. Nothing actually reaches the
internet; only the status check is answered locally. To undo it, run
`adb shell settings delete global <key>` for each of the five keys above.

## Why the weird package name (`…earcfix.cts`)?

TCL ships an app-startup blocker ("TclAppBoot") that stops sideloaded apps from starting at boot.
Its permission switch gets reset on every reboot. But it always lets through apps whose package
name contains `cts` (meant for Android's compatibility test suite apps). So the name is a
deliberate workaround, not a typo.

## Other soundbars

The format list is hard-coded for the **Sonos Arc Ultra** (in `FixService.java`, constant `KVP`).
It's a good superset for most Atmos soundbars, but you can use your own soundbar's real list:

```sh
adb shell dumpsys hdmi_control | grep -i -A20 earc   # look for the bar's SAD bytes
```

Each format is 3 bytes. Put them in `tcl_audio_avr_sad_rawdata` (as signed decimals, e.g.
`0xC0` → `-64`) and set `tcl_audio_avr_sadbyte` to the byte count, then rebuild.

## Troubleshooting

```sh
adb logcat -s EarcFix                                   # what the app is doing
adb logcat | grep -E "sadInfo|audioSadRawData1|SetOutputType"
```

- `audioSadRawData1=[9, 127, 7]` and `SetOutputType 1`: still stereo, so the fix isn't applied.
- `audioSadRawData1=[103, 126, 3, …]` and `SetOutputType 33`: fixed, passthrough is on.
- The app isn't running after a reboot: redo step 4, then open the app once.

## Building from source

No Gradle, just the SDK command-line tools. You need JDK 17+ and the Android SDK with
`build-tools;34.0.0` and `platforms;android-34`:

```sh
export ANDROID_HOME=~/Android/Sdk
./build.sh            # creates release.jks on first run and outputs earcfix.apk
```

Updating an installed copy requires the same signing key. If you build your own, uninstall the
release version first.

## Credits & related work

- **[hemmachat/earc-audio-fix-for-tcl](https://github.com/hemmachat/earc-audio-fix-for-tcl)**: the
  project that showed TCL's eARC handling could be fixed from a plain Android TV app, and the
  starting point for this investigation. It targets a *different* eARC bug, on MediaTek-based TCLs
  (e.g. C7K): sound drops out when a TrueHD/DTS film starts. It fixes that by re-opening the HDMI
  input over a loopback ADB connection. If that's your symptom, use that app, not this one.
- **[r/tcltvs thread on eARC audio problems](https://www.reddit.com/r/tcltvs/comments/1ruqcgt/has_anybody_ever_figured_out_a_definite_fix_for/)**:
  other owners describing the same "everything is stereo on eARC" problem, which confirmed it
  wasn't just my setup.
- **[jadx](https://github.com/skylot/jadx)**: used to read TCL's system framework, which is how the
  empty-SAD bug and the app-startup blocker's `cts` exemption were found.

## Disclaimer

This works around a firmware bug. A TCL update could fix the bug (then the app is just
unnecessary) or change the parameters it uses. It only sends an audio-capabilities parameter,
the same one the TV itself sends in ARC mode. Use at your own risk.

## License

MIT
