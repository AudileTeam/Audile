# Android Auto

Audile shows up in Android Auto as a media app. Open it from the app launcher in the car and press
**play** (or tap **Recognize song**) to identify the song that is playing right now, for example on the
car radio. The result appears on the now-playing screen and is saved to the library like any other
recognition.

## How it works

* Audile listens through the **phone microphone**. Capturing device audio is not possible in the car,
  because Android asks for confirmation on the phone screen every time.
* Audile never plays audio and never requests audio focus, so an app streaming radio on the phone keeps playing.
  Some head units switch their source to Android Auto when you open any media app. If your
  FM/DAB radio goes silent when you open Audile, switch the source back on the head unit and start
  the recognition from Audile's now-playing screen.
* While listening, the pause button or the **Cancel** action stops the recognition.
* **Recently recognized** lists the last tracks from the library.
* The recognition service configured in the app is used (Shazam by default, no account needed).

## Setup

1. Open Audile on the phone once and allow microphone access. Without it the car shows
   "Microphone access required".
2. Android Auto only lists apps that were installed from Google Play, unless unknown sources are allowed.
   For builds from F-Droid, GitHub or your own build:
   1. Open the Android Auto settings on the phone (Settings → Connected devices → Connection preferences → Android Auto).
   2. Tap **Version** at the bottom ten times to enable developer mode, confirm the dialog.
   3. Open the three-dot menu → **Developer settings** and enable **Unknown sources**.
   4. Reconnect the phone to the car.
3. In Android Auto, customize the launcher if Audile isn't visible yet.

## Troubleshooting

* **"Recognition could not start"**: Android blocked the microphone in the background. Open Audile on
  the phone once and try again. Turning off battery optimization for Audile may help.
* **Recognition time missing**: the car shows the time next to the artist when **Show recognition date**
  is enabled in the library menu on the phone.
* **Another app on the overview's media card**: the card follows the last app that reported playback.
  Start a recognition in Audile once; afterwards the card shows the last result and its play button
  starts the next recognition. Audile never requests audio focus, so the car radio keeps playing.
* **No sound detected**: turn up the volume; the phone has to hear the music.

## Testing without a car

Use the [Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu) with a phone
connected over USB, or connect to the session with a media controller tester app.
