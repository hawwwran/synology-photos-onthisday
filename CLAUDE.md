# On This Day

Android app showing the photos a person took on today's date in every year their Synology
Photos library covers. A daily cut through the years. When today holds nothing, it shows the
nearest day that does.

Sibling project, different problem: `~/git/synology-photos-companion` archives albums from the
NAS and reads the Photos PostgreSQL database directly. **No code moves between the repos.** Its
research documents are worth reading; its access model cannot work from a phone. See
[decision 001](documents/decisions/001-web-api-is-the-only-source.md).

## Read these before you write code

1. `documents/decisions/index.md` - every decision in force. Start here every session.
2. `documents/plans/index.md` - what is built, what is next, and the dependency graph.
3. The plan file you are working on, in full.
4. `documents/plans/plan.md` - the product specification and the authority on requirements.
5. `documents/research/photos-web-api.md` - the endpoint specification, from a real run against
   Photos 1.9.1. Nothing about the API may be assumed beyond what it records.

## Safety rules that override convenience

Full list in `plan.md` §2. The ones easiest to break by accident:

- **Synology Photos is read-only.** No write, rename, delete, upload, share or settings call,
  and no call whose effect is unknown.
- **Only allowlisted `(api, method, version)` triples may be called.** A triple that is absent
  throws before the request is built. Not a blocklist: some Photos read methods use POST, so
  the verb cannot classify safety.
- **Never log a response body.** Album and sharing responses carry share passphrases and live
  `sharing_link` values, which let anyone view an album from the internet without signing in.
  Log the call name and the error code, nothing else.
- **Never store the password.** It exists in memory for one login call. Not on disk, not in a
  URL, not in a process argument. The session id and the two-factor device id are stored; the
  password is not.
- **HTTPS with a publicly trusted certificate only.** No cleartext exception, no custom
  `TrustManager`, no trust-all client behind a build flag.
- **An account change wipes everything first.** Day index, item rows, thumbnail cache, session.
  One household member must never see another's photos out of a stale cache.
- **A failed login is never retried automatically.** DSM auto-block bans the address and would
  lock the household out of its own NAS.

## Build and test

```bash
./gradlew testDebugUnitTest    # JVM unit tests; core/ logic is pure and lives here
./gradlew assembleDebug        # debug APK in app/build/outputs/apk/debug/
./gradlew assembleRelease      # needs the keystore below, as does `build`, which packages release too
```

`connectedDebugAndroidTest` **uninstalls the app when it finishes**, and the uninstall takes the
app's data with it: session, trusted-device id, index, caches (likes are safe on the NAS). Run it
with `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`, or expect to sign in again.

The Gradle daemon runs on JDK 21 via `org.gradle.java.home` in `gradle.properties`. The
machine default is Temurin 25, which this AGP line does not support. `local.properties` points
at `~/Android/Sdk` and is gitignored.

## Release signing

The keystore exists: `keystore.jks` at the repo root (gitignored), alias `onthisday`, generated
2026-09-03. Its passwords are `OTD_KEYSTORE_PASSWORD` / `OTD_KEY_ALIAS` / `OTD_KEY_PASSWORD` in
`~/.gradle/gradle.properties`. The keystore **and** those lines **must be backed up**: losing
either means installed copies can never be upgraded in place again. Debug builds co-sign with the
release key when the keystore is present, so `installDebug` upgrades a release install without
uninstalling. The release script builds in a fresh clone, which has no keystore, and passes the
checkout's as `-POTD_KEYSTORE_FILE`.

## Releasing

`.project-manager/release`, run from Project Manager
(`~/git/project-manager/docs/project-folder.md`), cuts a release. Project Manager picks the
version, drafts the notes and clones `origin/main` fresh, so **main must be pushed first**. The
"Android app" action then bumps `versionName`/`versionCode` in `app/build.gradle.kts`, commits
and tags `vX.Y.Z` in the clone (before the build, so that the APK records the release commit),
runs the unit tests, builds and signs the APK on this computer, and builds the channel's F-Droid
repo with the APK, which checks its package, version and certificate. Only then
does anything leave the machine: it publishes the APK in two places, a GitHub release, as
`OnThisDay-<ver>.apk`, where the in-app updater finds it, and the F-Droid repo of the hwnhub
channel. For the channel it runs `publish-apk.sh` from a fresh clone of hwnhub's pushed default
branch, so an edit in `~/git/hwnhub` counts only once it is pushed. Nothing is built on GitHub.
The "hwnhub channel" action publishes an existing release's APK to the channel again, for a
release whose channel push failed. The hwntools launcher that cut releases before
(`release-photos-onthisday.sh` in `hwntools-custom-packages`) is retired: it skips the tests,
the changelog and the channel.

- Each release's notes are committed with the bump as
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, which the F-Droid client shows
  as "what's new". The release body puts them under `## Changes`, and the install text for the
  GitHub page after them under `## Install`.
- The listing's texts and icon live in `fastlane/metadata/android/en-US/` (summary 80
  characters at most, description 4000). `images/icon.png` is rendered from the launcher icon's
  picture (see "Icon"): fdroid cannot take an icon out of a release APK whose launcher icon is XML.
- `CERT_SHA256` in the script is the release certificate's fingerprint. It changes only if the
  keystore is replaced.
- Removing a release in Project Manager deletes the GitHub release and the tag, not the
  channel's copy: the F-Droid repo serves the removed build until a newer one is published.
  The in-app updater compares version names only, so a phone that installed the removed build
  is never offered the same version released again. After a removal, release the next version.

## Device workflow

Test device: Vivo V2145, Android 15, same as strumbook. minSdk is 29 (decision 004, amended
2026-09-03): no storage permission, cleartext blocked by the platform. `adb install -r`. Screenshots with
`adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png` - the device has multiple
displays and `exec-out screencap` pollutes stdout with a warning.

## Talking to the NAS during development

`scripts/observe-photos-api.sh` is the only thing that touches the real NAS from this machine.
It asks for the base URL, the account, the password and a two-factor code, calls read endpoints
only, redacts every response before writing it, and logs out on exit. Its output directory is
gitignored and stays that way: see `documents/research/README.md` for why.

## Application id

`com.hawwwran.photosonthisday`. Namespace, application id, `.desktop`-equivalent identifiers,
everything. **Never the employer's namespace**: this is personal work.

## Icon

The launcher icon is a picture of four felt petals on coral felt, `fastlane/icon-source.png`
(1254 px, kept byte for byte as it was generated). The drawing is the earlier vector icon's. Each
petal tapers to a point at the centre and rounds off outward; pointed the other way it reads as
a spike rather than a flower. Up is white for the day being shown, left and right are warm
(rose, amber), and the down petal is turquoise, the one cool note. The felt colours are close to
`ui/theme/Palette.kt`, not equal, and the app keeps its own.

`scripts/render-launcher-icon.sh` renders everything taken from the picture, and its outputs are
committed: the adaptive icon's image layer as `mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground.webp`
(108 to 432 px), and the F-Droid listing icon. Its header records the crop geometry, measured on
this picture; a new picture needs it measured again. The flower's outer edge lands ~29dp from the
centre of the 108dp layer, off the mask edge, so nothing is clipped on round launchers. The
picture is too small for the whole layer, so the margin beyond it is mirrored felt, seen only
while a launcher moves the layer.

Under the image layer is a solid `#F7422E`, the felt's coral (`drawable/ic_launcher_background.xml`,
a filled rect, not the `@color` of the same name which the mipmap does not reference). The image
layer is opaque, so the background is never seen.

`drawable/ic_launcher_monochrome.xml`, the layer for themed icons, is still a vector: one petal
path rotated four times around (54, 54). Body radius 14 centred 20dp out puts the outer edge at
34dp; narrowing the body would split the silhouette because adjacent petals stop touching, so
the whole flower is instead shrunk by a single outer `scaleX/scaleY 0.85` group about (54, 54),
to ~29dp like the picture.

The F-Droid listing cannot read the adaptive icon out of a release APK, so it has its own:
`fastlane/metadata/android/en-US/images/icon.png`, the 72dp a launcher shows, at 512 px.

## Documents protocol

Same as the companion repo, deliberately.

- **Plans** are numbered per `plan.md` §12. Tick a box only when the work is done and verified.
  Never tick because code exists. Keep the `Progress:` header in step in the same commit.
  Append `> Blocked: <reason>` under anything unfinished rather than ticking it with a caveat.
- **Decisions** are numbered ADRs. Amend in place for a refinement, with a dated line under
  `## Amendments`. Supersede with a new record when the decision is reversed, and never edit a
  superseded record's reasoning to look right in hindsight.
- Cross-references between records use `[[0NN-slug]]`; links from plans use relative Markdown.

## Conventions

- **Commits:** Conventional Commits. Subject says what changed, body says why. No
  AI-attribution trailers.
- **Prose:** no emojis, no marketing adjectives, no filler under headings. State the fact and
  stop.
- **Comments:** for non-obvious *why*, tricky mechanics, and references that save a search. Not
  for restating the next line.
- **Errors:** the user sees what DSM actually returned, mapped to plain language; the log gets
  the call name and the error code.
