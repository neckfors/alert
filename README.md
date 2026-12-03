# Store Alert

Private Android app for two phones. One sends an alert from the store, the other raises an alarm.
It uses ordinary SMS, so there is no server or account. The same APK is installed on both phones.

## How it works

**Sending phone**

- Opening the app starts a 3 second countdown, then sends "Come by when you can".
- "COME NOW" sends the urgent alert at once. "Cancel" sends nothing.
- Afterwards it shows whether the message was sent and when the other phone answered, with
  buttons to call, escalate or report a false alarm.

**Receiving phone**

- A full-screen alarm appears over the lock screen and plays on the alarm volume, also when the
  phone is silent. The urgent alert is louder and uses the alarm ringtone.
- "I'm coming" stops the alarm and replies by SMS. "Call her" opens the dialler.
- An alert nobody answers stops after 5 minutes and leaves a notification.

Only messages from the configured number are acted on.

## Install

1. Copy the APK to the phone and open it. Allow installing from that source.
2. Open the app, pick the role and enter the other phone's number.
3. Tap "Fix" on every row until all say OK. If SMS is blocked: the app's settings page, three dots,
   "Allow restricted settings", then "Fix" again.
4. Open the app at least once after installing, or Android delivers no messages to it.

**Side button (Samsung, sending phone):** Settings → Advanced features → Side button →
Double press → Open app → Store Alert.

**Check on the real phones:** whether the Samsung asks for unlock before opening the app from the
side button, and "Test alarm" on the receiving phone. "I'm coming" after a test sends a real SMS.

## Build

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew assembleDebug testDebugUnitTest
```

APK: `app\build\outputs\apk\debug\app-debug.apk`
