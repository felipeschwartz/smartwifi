# Smart Wifi: Android technical feasibility

Recorded on 2026-11-30
Competitor analyzed: SmartWiFiSelector

> Note: this file was rebuilt from the conversation history. The original version (with all 8 hypotheses and the "App design" section) was not in the repository. The passages marked **[REBUILD]** still need to be redone.

## Competitor: SmartWiFiSelector

* Play Store: https://play.google.com/store/apps/details?id=com.tartar.strongestwifi
* Switches to the network with the strongest signal (RSSI), with a configurable threshold (e.g. ~20% stronger), an adjustable scan interval, network exclusion, a 5 GHz preference, a sleep mode and a mobile-data fallback.
* Paid app with a 7-day trial and about 1.13k reviews; last updated on 2022-07-23.
* Reported problems: it stopped switching by itself on newer devices, and the battery manager kills the background service.
* Gap: it decides by signal alone, not by the real quality of the connection.

## Android restrictions (2026)

### 1. A regular app cannot switch networks directly

* Since Android 10, manually configuring the Wi-Fi network list is restricted to system apps and DPCs (device owner/profile owner).
* `enableNetwork()`, `disableNetwork()`, `reconnect()`, `disconnect()`, `removeNetwork()` and `reassociate()` always return `false` for apps targeting 29+.
* `setWifiEnabled()` also returns `false`; the recommended approach is to open the settings panel (`Settings.Panel.ACTION_WIFI`).
* Since 2026-08-31, new apps and updates on Google Play must target Android 16 (API 36). An old target cannot be used as a shortcut.

### 2. Alternative: the suggestion API (`WifiNetworkSuggestion`)

* The app supplies credentials and priorities (`setPriority`, `setPriorityGroup`), but the system makes the choice.
* The user approves the app (per app, not per network): on Android 11+ a dialog appears with the app in the foreground, or a notification when it is in the background.
* The app needs the network password; it cannot read the networks the user has already saved.
* If the user manually disconnects from a suggested network, it stops being considered for automatic connection for a while.
* **Priority: the HIGHER the number, the higher the priority (0 is the lowest).** Confirmed in the official documentation on 2026-12-01. This document used to say the opposite (an error). `setPriority` exists since API 29; `setPriorityGroup` since API 31.
* **minSdk 31 (Android 12)**: decision kept, but the earlier reason was wrong (`setPriority` does not require API 31). Confirm the Android version of the S20 FE (it shipped with Android 10).

### 3. Scan limits

* In the foreground: a burst of up to 4 scans and then about 1 every 30 s. When throttled, Android returns the previous results instead of an error.
* In the background: full scans only a few times per hour; Android Vitals considers more than 4 per hour excessive.
* It is possible to passively listen to the `SCAN_RESULTS_AVAILABLE_ACTION` broadcast (scans made by other apps or by the system).
* It requires the location permission; in the background it also requires `ACCESS_BACKGROUND_LOCATION` and a foreground service.

### 4. Performance measurement

* Only the currently connected network's latency, packet loss and throughput can be measured.
* For networks the device is not connected to, only the signal (RSSI) can be obtained, via a scan.

## Possible directions

1. Continuously monitor the quality of the current connection (latency, loss, throughput).
2. When the quality drops: (a) adjust the priority of the networks registered in the app via suggestions, or (b) notify the user and open the Wi-Fi panel so they can switch with one tap.
3. Differentiator: a performance history per network/BSSID (by time, by place) and, eventually, data shared between users, to decide by real quality and not only by signal.
4. Stack: in React Native/Expo, the Wi-Fi part requires a native Kotlin module (development build; it does not work in Expo Go).
5. iOS: even more restricted; it does not allow listing nearby networks.

## Decisions (2026-11-30)

* **Platform:** Android only. For personal and family use; the Play Store comes later.
* **Networks:** each 5 GHz network has its 2.4 GHz pair with different names (e.g. `schwartz` and `schwartz5G`). This is a rule of the app and removes the need to distinguish by BSSID.
* **Mesh:** the home network is a mesh. Each node has its own BSSID, but the name per band is the same. The app decides only between 5 GHz and 2.4 GHz; switching between nodes is up to the system's roaming. Record the current node in the history.
* **Switching:** automatic, through the suggestion API. Plan B: notification + Wi-Fi panel.
* **Rule:** leave 5 GHz when the signal reaches ~1 or 2 bars, even if the connection is working. Use dBm, not bars.
  * Hysteresis: leave below -75 dBm, return above -65 dBm (guesses, to be calibrated), requiring the condition to hold for a few seconds.
  * Do not compare RSSI between bands; look at 5 GHz on its own.
  * Returning to 5 GHz depends on the RSSI from scans, so it tends to be slower than leaving.
* **Screen:** the app only acts while the screen is on. Screen turns on, scan, and if 5 GHz has a good signal, switch. To receive the screen-on notice, the app needs a foreground service (persistent notification).
* **Language:** native Kotlin, minSdk 31. Suggested package: `com.felipeschwartz.smartwifi`.
* **Test devices:** Galaxy S23 Ultra, S26, S21 FE and S20 FE (start with the S23 Ultra or S26).
* **Environment:** Android Studio on Linux; the project outside synchronized folders. The person creates the skeleton in Android Studio and the code is written here.

## Prototype hypotheses (to be confirmed on the devices)

Felipe's answers, treated as hypotheses and not as facts:

1. Raising the priority of `schwartz` makes the system leave `schwartz5G` even though the connection still works (weak signal, 1 or 2 bars).
2. With the screen off, nothing happens; with the screen on, the switch happens after the scan.
3. Networks already saved in the system do not get in the way (risk: they may take precedence over the suggestions).
4. One UI suspends the app in the background (likely; mitigate with a battery optimization exemption and a foreground service).

**[REBUILD]** The other 4 hypotheses of the original version are not in the history.

## App design

**[REBUILD]** The original section covered: concepts (network pair, current state, preference, rule with hysteresis; higher number = higher priority), screens (Home, Networks, Rules, Diagnostics with an exportable log, Permissions), components (current-network monitor, scan reader, suggestion sender, a pure, testable decider, a foreground service reacting to the screen turning on), the automation flow, permissions (foreground service type to be confirmed) and four phases (manual probing, automation, real-quality measurement, polish).

## First prototype

* Screen to register a network pair (2.4 GHz and 5 GHz) with a password
* Location permission request and suggestion approval
* Live panel with the band, RSSI and link speed of the current network
* Manual button to switch the priority between the networks

The automatic rule and the "screen on" service are left for the second round.

## Results with the corrected priority (2026-12-01, Galaxy S23 Ultra or S26, strong signal)

Only the app's suggestions were in play (saved networks forgotten; Samsung's Wi-Fi screen showed "Connected via SmartWifi").

* In 6 of 6 priority submissions, the phone went on its own to the preferred band in 4 to 5 s (11:09:30 to 11:10:45), always with the suggestion-connection event and the COMPLETED state.
* Connecting to 5 GHz through a suggestion works (correct password and security, link of 1080 to 1200 Mbps).
* Each switch has a drop of about 3 to 4 s ("Disconnected"), because the app removes all suggestions and resubmits them. It is not known whether the priority can be changed without dropping the connection.
* All tests were done with a strong signal on both bands (-27 to -43 dBm). Testing with a weak 5 GHz (near -75 dBm) is still missing.
* Connecting to a network manually in the settings saves the network again and may override the suggestions. Tests should avoid manual connection.

Next tests: weak 5 GHz with "Prefer 2.4 GHz" (does the switch happen?), weak 5 GHz with "Prefer 5 GHz" (does the system get stuck on the weak 5 GHz?), and changing the priority without removing the suggestions.

### Test with a weak 5 GHz (2026-12-01, 11:14 to 11:22)

* The phone stayed on 5 GHz at -75, -77 and -82 dBm for about 4 min, with 5 GHz preferred and 2.4 GHz available at -64 dBm. The system did not leave on its own. The link fell from 1200 Mbps (-39 dBm) to 34 Mbps (-82 dBm).
* "Prefer 2.4 GHz" at that point took the phone to 2.4 GHz in 11 s (11:18:42 to 11:18:53), going through ASSOCIATING and ASSOCIATED.
* "Prefer 5 GHz" at a weak spot (5 GHz at -71 dBm on the nearest node, -83 on the other): the system reconnected on 2.4 GHz (-65 dBm) in 14 s. The priority is a preference; the system refuses a 5 GHz that is too weak. Single sample.
* Returning to 5 GHz on its own, while near the node with 5 GHz preferred: not yet proven (the capture was a few seconds after arrival).
* With a poor signal the switch is slower (11 to 14 s) than with a strong signal (4 to 5 s).

### Automation and choosing between Wi-Fi and mobile data (2026-12-01, 13:57 to 14:05)

* The automation worked in both directions: it left 5 GHz at -78 dBm after 10 s (14:03:22) and connected on 2.4 GHz in 4 s (14:03:26); it returned to 5 GHz with 5 GHz seen at -54 dBm after 16 s (14:05:10) and connected in 5 s (14:05:15). Earlier, in another round, leaving took 14 s with a worse signal.
* The 2.4 GHz Wi-Fi stayed connected, but Android moved the traffic to mobile data: at 14:03:42 the internet started going out over mobile data while the Wi-Fi was still connected and validated by Android (no "Disconnected" line between 14:03:26 and 14:05:10); it went back to Wi-Fi at 14:04:36. The same happened at 14:01:45, still on 5 GHz at -68/-74 dBm.
* What decides where the internet goes out (Wi-Fi or mobile data) is the system, not the suggestion API. It is not known whether it is Android's network scoring or a Samsung feature (something like switching to mobile data when the Wi-Fi is unstable). To be confirmed by turning the feature off and repeating the test.
* The app has no way to force the use of Wi-Fi. It can only show what is happening (the "Internet goes out through" and "Wi-Fi validated by Android" panel).

### With Samsung's "Smart Wi-Fi" turned off (2026-12-01, 14:10 to 14:13)

* The user turned off One UI's "Smart Wi-Fi" feature before this round.
* After connecting on 2.4 GHz (14:12:04, validated at 14:12:10), the internet stayed on Wi-Fi for about 63 s, until the app returned to 5 GHz (14:13:17). No switch to mobile data. In the previous round (feature on), the internet left Wi-Fi 14 s after connecting on 2.4 GHz.
* It is a single round; it needs to be repeated a few times to confirm. If confirmed, the app should guide the user to turn this feature off, and the installation must include that step.
* Timings in this round: leaving the weak 5 GHz (-82 dBm) took about 8 s until connecting on 2.4 GHz, with the internet validated 14 s after the trigger; the return to 5 GHz took 4 s, validated 6 s later.

## Test results (2026-11-30, Galaxy S23 Ultra or S26, prototype)

Observations from the prototype's log. Where there is doubt, it is stated. Nothing here is a final conclusion.

> **Warning:** all the tests below, up to 2026-12-01, used the priority backwards. The app sent 0 for the preferred band, but in the API 0 is the LOWEST priority. The "Prefer 2.4 GHz" and "Prefer 5 GHz" buttons were, in practice, giving priority to the opposite band. In 5 of 5 resubmissions of suggestions the system connected on the band opposite to the one the app said it preferred, which matches this. The results need to be redone with the corrected numbering (commit of 2026-12-01). The conclusions below about "the priority does not rule" are suspended until then.

**Main function (return to 5 GHz without blocking 2.4 GHz)**
* Without the app's suggestions, the phone stayed on 2.4 GHz (-36 dBm) for more than 1.5 min near the node, even with a strong 5 GHz (~-40 dBm). This is the problem the app must solve.
* After "Prefer 5 GHz", the phone moved to 5 GHz in about 40 s (17:38:38 to 17:39:24). It is not proven that this was due to the suggestion: the suggestion-connection event did not appear (see the error below).

**Weak signal**
* With 5 GHz at -73/-74 dBm and 2.4 GHz preferred, the phone stayed on 5 GHz for more than 2 min. It only switched to 2.4 GHz about 20 s after "Remove suggestions", and the cause was unclear (the removal, or the signal getting worse). The priority alone probably does not pull the phone off a weak 5 GHz.
* With 5 GHz preferred, the phone stayed on it at -70/-72 dBm and did not let 2.4 GHz in. Risk: preferring 5 GHz all the time blocks 2.4 GHz. The rule must lower the priority of 5 GHz when its signal weakens.

**Removing and resubmitting suggestions**
* It drops the current connection and the system reconnects on the opposite band (2 samples: 17:41:09 and 17:41:29). It may be a lever for a quick switch. It needs more samples.

**Other observations**
* Roaming between the mesh nodes works through the system, even at -70 dBm.
* 2.4 GHz shows a signal 13 to 15 dB stronger than 5 GHz on the same node. Do not compare between bands.
* During network changes, transient readings appear (hidden name, empty BSSID or 00:00..., RSSI -127). The decider must ignore them.
* Rapid alternation between bands (5 times in 25 s, 17:39:42 to 17:40:06) without touching the buttons: the rule needs hysteresis and a minimum time.
* The app appears as authorized to suggest networks (the system list shows the suggestions), but no approval prompt appeared in round 1.
* "View system suggestions" lists the stored suggestions (Android 13+).

**Error fixed in the prototype:** the "connected through a suggestion" event did not arrive because `setIsAppInteractionRequired(true)` was missing. Fixed on the branch; not yet tested.

**Pending**
* Repeat the test of returning to 5 GHz with the event enabled (3 repetitions).
* Round 2: only the app's suggestions, without the networks saved in the system. The user has already done it, but the result has not been analyzed yet.
* Test the remove/resubmit suggestions lever as a forced switch.
* The "Prefer 2.4 GHz / 5 GHz" buttons are test tools and do not exist in the final app.

## Background service (2026-12-01, not yet tested on the device)

* `WifiGuardService`: a foreground service (type `location`) with a persistent notification. It listens for the screen on/off notice; with the screen on it runs the rule every 2 s (scan every 30 s), and with the screen off it stays on standby. When the screen turns on, the decider's wait restarts from zero.
* Thresholds and the "automation on" state are stored on the device; the service reads them. The screen only turns the service on/off and shows the shared log.
* New permissions: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. The screen has a button to request the battery optimization exemption.
* Points to verify: whether One UI suspends the service even with the exemption; whether scanning and reading the network work with the app in the background; whether the service survives a screen off for hours; relaunching after a phone restart only happens when the app is opened (automatic start not yet implemented). Correction on 2026-12-01, checked against the official documentation: the `location` type is NOT on the list of types blocked from BOOT_COMPLETED (Android 15: dataSync, camera, mediaPlayback, phoneCall, mediaProjection, microphone), but a `location` service cannot be created with the app in the background (the boot case) unless the user has granted ACCESS_BACKGROUND_LOCATION ("Allow all the time"). In other words: starting at boot is possible as long as location is allowed all the time. The documentation consulted does not cover Wi-Fi scanning or RECEIVE_BOOT_COMPLETED.

### Background service: first test (2026-12-01, 14:25 to 14:29, Galaxy S23 Ultra or S26)

* Permissions granted, app exempt from battery optimization, automation turned on at 14:26:26.
* The service followed the screen: standby at 14:26:55 and 14:28:36 (screen turned off), active at 14:27:57 and 14:29:10 (screen turned on).
* Leaving the weak 5 GHz: the screen turned on at 14:27:57; at 14:28:07 (10 s later, with 5 GHz at -82 dBm) the rule decided; it connected on 2.4 GHz at 14:28:13 (6 s) and the internet was validated over Wi-Fi at 14:28:17.
* Returning to 5 GHz: the screen turned on at 14:29:10; at 14:29:30 the rule decided (5 GHz seen at -35 dBm for 16 s); it connected at 14:29:34 and the internet was validated at 14:29:36.
* The suggestion-connection event is now recorded by the service.
* The wait restarts from zero when the screen turns on (the first decision comes 10 to 20 s after the screen turns on).
* Reported by the user: before moving away from the router, the app was closed completely (removed from recents); the notification stayed active and the switches above happened with the app closed. The app was only reopened far from the router to look at the signal.
* Not verified: the notification over long periods, screen off for hours, device restart.

### File log (2026-12-01, not yet tested on the device)

* The log is also written to a file (`smartwifi.log`, rotated at 512 KB; the previous one stays as `smartwifi.log.1`) and reloaded when the app opens. Each process start records the line `PROCESSO: o app iniciou (processo novo)`: if it appears in the middle of the day without the user having opened the app, Android ended the process (it is the sign that Samsung killed the service).
* "Share log" buttons (sends the complete file through `FileProvider`) and "Clear log".

### Adjustable waits (2026-12-01)

* The waits to leave a weak 5 GHz and to return to a good 5 GHz became adjustable on the screen (seconds) and got a lower default: 6 s to leave and 6 s to return (previously 10 s and 15 s). The minimum interval between switches remains 60 s.
* Returning to 5 GHz still depends on a recent scan (3 to 5 s, limited by Android); leaving uses the signal of the current connection and needs no scan.

### Reminder after restarting the phone (2026-12-01, not yet tested on the device)

* Instead of starting the service by itself at boot (it would require location "all the time"), the app receives `BOOT_COMPLETED` and, if the automation was on, shows a notification "Smart Wifi stopped: tap to open the app". When the app opens, the screen relaunches the service (as it already did) and the reminder is removed.
* It records the line `BOOT: ...` in the log. Without the notification permission the notice does not appear (it is recorded in the log).
* Limitation: automatic switching only comes back after the user taps the notification. Samsung may prevent the restart notice from being received if the app is in "sleeping apps".

### 22 h 48 min test with the app closed (12-01 14:39 to 12-02 13:27, Galaxy S23 Ultra or S26)

Conditions: background service on, app closed and exempt from battery optimization, waits of 6 s, thresholds -75 and -65 dBm, version with a file log (without the restart reminder). A 146-line log.

* **The process was not ended at any point**: only one `PROCESSO:` line (the start, at 14:39:20). No errors, denied scans or suggestion failures in the log. This answers the main doubt about Samsung killing the service: it did not kill it in the 22 h 48 min of the test, including a period of 7 h 43 min with the screen off (22:17 to 06:00).
* The service followed the screen: 62 screen-on sessions (254.6 min in total, the longest at 31.2 min); 5 of them shorter than 6 s (the screen lights up and turns off, for example because of notifications), 57 of 6 s or more.
* **4 automatic switches in ~23 h**, all successful, with the suggestion-connection event 3 to 7 s after the request: 22:07:27 leaving 5 GHz (-78 dBm, screen on for 228 s); 06:04:05 return to 5 GHz (-54 dBm, 11 s after the screen turned on); 08:03:49 leaving (-84 dBm, 16 s after the screen turned on); 08:20:26 return (-58 dBm, 7 s after the screen turned on).
* Two suggestion-connection events with the screen off and no decision from the app (17:10:59 and 10:28:15): the system itself reconnected using the app's suggestions.
* **Log gap**: the service only records decisions. The connection lines (network, band, signal, internet validated) come only from the screen and only appear with the app open. So it is not possible to know which band the system connected to in the two events with the screen off, nor the signal over the course of the day.
* Reported by the user: no problem noticed during the day (no drops, unwanted switches or slowness). Battery (Samsung's "Battery activity" screen, 12-01): SmartWifi 1.3% of the day's consumption (total daily use of 98%, screen on 4 h 51 min), with 11 min of the app's own screen time. That day includes the manual tests with the app open, so the cost of the service alone is lower. On 12-02 the app does not appear in the list. For comparison on the same day: Black Deck 15.3%, Instagram 5.7%, Maps 4.6%, Google 1.2%.

### Network logging by the service (2026-12-02, not yet tested on the device)

* The service now records connection changes even with the app closed and the screen off, using Android's own notifications (`NetworkCallback`), with no scanning or periodic polling: lines `REDE: <network> em <band>, <signal> dBm, bssid ..., link ... Mbps, internet validada/NÃO validada` (only when the network, band, node or validation change), `REDE: Wi-Fi desconectado.` and `INTERNET: agora sai pelo Wi-Fi/dados móveis.`
* With the service running, the screen stops recording the same lines (to avoid duplicates). Without the service, the screen keeps recording as before.

### Friendly screen (2026-12-02, not yet tested on the device)

* **Home screen**: a large card with the state ("Wi-Fi 5 GHz, Schwartz_5G, good signal (-48 dBm)"; a warning when the internet is going out over mobile data), a "Automatic switching" switch, "Last switch" (recorded by the service) and a "To work well" list: configured networks, permissions, battery exemption and confirmation that Samsung's "Smart Wi-Fi" was turned off.
* **Networks screen**: pair registration with validation (different names, WPA2 password of 8 to 63 characters) and a "Use the currently connected network" shortcut to avoid upper/lower case mistakes.
* **Advanced**: the previous technical panel, with the log and the test buttons, reachable through a button on the home screen.
* Signal labels (excellent, good, fair, poor): 5 GHz from -55, -65 and -75 dBm; 2.4 GHz from -60, -70 and -80 dBm. These are initial values, not calibrated.
* Still without a final icon and name, without its own theme and without password encryption.

### First use: permissions before the networks (2026-12-02, user suggestion; not yet tested)

* On first use the app opens on a **permissions** screen (precise location, nearby Wi-Fi devices and notifications), before the network registration, because without them the "Use the currently connected network" shortcut does not work. If the user denies, the screen offers to open the app settings or to continue anyway.
* When saving the networks (and also when granting the permissions, if the networks already exist), the app sends Android the two networks as suggestions with a **preference for 5 GHz**, and warns that Android may ask for authorization to suggest networks.
* Observed by the user: on the S21 FE, USB debugging stayed blocked ("Blocked by Auto Blocker", One UI's Auto Blocker) until the USB cable commands option was turned off in Security and privacy. The same feature may block the installation of an APK from outside the store on the family's phones.

### Setup flow and dashboard (2026-12-02, user suggestions; not yet tested)

* **First-use flow**: permissions, then networks (with a Show/Hide button on the passwords), then an **intermediate "Almost ready" screen** with the automatic switching toggle, the battery exemption and the confirmation of Samsung's "Smart Wi-Fi", ending with the **"Finish initial setup"** button. After that the app opens straight on the dashboard. Anyone who already had networks and automation on before this version skips the initial setup. The intermediate screen also opens later, through the "Automation settings" button on the dashboard (with a "Back" button).
* **Dashboard**: a "Connected network" banner (name, band, signal in dBm, signal label, link speed, access point, where the internet goes out) and, below, a card for each network in the pair (5 GHz and 2.4 GHz) with the live signal (from the connection or the scan), "seen X s ago" and the note that the app switches bands when 5 GHz is poor. It also shows whether automatic switching is on and the last switch.
* **Colors**: green (good), yellow (fair), red (poor). 5 GHz uses the same thresholds as the rule: good from the return threshold (-65 dBm), fair down to the leave threshold (-75 dBm), poor below it, which is when the app moves to 2.4 GHz. 2.4 GHz: good from -70 dBm, fair down to -80 dBm, poor below that (initial cutoffs, not calibrated).
* The dashboard requests a scan every 30 s only when the service is not running (with the service, the service requests it).

### Screen adjustments requested by the user after testing on the S21 FE (2026-12-02; not yet tested)

* **Keyboard covering the field**: with `enableEdgeToEdge()` the manifest's `adjustResize` has no effect on current Android; the screens with text fields (networks and Advanced) now use `imePadding()` (the scrollable area shrinks when the keyboard opens and the focused field scrolls into view), and the root consumes the insets already applied by the Scaffold so as not to add the navigation bar twice.
* **Networks screen**: each network is now a separate card (2.4 GHz and 5 GHz) with a name and password; the "Use current" shortcut moved inside the name field (like the password's "Show/Hide").
* **Dashboard**: two cards instead of three. The connected network's card gathers the details (link, access point, internet); the separate "connected network" card only appears when the phone has no Wi-Fi or is on a network outside the pair.

### Networks already saved in Android with the same name (2026-12-02)

* **The app cannot forget saved networks.** Checked in the official documentation: for apps targeting 29 or higher, `removeNetwork()` always returns `false` and `getConfiguredNetworks()` always returns an empty list; configuring the network list is restricted to system apps and DPCs. The app cannot even see which networks are saved.
* **Whether a saved network gets in the way of the suggestions, the documentation does not say.** The pages consulted have no sentence about the order between networks saved by the user and the app's suggestions, nor about the same name (SSID) in both cases. The only ordering sentence is that the platform chooses the access point based on the entry from the app and from others.
* **Own evidence**: all the reliable switching tests were done after forgetting the networks (Samsung's Wi-Fi screen showed "Connected via SmartWifi"). The earlier tests, with the networks saved, used the inverted priority, so they do not separate the two causes. **The direct test is missing**: saved networks present, correct priority, and see whether the switch works and whether the suggestion-connection event appears.
* **How to detect it**: the `ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION` event only arrives when the connection came from an app suggestion. If the app requests a switch and the phone lands on the expected network without this event, it is a sign that a saved network is being used instead of the suggestion.
* **Direct test result (2026-12-02, S21 FE, reported by the user)**: with the networks saved in Android, the system **did not follow the rule** (it did not go to 2.4 GHz with a weak signal nor return to 5 GHz with a good signal) until they were deleted. In other words, **saved networks with the same name get in the way**: they have to be forgotten manually in the Wi-Fi settings.
* **Implemented in response (not yet tested)**: (1) on the first-use intermediate screen, an item with the explanation, the path (Settings > Connections > Wi-Fi > gear > Forget), a button that opens the Wi-Fi settings and a confirmation; (2) detection in the service: after requesting a switch, if the suggestion-connection event does not arrive within 30 s, the app records `AVISO: ...` and shows on the dashboard the card "Warning: saved network in Android", with the "Open Wi-Fi" and "I already forgot" buttons; the warning disappears when a suggestion event arrives.
* **If the test shows interference**: add to first use a step with instructions and a button that opens the Wi-Fi settings to forget the networks, and a warning on the dashboard when the detection above fires.

### 24 h 51 min routine test on the Galaxy S23 Ultra (12-02 13:43 to 12-03 14:34, previous version of the app)

Version with the service and the network log, without the new screens or the saved-network warning. Thresholds adjusted by the user on this device: leaving 5 GHz below -85 dBm, return from -75 dBm (waits of 6 s). A 428-line log.

* **The service was not ended**: no `PROCESSO:` line in the period, no errors. 84 screen-on sessions (255.9 min), 4 of them shorter than 6 s.
* **4 automatic switches**: 22:20:11 leaving 5 GHz (-87 dBm), 05:43:32 return (-60 dBm), 12:46:46 leaving (-87 dBm), 12:56:17 return (-61 dBm). Two returns and two departures, without alternation between the bands.
* **Time between the decision and the suggestion connection**: 4 s on both returns; 34 s on the first departure (the screen turned off 2 s after the disconnection and the connection came 6 s after the screen turned on again); 224 s on the second departure (5 GHz at -87 dBm, user far away; it only connected on 2.4 GHz, at -45 dBm, after getting closer to the router).
* **Arriving home**: at 11:01:44, with the screen off, Android itself connected through an app suggestion straight to 5 GHz (-38 dBm), with no decision from the app.
* **Internet validation after connecting**: median of 3 s (33 connections), maximum of 44 s (2.4 GHz at -74 dBm, link of 6 Mbps).
* **Repeated reconnections at night, to investigate**: 26 cycles of "Wi-Fi disconnected, mobile data, reconnection through a suggestion" between 23:00:12 and 00:22:33 (82 min), all with the screen off, on the 2.4 GHz network at -69 to -74 dBm (link of 6 Mbps at first, 78 Mbps later). Interval between disconnections: minimum 47 s, median 128 s, maximum 604 s. Each reconnection came back in 2 to 10 s through the app's suggestion. After that, 5 h 21 min without a single disconnection (00:22 to 05:43). The app decided nothing in that period (screen off). Unknown cause: marginal signal on 2.4 GHz, mesh steering, the device's power saving, or interference. Comparing with the S21 FE and S26 logs from the same night separates "router/mesh" (if they also dropped) from "device or position" (if only the S23 dropped).
* The S23's thresholds (-85/-75) show that per-device tuning matters: with 5 GHz at -87 dBm the link was still 175 Mbps.

### Routine test on the Galaxy S26 and comparison with the S23 Ultra (12-02 15:08 to 12-03 14:44)

New version of the app (new screens, saved-network warning, restart reminder) on the S26; default thresholds (-75 and -65 dBm). A 304-line log, 37 screen-on sessions (227.1 min).

* **First use validated**: at 15:11:33 the app sent the "initial preference for 5 GHz"; between 15:12:29 and 15:12:43 the user forgot the saved networks (first the phone dropped to 2.4 GHz with no suggestion event, that is, through a saved network; then it connected on 5 GHz through an app suggestion). No saved-network `AVISO:` line.
* **5 automatic switches, all successful**: departures from 5 GHz at 17:13:11 (-84 dBm), 21:23:37 (-84 dBm) and 11:39:25 (-77 dBm); returns at 18:00:08 (-40 dBm) and 12:46:31 (-41 dBm). Suggestion connection 3 to 14 s after the decision (14 s on the first, 3 to 5 s on the others); the decision came 6 to 11 s after the screen turned on.
* **The process was ended once**: `PROCESSO:` line at 21:43:45, with the screen off since 21:25:55 and no opening of the app (there is no "relaunching the service"). Android ended the process between 21:34:47 and 21:43:45 and **restarted the service by itself** (`START_STICKY`) in at most 9 min; the service went back to logging and deciding normally afterwards (EVENTs at 23:00, 11:01, 11:39, 12:46). On the S23 there was no ending in 24 h 51 min. To verify whether the S26 was exempt from battery optimization.
* **Wi-Fi drops happen on the 2.4 GHz network, and on both devices**: of the disconnections with the device on 2.4 GHz, S23 had 28 and S26 had 22; on 5 GHz only 3 (S23) and 4 (S26), explained by the app's decisions and by leaving the house. On the night from 22:30 to 01:00, the S23 (signal -69 to -74 dBm, link of 6 to 78 Mbps) had 26 drops and the S26 (signal -59 to -61 dBm, link of 78 Mbps) had 7; **3 of the S26's 7 drops fell within 7 s of an S23 drop** (23:00:05 and 23:00:12; 23:08:56 and 23:08:58; 00:06:42 and 00:06:43). In the afternoon (17:13 to 17:56) the S26, on 2.4 GHz at -55 to -66 dBm with the screen on, had 12 drops, while the S23, on 5 GHz, had 0. Provisional conclusion: the router/mesh's 2.4 GHz network is unstable in bursts, regardless of the device; the S23's weak signal probably increases the number of drops, but is not the only cause. Each reconnection came back in 2 to 10 s through an app suggestion.
* **Internet going out to mobile data without the Wi-Fi dropping**: S23 once, S26 14 times (12 of them between 17:14 and 17:53, each followed, about 15 s later, by a drop and reconnection). Consistent with Samsung's "Smart Wi-Fi" still being on on the S26 (on the S23 it was off). To confirm with the user.
* Arriving home: at 11:01:40, with the screen off, Android connected through an app suggestion straight to 5 GHz (-72 dBm, farthest node), as on the S23.
* **The two mesh nodes**: the router the user reported is a Huawei WS5200 V3, whose radios appear in the logs with the address prefix `80:cf:a2:34:06` (`:f4` on 2.4 GHz and `:f8` on 5 GHz). The other node has the prefix `88:8e:68:c8:fa` (`:74` on 2.4 GHz and `:78` on 5 GHz). The router is managed by the ISP, and the user cannot see its settings.
* **The 2.4 GHz drops are concentrated on one of the nodes**: counting the band and the node the device was on when it dropped, 48 of the 50 drops on 2.4 GHz were on node `88:8e:68:c8:fa:74` (S23: 28; S26: 20) and only 2 on the Huawei (`80:cf:a2:34:06:f4`, both on the S26). On 5 GHz the 7 drops (S23: 3; S26: 4) were explained by app decisions and by leaving the house.
* **Alternation between the two nodes on 2.4 GHz (S26, 17:20 to 17:48)**: 12 access point changes in 28 min, about every 2 min, always with similar signals (-55 to -66 dBm on both). In total, the S26 changed node 22 times on 2.4 GHz and 8 on 5 GHz; the S23, 6 and 5. Hypothesis to investigate: two nodes with the same name and a similar signal on 2.4 GHz make the device alternate between them, and each change may drop the connection for a moment.
* **Topology reported by the user**: the main node (`88:8e:68:c8:fa:…`) is in the living room and is wired to the computer; the Huawei WS5200 V3 (`80:cf:a2:34:06:…`) is in the office and connects to the main one over the Wi-Fi itself (the cable does not reach there). The bedroom, where the S23 spends the night, gets a weak signal and barely uses the internet. The login page at `192.168.3.1` identifies itself as "HUAWEI WiFi AX2S" and asks for the router password (not available to the user): the configuration panel remains inaccessible. Warning: the device's reset button (or "forgot password") restores factory settings and may wipe the configuration made by the ISP.
* Without access to the router, what can be done is to ask the ISP to check the 2.4 GHz channel and width and the interference, bringing the times of the drops, and to follow whether it changes anything.
* Battery (reported by the user, 12-03, Samsung's consumption screen): no noticeable impact. S23 Ultra: 0.3% of consumption on 12-02 and on 12-03 (the app running in the background with the screen on for ~4 h per day, with no manual use). S21 FE: the app does not appear in the consumption list on either day. S26: still to be checked. Comparison: on the first test day on the S23 (12-01, with a lot of manual use of the open app) it was 1.3%.
* **S21 FE (control, new version; 12-02 15:26 to 12-03 15:15, 23 h 48 min)**: the device stayed near the router, on 5 GHz at -42 to -47 dBm. After the initial setup (at 15:28:15 the user forgot the saved networks and at 15:28:18 the device connected on 5 GHz through an app suggestion, link of 1134 Mbps), the log has **no network, drop or switch line** in almost 24 h: a stable connection, with no disconnections, no node changes, no `AVISO:` and no process ending at all (a single `PROCESSO:` line, the start). Only 6 completed screen-on sessions, adding up to about 5 min of screen, that is, the device was barely used, which makes its battery consumption (it does not appear in the list) of little information. It serves as a control: on 5 GHz, near the router, there are no drops, which reinforces that the S23 and S26 drops are tied to the living room node's 2.4 GHz network.
* S26 battery (reported by the user, Samsung's consumption screen): 0.3% on 12-02 and, on 12-03, the app does not appear in the list. The three devices are therefore at 0.3% or less per day with the service running in the background.
* Missing: the check on the router/mesh (the ISP controls the panel).

### Encrypted passwords (2026-12-03; not yet tested on the device)

* **Before**: the passwords of both networks were kept in plain text in the app's preferences file. In addition, `backup_rules.xml` and `data_extraction_rules.xml` were the default templates (all commented out) and the app has `allowBackup="true"`, so with Google backup on, that file, with the passwords in plain text, could go to the cloud backup. Backups made before this change cannot be deleted by the app.
* **Now**: the passwords are encrypted with AES-256-GCM (random IV on every write; the field name is authenticated along with it) using an **Android Keystore** key (non-exportable, not requiring a screen unlock, so the background service can read it). The networks file was **excluded from backup** (cloud and device-to-device transfer).
* **Migration**: on first read, the old plain-text passwords are encrypted and the plain text is erased; if the migration fails, the old text keeps working and the migration is tried again. If the write cannot encrypt, nothing is written in plain text and the screen warns.
* **If the key is lost** (for example, a restored device or a removed key), the passwords cannot be decrypted: the network counts as "not configured" (`isComplete` now also requires both passwords) and the app asks for the registration again.
* JVM tests (9, passing): round trip, text with accents and symbols, a different IV on each encryption, the ciphertext does not contain the password, data from another field refused, a different key refused, tampered data refused, invalid inputs do not crash the app. The Keystore part, the migration and the integration with the screens only run on the device and have not been tested yet.
* What does not change: the password appears in memory while the app uses it and on the networks screen (Show button). Anyone with access to the unlocked phone and the open app sees the passwords.

### Networks screen: hidden passwords and buttons to change them (2026-12-03, user request; not yet tested)

* Before, the Networks screen loaded the saved passwords into the fields and the "Show" button revealed them.
* Now, on first use the screen is a form (passwords start empty, never loaded from storage). With the networks already complete, the screen shows only the names, the line "Password: saved and hidden" and, per network, the **Change network name** and **Change password** buttons, which open a window with a field (the window's "Show" reveals only what was typed just now). The saved password is not displayed anywhere on this screen.
* When saving a change, the app validates (different names, a password of 8 to 63 characters), writes it encrypted and resubmits the suggestions to Android keeping the band preferred at that moment (2.4 GHz if the phone is connected to it, otherwise 5 GHz).
* The Advanced screen no longer has network name and password fields: it shows only the names, "Passwords: saved and hidden" and a button that opens the Networks screen, where all editing is done. The Advanced test tools (prefer, remove and list suggestions) use the networks already saved, without rewriting them.

### 3-day, 14 h test on the Galaxy S23 Ultra, version with saved-network detection (12-03 18:01 to 12-07 08:23)

Device thresholds: leaving 5 GHz below -85 dBm and returning from -75 dBm (waits of 6 s). A 955-line log, 257 screen-on sessions (14.1 h in total, 36 shorter than 6 s). No errors.

* **A single `PROCESSO:` line** (12-04 23:19:36, 35 min after the screen turned off): Android ended the process and the service came back by itself (`START_STICKY`), as on the S26. One ending in 86 h.
* **12 automatic switches** (4 departures from 5 GHz, 8 returns): 9 connected through a suggestion within 6 s; the other 3 (1220 s, 439 s and 52 s) coincide with the user being far away or out of range and only reconnecting on getting closer to the router (reconnection at -28, -34 and -49 dBm).
* **All 3 saved-network `AVISO:` lines were false alarms**: in all three cases Android ended up connecting through an app suggestion ("suggestions are being used again"). The detection counted the 30 s in elapsed time, even with the screen off and no Wi-Fi. Fixed: it only concludes something when the phone is connected to a network of the pair, and the wait counts only with the screen on.
* **Spontaneous drops** (28 of 40; the other 12 were caused by the app's own decision): 16 on the 2.4 GHz of the living room node (A), 4 on the Huawei's 2.4 GHz (H), 5 on node A's 5 GHz, 3 on H's 5 GHz. Concentrated in bursts late at night: 12-03 22:42 to 23:58 (15 drops on 2.4 GHz) and 12-06 21:48 to 22:24 (6 drops); the rest are isolated, on 5 GHz with a good signal, and coincide with the user leaving the house (afterwards, 77 and 85 min without Wi-Fi). With the 12-02 log (S23 and S26), the bursts on 2.4 GHz already appear on 3 different nights, between 21:48 and 00:22; on the nights of 12-04 and 12-05 there was no burst.
* **Time per Wi-Fi state** (82.5 h): 5 GHz 56%, 2.4 GHz 38%, no Wi-Fi 5% (4.4 h, almost all of it with the user away from home).
* **Internet without validation for more than 30 s**: 4 times, all inside the 12-03 burst (116 s, 31 s, 35 s and 48 s).
* **Return to 5 GHz with a weak signal**: the return on 12-05 14:56 (5 GHz seen at -66 dBm) did not go to 5 GHz: Android reconnected on 2.4 GHz (-53 dBm); the app asked again at 15:00 (5 GHz at -49 dBm) and it worked. The other 7 returns were made with 5 GHz at -42 to -58 dBm and worked in 4 to 7 s. This device's return threshold of -75 dBm is lower than what Android accepts; the default of -65 dBm would have avoided that attempt.
* **Leaving 5 GHz with no 2.4 GHz available**: on the departures of 12-04 14:59 and 12-05 10:15 (5 GHz at -86 dBm, which was still working), the phone spent 20 min and 7 min without Wi-Fi until the user got close to the router. The app does not check whether 2.4 GHz is visible before leaving. Proposal: only leave if a recent scan shows the pair's 2.4 GHz with an acceptable signal (for example -80 dBm or better).

### Only leave 5 GHz if 2.4 GHz is available (2026-12-07; not yet tested on the device)

* Reason: in the S23 Ultra's 3-day log, two departures from 5 GHz (5 GHz at -86 dBm, still working) left the phone 20 min and 7 min without Wi-Fi, because the pair's 2.4 GHz was not within reach.
* New rule: when the leave wait completes, the decider looks up the best recent signal of the pair's 2.4 GHz in the scan (results up to 60 s old). If it did not appear, or appeared below the minimum (default -80 dBm, adjustable in Advanced), the app **stays on 5 GHz**, records once per episode `AUTO: 5 GHz a ... dBm (limite ...), mas o 2,4 GHz não apareceu na varredura (mínimo -80): ficando no 5 GHz` and keeps waiting: if 2.4 GHz appears later, it leaves right away. Returning to 5 GHz does not depend on this check. The decision to leave now also records the 2.4 GHz signal seen.
* JVM tests: 18 for the decider (7 new: 2.4 GHz absent, too weak, warning once per episode, immediate departure when 2.4 GHz appears, exactly at the minimum, custom minimum, return to 5 GHz without the check) and 9 for the encryption, all passing. The integration with the service and the screen only runs on the device.
* Known limit: the check depends on a recent scan. With the scan throttled by Android or with no fresh 2.4 GHz result, the app stays on 5 GHz until a result appears.

## Future ideas

Nothing in this section has been implemented. These are ideas that were discussed, with what is known and what remains to be decided. They were thought through for an eventual Play Store release, but the first two also apply to personal use.

### 1. AI to evaluate performance and suggest parameters

**Goal:** look at the app's behavior over the days (switches, drops, signal, reconnection time) and suggest threshold adjustments to the user, with an explanation. This is what was done by hand in the log analyses in this document: for example, noticing that returning to 5 GHz at -66 dBm fails and at -58 dBm works, or that two departures left the phone without Wi-Fi.

**Principles**
* Nothing is applied on its own: the user sees "before and after" and confirms.
* Every suggested value is validated and bounded before it goes in (see the ranges below), whether it comes from an app rule or from an AI.
* The current privacy promise is "the app has no internet permission". Any path that changes it is a separate decision.

#### Stage A: in-app analysis, no AI (implemented)

**Implementation status:** instead of recording new JSON events, the analyzer reads the plain-text log file itself (`analysis/LogParser.kt`, `Events.kt`, `Analyzer.kt`). Rules 1 to 5 below are implemented (6 was left out: the log does not record the link at each weak signal in enough quantity), and rule 3 does not separate by time of day or node, it only detects bursts of drops. A "Suggestions" card on the home screen (`ui/SuggestionsSection.kt`) only appears when there is something to show; Apply/Ignore/Undo; values limited to the `RuleLimits` ranges. Coverage: 26 JVM tests in `AnalyzerTest`. The screen part (Compose) was not compiled in the development environment: it needs testing in Android Studio and on the device.

Needs no new permission, works offline and can be tested on the JVM, including with the real logs of the three devices as examples (after being anonymized).

* **Structured events** written alongside the text log (one JSON line per event), for example:
  * `decision`: time, type (departure or return), 5 GHz signal, 2.4 GHz signal seen, link, how many seconds the screen had been on.
  * `connection`: time, band, node (local label, no address), signal, link, how many seconds until the internet was validated.
  * `drop`: time, band, node, signal, cause (app decision or spontaneous).
  * `service`: time and reason for the start (user, automatic restart by Android, after boot).
* **Analyzer rules**, all already observed in the logs:
  1. *Return that fails because of a weak signal:* if the returns attempted below a certain 5 GHz signal almost always fail, suggest raising the return threshold (observed: -66 dBm failed; -42 to -58 dBm worked).
  2. *Departure that leaves the phone without Wi-Fi:* if departures from 5 GHz were followed by a long time without Wi-Fi, suggest turning on or raising the 2.4 GHz minimum (the minimum rule already exists).
  3. *Bursts of drops by time of day and by node:* show "node X's 2.4 GHz drops between 9 pm and midnight" and suggest talking to the ISP (observed: 48 of 50 drops on the living room node's 2.4 GHz).
  4. *Internet going to mobile data without the Wi-Fi dropping:* remind to turn off Samsung's "Smart Wi-Fi".
  5. *Service ended several times:* remind to check the battery exemption.
  6. *5 GHz with a still-high link at a weak signal:* suggest a lower leave threshold, per device (observed: on the S23 Ultra, at -87 dBm the link was 175 Mbps; the -85 dBm threshold was adjusted by hand).
* **Screen:** a "Suggestions" card, each with the reason in one sentence, the "before → after" values and the Apply and Ignore buttons; the previous value is kept for undo.
* **Limit:** it only finds what it was programmed to look for. With few events per day, the statistics are simple and there is a risk of drawing conclusions from few samples, so each rule needs a minimum number of events.

#### Stage B: a report for the user to take to the AI they already use

It closes the loop with AI without changing the app's privacy and without cost to the developer: the app **generates the report**, the user **shares it through Android's share menu** with the AI app they already have (with their own account and plan), and **pastes back** an answer in a fixed format, which the app validates.

* **Report (plain text), summarized and anonymized**, with no passwords, network names or router addresses (the nodes become "node 1" and "node 2", mapped only on the device). Example of the format:

```
SMARTWIFI-REPORT v1
period: 7 days | android: 15
parameters: leave5=-75 return5=-65 leave_wait_s=6 return_wait_s=6 min24=-80 interval_s=60
time_per_state: 5GHz=56% 2.4GHz=38% no_wifi=5%
switches: total=12 departures=4 returns=8
returns_by_5GHz_signal: [-50,-41]=5/5 ok | [-60,-51]=4/4 ok | [-70,-61]=0/1 ok
departures: 4 | with more than 5 min without Wi-Fi afterwards: 2
connection_after_decision_s: median=5 p90=439 max=1220
spontaneous_drops: 28 | 2.4GHz_node1=16 2.4GHz_node2=4 5GHz_node1=5 5GHz_node2=3
drops_per_hour_2.4GHz: 21h=2 22h=8 23h=12
median_link_Mbps: 5GHz=648 2.4GHz=78
internet_to_mobile_without_drop: 1
service_endings: 1
```

* **Instruction the app places before the report:** it asks for an analysis in plain language, at most two parameters changed at a time, the reason and the risk of each one, and **a single final block in this format**:

```
SMARTWIFI-SUGGESTION v1
return5=-65
min24=-80
```

* **Validation when pasted back** (anything outside this is ignored or refused, and the user sees the "before → after" before confirming):

| Parameter | Accepted range |
|---|---|
| `leave5` (leave 5 GHz below) | -90 to -60 dBm |
| `return5` (return to 5 GHz from) | -75 to -50 dBm, and at least 5 dBm above `leave5` |
| `leave_wait_s`, `return_wait_s` | 0 to 60 s |
| `min24` (2.4 GHz minimum to leave) | -90 to -65 dBm |
| `interval_s` (between switches) | 30 to 600 s |

* **What the user needs to do:** share, wait for the answer, copy the block and paste it into the app. It works with any AI app that accepts shared text.
* **Privacy care:** even anonymized, times and usage patterns say something about the household's routine. The app should show the complete report before sharing and only share when the user taps the button.

### 2. Alternatives evaluated and left for later

| Alternative | Why it was left for later |
|---|---|
| **The app calls a cloud AI with the user's own API key** | It requires the internet permission and storing the key (the password encryption could be reused). An API key is a separate product, with its own billing: an AI chat subscription, in general, does not give access to it. Hard for the average user. |
| **The app calls a cloud AI through a server run by the developer** | Cost, maintenance and responsibility for users' data; the developer's key must never be inside the APK. It would only make sense if the app grew. |
| **A language model inside the phone** | Availability for third-party apps varies by device and manufacturer and was not verified; the S21 FE and S20 FE would probably be left out. |
| **The app as a "plug-in" of an AI chat** | Protocols exist for AI chats to use external tools, but no practical path is known for a regular Android app to become a chat's tool today. |
| **Signing in with the user's AI chat account** | No general mechanism is known in which a third-party app uses the quota of a chat subscription. To be confirmed with each provider. |

### 3. Play Store considerations (to be confirmed against the current policy)

* Sending data to an AI service must be declared in the data safety form and in the privacy policy, with explicit consent. As far as is known, apps with generative AI also have their own requirements (for example, a way to report inappropriate content). In Stage B the app sends nothing: the user is the one who shares.
* **The biggest obstacle for the store is not the AI, but the permissions the app already uses:** the location-type foreground service and, above all, the request for the battery optimization exemption, which the store restricts to a few types of app. It needs to be verified before any investment in publishing.
* It will also be necessary to have: a privacy policy, the API target required by the store on the date, and the review of the location use.

### 4. Other ideas not yet evaluated

* **Assisted per-device calibration:** different thresholds for each phone (the S23 Ultra tolerates 5 GHz at -85 dBm; the S26 had a 40 Mbps link at -82 dBm), learned from use.
* **A rule that considers 2.4 GHz stability:** avoid moving to it when it is dropping a lot (today it is only checked that it appears in the scan).
* **Pin the 2.4 GHz suggestion to a node (`setBssid`)** to avoid alternation between two nodes of similar signal (observed on the S26 between 17:20 and 17:48). A hypothesis; it may prevent the use of the other node.
* **Measure real quality** (latency, speed) instead of just signal and link. It would require the internet permission, which changes the privacy promise.
* **More than one network pair** (for example, home and work).
* **Stability card on the dashboard:** drops in the last 24 hours per band.

### 5. What to decide before starting

1. Is Stage A worth it on its own and can it start now? (Suggestion: yes.)
2. Is Stage B enough for the first version with AI, or is there real interest in calling an AI from inside the app?
3. Is keeping the promise "the app has no internet permission" important for the product?
4. Is there a real intention to publish on the Play Store, to the point of verifying the permission restrictions beforehand?

## Sources

* Wi-Fi suggestion API: https://developer.android.com/develop/connectivity/wifi/wifi-suggest
* Overview of the Wi-Fi infrastructure: https://developer.android.com/develop/connectivity/wifi/wifi-infrastructure
* Android 10 privacy changes: https://developer.android.com/about/versions/10/privacy/changes
* Wi-Fi scanning overview: https://developer.android.com/develop/connectivity/wifi/wifi-scan
* Excessive background scanning (Vitals): https://developer.android.com/topic/performance/vitals/bg-wifi
* Scan throttling (WiFiAnalyzer): https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/wiki/Android-Wi%E2%80%90Fi-scanning-throttling
* Google Play target API requirement: https://developer.android.com/google/play/requirements/target-sdk
