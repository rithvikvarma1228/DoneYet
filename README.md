# DoneYet for Android

Install the signed APK on Android 8 or later with an up-to-date Android System WebView. Allow notifications on first launch. No server, account sign-in or subscription is required. The installation begins with fresh data. App-private storage holds your settings and history. Uninstalling or clearing app data deletes them.

- Tap a goal to edit, skip or reschedule it. Tap a circle to complete, or swipe right. Long press to edit. Daily goals reset by the phone's local date. Days when the app was force-stopped may be absent.
- Enter your public LeetCode username in Settings to enable automatic tracking over HTTPS. It counts unique recent accepted problems by local date. The unofficial feed can be unavailable or miss results outside its latest 20 submissions. Tap refresh for an immediate check. The app also attempts background refresh about every 15 minutes when Android allows it. Clear the username and save to disable sync and enter progress manually.
- The microphone uses the system speech recognizer and requests offline recognition. Availability and network use depend on the recognizer. You can type instead.
- Enable Ring again if incomplete in Settings for a second notification using the phone ringtone between 8 AM and 10 PM. No calls are placed. Riding mode suppresses follow-ups. Android power saving, notification permissions, volume and Do Not Disturb can delay or silence reminders. Use this for everyday goals only.
## Home screen widget

Add DoneYet from your launcher’s Widgets menu. The dots show the most recent 140 days, reading left to right, top to bottom. The last dot is today.

- White means every goal was completed. Red means the day ended with unfinished goals.
- Gray marks a day without recorded goals. Today stays outlined while any goals are open.
- Tap the grid for a checklist of up to five goals. Tap a manual goal to complete it. Tap **Back to dots** to return.

![Widget with sample history](src/main/res/drawable-nodpi/history_preview.png)

## Updating to 2.1

Install over the previous version to keep your data. This update removes the original filming and editing reminders from today and the recurring schedule. Your past records, custom goals and renamed reminders stay in place.

## Building

Open this folder in Android Studio with JDK 17, SDK 35 and Gradle 8.9. The self-contained assets are in src/main/assets. For a command line build on Linux set JAVA_HOME, ANDROID_JAR (path to platform android.jar), BUILD_TOOLS (SDK build tools directory), SIGN_KEY (private keystore path) and KEY_PASS (strong password). Run bash package.sh. The script creates a signing key if absent. Keep the key and password private. Android requires the same signing key for upgrades.
