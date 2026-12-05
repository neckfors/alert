# Alert: design and decisions

> **No guarantee.** This app may fail or contain errors. Texts can be delayed or lost, and the phone
> can stop the app. Do not rely on it for your safety. In an emergency, call 112 or your local number.
> It is provided as is, with no warranty (see [LICENSE](LICENSE)).

This file is kept up to date with every change.

## Goal

A quick way to tell people you trust that you need them, free, with no account and no server, so
anyone can download it or build their own copy.

## Decisions

- Name: Alert, version 1.3, package `com.neckfors.alert`.
- Native Android (Kotlin, Jetpack Compose), min Android 8. A web app cannot send or receive texts
  on its own, so there is no PWA or iPhone version.
- Everything goes over ordinary SMS between the phones. The operator may charge for texts.
- No fixed roles: every phone can send and receive. The alarm shows the name the receiving phone has
  saved for the sender. Nobody types their own name; an unknown sender shows as a number.
- People are added only by picking them from the phone's contacts. Contacts access is optional and
  only used to show their photos.
- Tapping the Alert icon starts a 10 second countdown with the code keypad, then sends, so it works
  from a pocket without looking. Under Quick triggers this can be changed to send at once, or nothing.
  A second icon, "Alert settings", never sends. Opening the app within 10 minutes of receiving an
  alert does not send one back.
- Only a code stops that countdown: there is no Cancel button, and Back, reopening the app or swiping
  it away do not stop it. Your own code sends nothing, unless
  something is still running, such as an earlier forced alert: then it ends that. Any other code shows the same "Cancelled.
  Nothing was sent." screen, but tells the others by hidden data text that you were forced and keeps
  sending your location. Nothing visible is texted, as a real stop texts nothing.
- Countdowns from the big button, widget, tile, shake and lock screen button keep a plain Cancel.
- Three buzzes tell the sender that the first text has left the phone (not in discreet mode, and
  never after a help call).
- Location is shared by text and keeps going until the sender stops it with a code.
- The map uses OpenStreetMap tiles and needs internet; alerts do not.
- No Google Play services, navigation or icon libraries.
- English and Swedish.

## Features

- Send: big button, countdown, "only share location", groups, quick notes, who answered, call.
- Triggers: opening the app, Samsung side button, lock screen button, widget, quick settings tile,
  shake, any Bluetooth button that can open an app.
- Receive: full-screen alarm on the alarm volume (also on silent), live position, "I'm coming" /
  "Can't come", directions, "ask for update", "where are you?".
- A warning if updates stop arriving (lost contact).
- History, backup (without the code), test alarm.

## Cancel code and forced cancel

- Stopping an alert needs a code (4 to 8 digits). Each user sets one.
- **Any other code is a call for help**, for when someone forces you: nothing separate to remember,
  and nobody can try codes without the others hearing. The screen looks exactly like a real cancel
  and an ordinary "I'm OK now." text is sent. A hidden marker in it tells the other phones it was
  forced. Position updates then continue as data texts, which messaging apps do not show.
- There is no "wrong code" message anywhere. Under "Change code" another code seems to be accepted
  but changes nothing.
- After a forced cancel the receiving phones send no replies.
- The receiving phones only say what happened. They do not tell anyone what to do or not to do, since
  the app cannot know what is right.
- To end it once safe: enter your real code at the next countdown, or under Settings, Cancel code,
  Change code.
- Only one alert at a time. A new send while something is still running (also an invisible forced one)
  keeps the same id, so the receiver sees one alert and one stop ends all of it. On the receiving side
  a forced cancel stays until the sender's real code; a new alert only rings again.

## Message format

`readable text [map link] #ALERT;kind;id;lat;lon;accuracy;battery;extra`

Kinds and parsing are in
[Protocol.kt](app/src/main/java/com/neckfors/alert/Protocol.kt). Data texts use port 18765.
Position updates are spaced out with more recipients and on low battery, because Android limits an
app to about 30 texts per 30 minutes.

The code is public, so someone who studies it can learn how a forced cancel is marked. The point is
that it cannot be seen on the sender's screen.

## Known limitations

- **Data texts have not been verified between real phones.** Operators may drop them. Use
  "Test hidden texts" on a person's page before trusting the help call.
- A mistyped code calls for help, and the screen does not say so. Delete with ⌫ before pressing OK.
- After a help call, the phone may still show Android's location indicator, and with both the lock
  screen button and shake turned off, a "Ready to alert" notification remains.
- The "I'm OK now." text is visible in the sender's messaging app.
- A help call during the countdown reaches the others only by data text. If the operator drops
  those, nobody hears anything.
- Some phones refuse to install a downloaded APK with SMS permissions; the README explains adb.
- Force stop, or turning the phone off, ends a countdown.
- "No answer: call first person" works only while the alert page is open.
- An installer's "Open" button counts as tapping the Alert icon: once set up, it sends.
- A freshly installed or force-stopped app receives nothing until it has been opened once.
- Some phone makers stop background apps; set battery use to unrestricted.
- The Samsung side button does not work over a locked screen: One UI asks for the unlock code before
  it starts the app (seen on a Galaxy S22), and the app cannot change that. Declaring itself a camera
  does not help: the Camera choice always starts Samsung's own camera.
- No "3 quick power presses" trigger: tried on a Galaxy S22 and dropped. An app only sees the screen
  switching on and off, and quick presses usually arrive as a single switch, with the side button's
  double press both on and off.

## Testing status

Checked on an Android emulator: setup, sending, live position, replies, cancelling with the right and another code, incoming
alarm with the screen off, forced cancel on the receiving side, adding from contacts with a photo,
sending on opening (after the countdown and at once), stopping the countdown with either kind of code, that
Back, reopening and swiping away do not stop it, the quiet settings icon and the three buzzes (as
logged by Android). Receiving data texts, texting
between real phones and the hardware triggers are not yet checked.

## Build

Android Studio, or in PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew assembleRelease testDebugUnitTest
```

APK: `app/build/outputs/apk/release/app-release.apk`, signed with the builder's debug key, so an
update only installs over an APK built with the same key. `mockup-app.html` shows the intended screens.
