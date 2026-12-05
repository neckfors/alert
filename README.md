# Alert

Send an alert with your location to people you trust, by ordinary text message. Android, free, no
account and no server. The receiving phone shows the name it has saved for you.

Pick people from your contacts. Once set up, tapping the **Alert** icon sends after 10 seconds unless
you enter your code (or at once, if you choose that under Quick triggers), and three buzzes confirm it.
Entering any other code looks like a normal cancel but tells the others you need help; enter your own
code at the next countdown once you are safe. There is only ever one alert at a time.
Use the **Alert settings** icon to open without sending.

On a locked Samsung phone, a side button double press asks for the unlock code before it opens Alert.
The app cannot change that (nor by posing as a camera), and it cannot reliably count quick power button presses either. To send without unlocking, turn on **Lock screen button** under Quick
triggers.

> **No guarantee.** This app may fail or contain errors. Texts can be delayed or lost, and the phone
> can stop the app. Do not rely on it for your safety. In an emergency, call 112 or your local number.

**Download:** the APK is on the [releases page](https://github.com/neckfors/alert/releases/latest).
Open it on your Android phone, allow installing from that source, then open Alert once.
**Your phone may refuse to install it this way.** Then install it from a computer, see below.

## If the phone will not install it

### Why

Nothing is wrong with your download as such, but the phone cannot tell this app from a harmful one:

- **It is not from an app store.** Android and phone makers treat APK files from outside as risky.
- **It uses text message permissions** (send and receive). Alert needs them to work without a server,
  but SMS fraud apps ask for the same. Google Play Protect blocks such downloads in some countries
  ([Google's explanation](https://developers.google.com/android/play-protect/warning-dev-guidance)).
- **Samsung's Auto Blocker**, on by default on many newer Galaxy phones, blocks apps from outside
  Galaxy Store and Play Store
  ([Samsung's explanation](https://www.samsung.com/au/support/mobile-devices/protect-your-galaxy-device-with-the-new-auto-blocker-feature/)).
- **Google's developer verification** is being introduced country by country and is expected
  everywhere in 2027. This app's developer is not verified.

### Install with adb

adb is Google's official tool for installing apps from a computer over a USB cable.

1. On a Samsung: **Settings › Security and privacy › Auto Blocker** and turn it off.
2. **Settings › About phone › Software information**, tap **Build number** seven times (on other
   phones, Build number is usually directly under About phone).
3. In **Settings › Developer options**, turn on **USB debugging**.
4. On the computer, download and unzip
   [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), and put the
   Alert APK in the same folder.
5. Connect the phone with a USB cable, unlock it and accept **Allow USB debugging**.
6. In that folder, open PowerShell (Windows) and run, with the file name you downloaded:

   ```powershell
   .\adb install -r Alert-1.5.apk
   ```

   On macOS or Linux, use `./adb` in a terminal.
7. Turn USB debugging off again, and Auto Blocker back on. Open Alert once.

If a text message permission is greyed out as a "restricted setting", open the app's info page, tap
**⋮** and choose **Allow restricted settings**. Updates may need the same steps.

These steps switch off protections for a while. Only do it if you trust the app: the source code is
here, and you can build it yourself.

Still being tested. A full guide with screenshots will follow. Design, known limitations and build
steps are in [PLAN.md](PLAN.md). Licence: [MIT](LICENSE).

## Support

If you like the app, you can support the author on [PayPal](https://paypal.me/neckfors). Thank you!
