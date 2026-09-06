# 012 - The likes sync answers HTTP 502 on a second account

- **Status:** Task 1 done 2026-09-06 on the second phone, and the cause is cornered: **File Station
  fails for this account on every path, while every Photos endpoint works for the same session in
  the same app start.** Not the proxy, not the request shape, not the path, not a missing folder.
  Task 2 remains: DSM's own logs need root and will say why File Station answers a gateway error
  instead of an error code.
- **Source:** owner report, a second household account (`julinka`) on v1.0.4.
- **Depends on:** 009 (its error texts are what made the evidence readable).
- **Blocks:** likes on every account but the owner's.
- **Decisions:** [004](../decisions/004-access-path-and-tls.md) (the nginx in the router's LXC that
  reverse-proxies DSM; a 502 comes from there), [008](../decisions/008-writing-likes-to-the-nas.md)
  (likes are one File Station file).
- **Progress:** 3 / 9

## Goal

Likes sync for every household account, not just the owner's. Failing that, the app says what is
wrong in words that point at the real cause.

## What is known

- Settings on the second account's phone (v1.0.4, account `julinka`, likes folder the default
  `/home/OnThisDay`) reads: *"Nepodařilo se: NAS odmítl soubor s lajky (HTTP 502)."*
- 502 is not a DSM error code. It is an HTTP status the app read off the response, raised as
  `ApiFailure.Malformed` with `MalformedDetail.http(502)` by `FileStationClient` when the response
  is not 2xx. Both the download and the upload can raise it, and the message does not yet say
  which.
- The same NAS, the same proxy, the same app version and the same default folder sync fine on the
  owner's account, and a first run into a folder that had never existed works: the download answers
  DSM 408 and the upload creates the folder and the file (research, "File Station" section).
- Three DSM prerequisites were checked by the owner for that account and are in place: user home
  service on, File Station allowed, full rights on the home folder.
- The app does not retry. `AppGraph.http` sets `retryOnConnectionFailure(false)` and nothing above
  it retries, so a single 502 fails the whole sync; the notice then shows once per app start.

### Added 2026-09-06, from the second phone (motorola edge 50 fusion, Android 16, `julinka`)

- The failing call is `SYNO.FileStation.Download.download v2`, never the upload. The upload is not
  reached at all: the sync aborts on the download, so nothing has ever been written to that home
  folder and the file may still not exist.
- It fails on every attempt. Four app starts in one minute, four 502s, no successes.
- Each failure lands **1.0 to 1.7 seconds after app start**. That is the whole distance from cold
  start to failed call, so the request itself is faster still. An `upstream timed out` would take
  the proxy's read timeout, tens of seconds, so **the timeout candidate in hypothesis 1 is out**.
  What remains there is an instant refusal: a header the proxy cannot buffer, or DSM resetting or
  closing the connection.
- The owner's phone completed the same call against the same NAS through the same proxy twenty
  minutes earlier (download then upload, both ok). The proxy is not broken for this request shape
  in general; the difference is the account.
- Both phones were on mobile data, so both went through the proxy from outside the LAN. The access
  path is not the difference either.
- The corrected 5xx text from task 3 was read on the device and is right: it names the proxy and
  does not blame permissions.

### Probes, 2026-09-06, with an invalid session id and no credentials

The same download URL, `path=/home/OnThisDay/likes.json`, `_sid=bogus`, sent three ways:

| Path | Result |
| --- | --- |
| Straight to DSM on the LAN (`192.168.32.13:5001`) | HTTP 200, `{"error":{"code":119},"success":false}`, 12 ms |
| Through the proxy, from the second phone on mobile data | HTTP 200, same envelope, 1.1 s, `Server: nginx/1.22.1` |
| `SYNO.API.Info` through the proxy, a 101 KB body | HTTP 200, whole body delivered |

What this settles: the proxy passes this URL and this response shape, and a response body two
orders of magnitude larger than a likes file goes through it intact. So a URL-length or
general-body limit is not the cause, and the request shape does not break DSM.

What it does not settle: DSM rejects an invalid session at code 119 **before** it looks at the
path or reads a file, so none of this exercises the authenticated File Station read. The 502 has
to come from what DSM does once it actually performs that read as `julinka`, which puts
**hypothesis 2 ahead of hypothesis 1**.

### On the NAS over SSH, 2026-09-06

- `homes/julinka` **exists**, modified the evening she first used the app. So the home directory
  having never been created is not the cause.
- It holds `Drive` and `Photos` and **no `OnThisDay` folder**, which is consistent: the download
  fails, so the upload never runs and has never created anything.
- The owner's `/volume1/homes/hawwwran/OnThisDay/likes.json` is there, 10,672 bytes, rewritten the
  same afternoon by a sync from his phone.

### The path does not matter, 2026-09-06

The likes folder on the second phone was pointed at three different places, each one saved and the
app restarted:

| Folder | Exists on the NAS | Result |
| --- | --- | --- |
| `/home/OnThisDay` | no | HTTP 502 |
| `/home/Drive` | yes, in her home | HTTP 502 |
| `/Homedog` | yes, a shared folder outside `/home` | HTTP 502 |

Nothing was written to the NAS by any of it: the download fails first, so the upload is never
reached. The setting was put back to `/home/OnThisDay` afterwards.

**A missing folder is not the trigger, `/home` resolution is not the trigger, and the path is not
the trigger.**

### The same session is healthy for Photos, 2026-09-06

One refresh on that phone, on that session, in the same app start as a 502: `Browse.Timeline.get`,
`Browse.Item.count` and 22 `Browse.Item.list` calls across both namespaces, **26 calls, all ok**.

So the session id is valid, DSM accepts it, and DSM serves every Photos endpoint to it. Only
`SYNO.FileStation.Download` fails, and it fails with a gateway error rather than any DSM error
code. That is the whole remaining question: **why does File Station, and only File Station, answer
a 502 for this account?**

## Hypotheses

Rewritten 2026-09-06 after the probes above. The three original ones are all dead: the proxy passes
the shape and a 101 KB body (1), DSM answers 5xx only for File Station and not for Photos on the
same session (2, in its original "the account is broken" form), and it fails every single time (3).

1. **File Station is not available to this account, and DSM's failure mode for that is a gateway
   error rather than an error code.** The research doc says a disallowed File Station answers 105,
   but that was observed on an account that *has* File Station. An account denied the application,
   or a package whose worker will not start for that user, can leave DSM's own nginx with no
   backend to talk to, which is a 502 that the router's proxy then relays untouched. The owner
   checked this setting once; the evidence now says check it again, and check what DSM logs when it
   is denied.
2. **Something account-specific inside File Station itself**, such as its per-user state or index,
   failing before any path is parsed. Fits "every path, instantly", and would show as a crashing
   worker in DSM's logs.

## Tasks

### 1. Which call, and does it persist

- [x] On that phone: `adb logcat -c && adb logcat -s PhotosApi`, then open the app. Record the
      failing line, which names the call (`SYNO.FileStation.Download.download v2` or
      `.Upload.upload v2`) and the detail. Write it into this plan. **Done 2026-09-06:**
      `SYNO.FileStation.Download.download v2: HTTP 502`, four times out of four.
- [x] Force two or three more syncs (pull to refresh, or like and unlike one photo) and record
      whether the 502 comes every time or now and then. This separates hypothesis 3 from 1 and 2.
      **Done 2026-09-06:** every time, and always within a second. **Hypothesis 3 is dead.**

### 2. What the proxy and DSM say

- [ ] Read the nginx error log in the router's LXC around that timestamp. Its reason string
      (`upstream sent too big header`, `recv() failed`, `upstream timed out`) decides the fix.
      Record it here; if the proxy configuration changes, amend decision 004.
- [ ] Check DSM's Log Center and the File Station log for the same minute, signed in as that
      account. Record whether DSM saw the request at all.

### 3. What the app does about it

- [x] A 5xx is not a permission problem, and the text said it was. Corrected 2026-09-04:
      500-599 now says the proxy or NAS did not answer and to retry, and names the proxy as the
      place to look; 401 and 403 name the File Station permission; other statuses keep the
      folder-and-permission wording. `DsmErrorTextTest` covers all three.
- [ ] Say which call failed. The likes texts read as one thing ("soubor s lajky") whether the
      download or the upload raised them, which costs a diagnostic step; carry the call's method
      into the text, or split the two texts.
- [ ] If the evidence says transient: one bounded retry for the likes sync only. The upload is an
      idempotent overwrite and the download is a read, so a second attempt is safe. Never for the
      login (plan.md §2, DSM auto-block). Unit test with `MockWebServer`: 502 then 200 succeeds,
      two 502s fail with the same text as today.

### 4. Verify

- [ ] That account's likes sync succeeds: `likes.json` is in its home folder, a like survives an
      app restart, and Settings reads "V pořádku".
- [ ] The owner's account is unaffected (it syncs today; a retry must not change that).

## Acceptance criteria

- [ ] The cause of the 502 is written down, in the proxy's or DSM's own words, not inferred.
- [ ] The second account either syncs, or this plan records exactly what has to change on the NAS
      and why the app cannot do it.
- [ ] Whatever the cause turns out to be, the text the user reads names it correctly.

## On completion

1. Tick as verified, keep `Progress:` in step in the same commit.
2. Update `index.md`.
3. If the proxy or DSM configuration changed, amend decision 004; if a File Station shape was
   learned, add it to `documents/research/photos-web-api.md`.
