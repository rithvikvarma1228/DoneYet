# DoneYet 3.0

DoneYet is a local-first Android goal tracker for people who want to track daily habits alongside coding activity. It runs on Android 8.0 or newer. The interface uses native Java views, rounded translucent panels, a shaded backdrop and animated progress rings. Both dark and light themes are available.

![Today, developer activity, Year in Pixels, Habit DNA and a simulated reminder](docs/preview.jpg)

*Android 15 view renders with sample activity. The example accounts and history are illustrative.*

## First run

1. Install the signed APK and allow notifications. If upgrading from 2.1.1, install over the existing copy with the same signing key. Uninstalling or clearing app data erases local history. The native app uses the previous goal store. Choose your theme again in Settings.
2. Open **Today**. Tap the plus on a manual goal to record progress. Tap its title for details or hold to edit. Create one-off or daily goals, select a category and set a reminder time. The microphone opens the system voice recognizer and lets you review the result before saving.
3. In **Code → Manage accounts**, enter either or both public usernames. Keep **Add a daily GitHub goal when linked** selected to create a one-commit goal. Tap **Save and sync**. The starter LeetCode goal tracks three distinct accepted problems. Edit either target as needed.
4. In **Settings**, try **Preview simulated call**. To enable follow-ups, select **Ring for unfinished goals**, choose the delay and tap **Save settings**. Set the daily review time here too.
5. Long-press an empty area on the home screen, open **Widgets**, find **DoneYet** and add **Year in Pixels**. The original dot history widget remains available.

## How tracking works

- **GitHub** uses public commit search by author and author date for the current local day. Each request reads up to 100 indexed results. The app counts distinct commit hashes. Private repositories, unindexed commits and activity outside the search results can be absent. Counts can differ from the GitHub contribution calendar.
- **LeetCode** reads the latest 20 public accepted submissions through the site's GraphQL endpoint. Repeat solutions to the same problem count once per local day. Activity outside that window can be missed between syncs.
- Each service has its own local cache. Changing a username clears that service's cache. A linked goal takes its count from the service. Clear the username for manual tracking. Refresh with the circular arrow on **Code**.
- The app checks on opening and requests background checks about every 15 minutes while accounts are linked. Android can defer work during Doze or battery saving. Rate limits, indexing delays, changes to public endpoints and network errors can affect freshness.

## Habit DNA

The app calculates completion, full days, on-time manual finishes and recovery after missed days using the previous 56 days. It also compares completions in the last seven days, including today, with the preceding seven. Days without records are excluded from the completion rates.

For each recurring goal, recommendations need at least five prior days with that goal. The app groups outcomes by scheduled hour and estimates success as `(completed + 1) / (attempts + 2)`. An alternative hour needs at least four observations, at least three for the current hour and an estimated advantage of 12 percentage points. With five or more logged manual finishes, a fallback uses the middle finish time rounded down to a quarter hour, minus 15 minutes. It only offers a change of at least 30 minutes in this fallback.

Suggestions explain their evidence. Applying one updates today's schedule and the recurring template. Past records stay intact. These estimates describe personal history and carry no guarantee of future performance.

## Simulated calls and privacy

A regular notification comes first. The default follow-up delay is 15 minutes. An unfinished goal can then trigger a local ringtone and an incoming-call-style screen. Answer to complete a manual goal or check linked activity. You can also dismiss or snooze for ten minutes. Optional read-aloud uses an installed offline voice.

- Follow-ups run from 8 AM until 10 PM local time, within 90 minutes of the scheduled reminder. Riding mode, completion, skipping and stale linked activity suppress the ring.
- Full-screen display is optional. Turn on **Show over lock screen when allowed** only if you want the goal visible there. Android 14 and newer may require **Full-screen alert access**. Android controls whether the screen opens. Tap the high-priority notification if it does not. Ringer mode, channel settings, Do Not Disturb and battery restrictions can affect reminders.
- No phone number, telephony service, password or access token is needed. The app stores data in private SharedPreferences with Android backup disabled. Manual tracking, history, the widgets and simulated calls work offline. Linked activity requires internet and sends the configured username to its service. Voice input depends on the installed system recognizer, which may use a network connection.

## Year in Pixels

Each row represents a month. Lime means all goals were completed, lavender means partial completion and coral means no goals completed on a past tracked day. Gray includes untracked days and pending activity. Future dates are dimmed and today is outlined.

Use the widget arrows to browse years, tap the year to return to this year and tap the filter to cycle categories. Each widget remembers its own selection. Tap the grid to open **Year** with that year and filter, then choose a month and day to inspect goals.

## Build and test

Use JDK 17, Android SDK 35 and Gradle 8.9 with Android Gradle Plugin 8.7.3. Set ANDROID_HOME or configure the SDK in local.properties. Use an installed Gradle distribution or open this directory in Android Studio.

```sh
gradle testDebugUnitTest assembleDebug
```

The debug APK is in `build/outputs/apk/debug/`. Its debug key cannot update a release signed with a different key. The tests use JUnit 4 and Robolectric on API 35. ReleaseTest covers the store, sync, dates, suggestions, reminders and widget actions. ScreenTest renders sample screens to `build/reports/screens` using native graphics. For release checks on a phone, confirm the launcher widget, status bar spacing, a timed alarm while locked and a refresh of both public accounts.

For a standalone signed build on Linux with SDK Build Tools 35, set JAVA_HOME and ANDROID_HOME. Keep the signing material outside the repository.

```bash
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
export BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
export SIGN_KEY="$HOME/doneyet-release.jks"
read -rsp "Keystore password " KEY_PASS
export KEY_PASS
bash package.sh
unset KEY_PASS
```

The script creates a key at SIGN_KEY if missing, signs and verifies the APK, and writes `DoneYet.apk`. Save your own key securely for updates. No release key ships in this repository.

## Code map

| Component | Purpose |
| --- | --- |
| Glass, Setup | Native screens, system insets, cards, navigation, voice and goal editing |
| Store | Local daily history, recurring templates and state changes |
| Developer | Public activity, local-day boundaries, deduplication and cache freshness |
| Patterns | Local statistics and suggested reminder times |
| Alarm, Reminder | Background checks, daily review, notifications and simulated calls |
| Pixels, YearWidget, History, Goals | Calendar state, grid rendering and home-screen interactions |

Manrope font and Lucide icon license files are in `src/main/assets`.
