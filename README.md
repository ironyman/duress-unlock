# Duress Unlock

An accessibility-overlay app. It puts a flat padlock button in the bottom-right corner of the
lock screen. Pressing it opens a decoy home screen (plain AOSP Launcher3 look) with mock
apps and fake data. The decoy is drawn *over* the keyguard, so the phone never unlocks.

## Flow

1. The screen is on and the keyguard is showing, so the lock button appears.
2. You press the button (tap, or long-press if that's set). Then one of two things happens:
   - **Immediate**: the decoy opens straight away.
   - **Pretend PIN** (default): an invisible layer catches the next *N* taps anywhere on the
     screen, 4 by default. The decoy opens on the last tap. These taps never reach the real
     keypad. If nobody taps for the timeout, it disarms by itself.
3. While the decoy is up, the screen is kept on (a window flag plus a bright wake lock).
4. Pressing **power** turns the screen off, and the decoy goes with it.

## Decoy

- Home screen: an icon row, a page indicator and a hotseat. Swipe up to open the app drawer,
  which has a search box.
- Opening an app plays a Launcher3-style launch animation: the icon grows into the window
  with a splash.
- The apps use the **real installed apps' icons and labels** (Phone, Messages, Contacts,
  Camera, Gallery, Chrome, Gmail, Calendar, Clock, Calculator, Settings, Notes). Nothing real
  is launched.
- Working mock apps:
  - Phone: keypad, recents and contacts, plus a fake call that rings and then fails.
  - Messages: send messages, start new conversations.
  - Contacts: add, edit, delete and favorite.
  - Gallery and Camera: the shutter adds a photo.
  - Browser: searches go to the history, then show an offline page.
  - Email, Calendar and Calculator.
  - Clock: alarms and a working stopwatch.
  - Settings and Notes.
- Popular third-party apps that are really installed (WhatsApp, Instagram, Telegram...) also
  appear. They open to a "Couldn't connect" screen.
- Text input goes through a built-in keyboard. The system IME draws below accessibility
  overlays, so it would be invisible here.
- Everything done inside the decoy is saved to `files/fake_data.json` and comes back next
  time: sent messages, dialled calls, new contacts, notes and photos.

## Settings

Lock button settings:

- Show or hide the button.
- Tap or long-press to activate.
- Size, opacity and position (distance from the right edge and from the bottom).
- An optional faint circle behind the icon.

Trigger settings: immediate or pretend-PIN, the tap count, the timeout and tap feedback.

Decoy settings:

- Keep the screen on.
- The navigation bar style: match the phone, gestures, or buttons.

Fake data: **Generate random fake data** (replaces the current set) and **Clear**.

## Build

```powershell
./scripts/build.ps1                                   # assembleDebug
./scripts/build.ps1 -Install -EnableService -Launch   # install, turn the a11y service on via adb, open settings
./scripts/build.ps1 -NoBuild -Preview                 # open the decoy right now (preview mode)
./scripts/build.ps1 -Log                              # logcat for the app
./scripts/build.ps1 -Release                          # release APK (debug-signed)
./scripts/build.ps1 -Uninstall
```

## Known limits

- Incoming calls are rejected while the decoy is showing (Settings, "Phone calls"); the
  caller gets voicemail and you get a missed call. With the call screening role, calls
  from numbers *not* in your contacts are rejected before they ring. Calls from contacts
  (Android never lets a screening app see those) are ended as they start ringing, so
  there may be a split second of ringtone. If the option is off, or its permissions are
  missing, a call shows *under* the decoy and you only see it after pressing power.
- Gesture-nav swipes from the very bottom edge may be taken by the system on some devices.
  Back is handled through the accessibility key filter.
