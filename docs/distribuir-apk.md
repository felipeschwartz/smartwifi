# How to build and distribute the APK (for whoever maintains the app)

For family members to install the app without the Play Store. The names of the Android Studio menus change a little between versions.

## Building the signed APK

1. In Android Studio, open the project at the latest version of the code (`git pull` on `main`).
2. Menu **Build > Generate Signed App Bundle / APK...** and choose **APK**.
3. The first time, click **Create new...** to create the signing key (a `.jks` file):
   - keep the file and both passwords (the keystore's and the key's) in a safe place, **outside the repository and outside an unprotected synchronized OneDrive**;
   - **make a backup copy.** If you lose this key, nobody can update the app in place: everyone has to uninstall and install again. The same key must be used for every version.
4. Choose the **release** type and finish. The file comes out at `app/release/app-release.apk`.
5. **Never** put the `.jks` file or the passwords in Git.

## Building from the command line (optional)

If you don't want to repeat the wizard for every version, the project already reads the key from a local file:

1. Create the key once (in Android Studio, step 3 above, or with `keytool`) and keep the `.jks` **outside the repository**.
2. Copy `keystore.properties.example` to `keystore.properties` (in the project root) and fill in the path of the `.jks`, the alias and both passwords. The `keystore.properties` file is already ignored by Git: **never** commit it.
3. Run `./gradlew assembleRelease`. The signed APK comes out at `app/build/outputs/apk/release/app-release.apk`.

Without `keystore.properties`, the same command produces an **unsigned** APK, which Android will not install. Android Studio's "Generate Signed..." wizard keeps working as before.

## Debug or release?

Use the **release** build for the family: it was installed and tested with the full flow on a real device (see below). The **debug** build is a little larger and "debuggable" (someone with access to the phone over a cable with USB debugging on can read the app's data, although the network passwords are encrypted with a key that never leaves the device). If you do use a debug APK, generated through the "Generate Signed..." wizard with the `debug` variant, it comes out at `app/debug/app-debug.apk` signed with your key, and a future release signed with the same key installs over it. If it is generated through **Build > Build APK(s)**, the signature is the automatic debug key, and switching to your key later requires uninstalling first.

## Before sending it to the family

- The **release** build has the R8 optimization **turned off**: with it on, the app closed on opening (`IllegalAccessError` in `kotlin.collections`, during the `androidx.startup` initialization). This build was installed and tested with the full flow (permissions, networks, final settings, band switch) on one device. **Repeat that short test on every new version** before distributing. If something breaks only on the release, grab the Logcat message (`adb logcat -d | grep -i -E "smartwifi|AndroidRuntime|FATAL"`).
- The first signed APK does not update over an installation made by Android Studio (the debug key is different): on your own phone, uninstall first.
- The network passwords are stored encrypted (Android Keystore key) and excluded from backup. Anyone who already had an old version installed gets the passwords migrated automatically on first launch.

## Sending it to the family

- The easiest way: publish the APK as a [GitHub release](https://github.com/felipeschwartz/smartwifi/releases) (tag `v<versionName>`, attach a copy named `SmartWifi-<versionName>.apk`) and send the family the link to the latest release.
- Send the `.apk` by WhatsApp, Google Drive or email, together with the installation guide (`docs/guia-familia.md`, or its text, or the PDF `docs/Guia de Instalação.pdf`).
- With every new version, send the new `.apk`. There is no automatic update: each person installs over the previous one (the signature must be the same).
- Increase the `versionCode` (and, if you like, the `versionName`) in `app/build.gradle.kts` for every distributed version; Android does not accept installing over a version with a `versionCode` lower than or equal to the installed one.
- You may rename a copy of the APK (for example, `SmartWifi-1.2.apk`); the file name has no effect on the installation. Keep the `.apk` extension.

## Alternatives

- **Internal testing on the Play Store:** automatic updates and an invitation by email; it requires a Google developer account (one-time fee) and a review of the permissions the app uses. Not evaluated in detail.
- **Firebase App Distribution:** an invitation by email and updates through a Google app; it is one more service to set up.
