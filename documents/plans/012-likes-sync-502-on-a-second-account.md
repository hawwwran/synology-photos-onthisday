# 012 - The likes sync answers HTTP 502 on a second account

- **Status:** **Trigger found and the account syncs, 2026-09-06.** The call fails only when the
  likes file **does not exist**; with a file present it succeeds. The file was created by hand once
  and that account's likes now sync, survive a restart and read "V pořádku". What is left is the
  app's own first-run path, which cannot create a file it must download first.
- **Source:** owner report, a second household account (`julinka`) on v1.0.4.
- **Depends on:** 009 (its error texts are what made the evidence readable).
- **Blocks:** likes on every account but the owner's.
- **Decisions:** [004](../decisions/004-access-path-and-tls.md) (the nginx in the router's LXC that
  reverse-proxies DSM; a 502 comes from there), [008](../decisions/008-writing-likes-to-the-nas.md)
  (likes are one File Station file).
- **Progress:** 13 / 16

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

### The trigger, 2026-09-06

Everything above shares one property nobody had noticed: **every path tried on that account
pointed at a file that did not exist.** `/home/OnThisDay/likes.json`, `/home/Drive/likes.json`,
`/Homedog/likes.json`, none of them were there.

A `likes.json` holding `{"likes":[]}` was written into her home by hand over SSH. The very next app
start: `SYNO.FileStation.Download.download v2: ok`, then `SYNO.FileStation.Upload.upload v2: ok`.
Liking a photo wrote the key into the file on the NAS, and it survived a restart with a clean sync
both ways. Settings reads "V pořádku".

So the call fails only for a file that is not there, and succeeds for one that is. That is the
whole difference, and it explains why the owner's account never met it: his likes file has existed
since 2026-09-03.

**Two dead ends worth recording so nobody repeats them.** Sending the session in the `id` cookie
instead of `_sid` in the query changed nothing about the 502 (it is still worth having, for the
credential-in-logs reason, and it shipped). And File Station's web UI downloading the same file
proves nothing: the UI uses `/fbdownload/...?dlink=...&SynoToken=...`, a different route from
`entry.cgi`, which is why it worked throughout.

**It is the account, not the DSM.** Settled 2026-09-06 by pointing the owner's phone at
`/home/OtdProbe2`, a folder that had never existed, exactly as the second account had been pointed
at three folders of its own. His account answered `DSM error 408` and the upload then created the
folder and the file, which is what the 2026-09-03 run recorded and what decision 008's first-run
path was built on. The same condition kills the worker on the other account.

What separates the two is unproven with a sample of two, but the obvious candidate is that the
owner is in `administrators` and the second account is in `users` only.

**What is still not known:** why `synoscgi` exits instead of answering 408 for that account. It
writes nothing to `/var/log/messages` and leaves no core dump, so short of Synology's own source
there is no seeing it from here. The app no longer needs to know: it asks the NAS to create the
file only if absent and lets the NAS decide.

### The ACL deny, found and removed 2026-09-06

Signed into DSM as the account, File Station opened but refused to list `home`: *"Litujeme, ale
tomuto uživatelskému účtu nebyla přiřazena správná oprávnění pro tuto akci."* So the File Station
**application** permission was allowed all along, as the owner had checked; what was denied was the
**folder**.

`synoacltool` on the NAS found an explicit deny on the `homes` shared folder, carrying inherit
flags:

```
/volume1/homes            [0] user:julinka:deny:rwxpdDaARWcCo:fd--  (level:0)
/volume1/homes/julinka    [0] user:julinka:allow:rwxpdDaARWcCo:fd-- (level:0)
                          [1] user:julinka:deny:rwxpdDaARWcCo:fd--  (level:1)   inherited
```

The deny was on the parent, so it reached all seven home folders, her own among them, where it sat
against her own allow. No other account carried a deny anywhere. The owner's home is in Linux mode
with no ACL at all, which is exactly why his account never saw this.

The likely intent was to stop that account browsing other people's homes, which is the default
anyway: each user only ever sees their own `home`. The deny was both unnecessary and, with inherit
flags, self-defeating.

**Removed 2026-09-06** on the parent and applied down. Verified: no deny entries remain on `homes`,
on any of the seven home folders, or on any of the eleven top-level shares, and File Station in DSM
lists her home.

Two things this explains that nothing else did. Every path failed because File Station never
reached the path: it fails while working out what the account may see, and `/Homedog` died the same
way as `/home/OnThisDay`. And it failed instantly, because nothing was ever attempted.

### Where the 502 is actually made, 2026-09-06

DSM's own nginx log (`/var/log/nginx/error.log` on the NAS) carries one line per failure, ten of
them, every timestamp this plan records:

```
upstream prematurely closed connection while reading response header from upstream,
client: <the proxy>, request: "GET /webapi/entry.cgi?api=SYNO.FileStation.Download&...",
upstream: "scgi://unix:/run/synoscgi.sock:"
```

So the chain is: **`synoscgi` dies without writing a response header, DSM's own nginx turns that
into a 502, and the reverse proxy in the router relays it untouched.** The proxy never had anything
to do with it, which is why every probe through it behaved perfectly. The request does reach DSM;
DSM crashes on it.

This is the answer to "why a gateway error rather than an error code": there is no error code
because there is no response at all. A denied folder does not make File Station return 105 here, it
makes the worker exit.

**What it does not explain.** Three things were tried in turn and the 502 survived all of them:

| Tried, 2026-09-06 | Result |
| --- | --- |
| Removing the ACL deny | File Station's UI lists her home; the app still 502s |
| A fresh sign-in on the phone | Still 502 |
| A full DSM reboot | Still 502 |

So it is not stale in-memory state, not the session, and the ACL deny was at most part of it. The
deny was real and worth removing, but it is not the whole cause.

What still separates the two accounts: the owner is in `administrators`, this account is
`uid=1029, groups=users` only, and the owner's home is in Linux mode while every other home carries
a Synology ACL. And one split is unexplained: File Station's **UI** works for her, while the
**API** dies. Both go through `entry.cgi`, so the next test is whether a download from the UI, which
uses this same `SYNO.FileStation.Download`, also fails.

### The same session is healthy for Photos, 2026-09-06

One refresh on that phone, on that session, in the same app start as a 502: `Browse.Timeline.get`,
`Browse.Item.count` and 22 `Browse.Item.list` calls across both namespaces, **26 calls, all ok**.

So the session id is valid, DSM accepts it, and DSM serves every Photos endpoint to it. Only
`SYNO.FileStation.Download` fails, and it fails with a gateway error rather than any DSM error
code. That is the whole remaining question: **why does File Station, and only File Station, answer
a 502 for this account?**

## Hypotheses

**Closed 2026-09-06.** All three original ones were wrong, and so was the shape of the question:
the search was for something wrong with the proxy, the request or the account's File Station
*application* permission, and the answer was a **folder** ACL. What survives is the one lesson
worth carrying: DSM answers a denied folder on the File Station API with a **gateway error**, not
with an error code, so a 5xx on these calls can mean a permission problem after all. The app's
current 5xx text says the opposite in as many words, which is task 3's second box.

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

- [x] Read the nginx error log around that timestamp. **Done 2026-09-06**, and it turned out to be
      **DSM's own nginx**, not the router's, that generates the 502. See below. Decision 004 needs
      no amendment: nothing about the reverse proxy was ever wrong.
- [x] Check whether DSM saw the request at all. **Done 2026-09-06:** it did, and it crashed on it.
      Worth writing down: **the crash leaves no other trace.** `/var/log/messages` holds nothing at
      the failure's timestamp, and no core dump was written that day (`/proc/sys/kernel/core_pattern`
      sends them to `/volume1`, whose newest is from 2024). The nginx line is the only evidence
      there is, so any further diagnosis has to come from changing something and re-testing.

### 2b. The session id is in the NAS's logs

Found while reading the nginx log, unrelated to the 502 but not something to leave unwritten.

- Every failing request appears in `/var/log/nginx/error.log` **with the full query string, session
  id included**. Research U4 records that DSM reads the session from a cookie named `id`, "which
  keeps the session id out of the URL and therefore out of the reverse proxy's access log", and the
  Photos thumbnail and download paths use the cookie for exactly that reason. `FileStationClient`
  does not: both `download` and `upload` put `_sid` in the query.
- Consequence: the likes calls write a live session id into DSM's log on every error, and into the
  router proxy's access log on every call. Anyone who can read either has a usable session.

- [x] Send the session in the cookie for the File Station calls too, as the Photos paths already do,
      so no live session id reaches a log. **Done 2026-09-06:** File Station accepts the cookie on
      both calls, verified on the device. It did not affect the 502.
- [x] Sign that phone out once the sync works, so the id now in the logs stops being live.
      **Overtaken 2026-09-06:** the NAS was rebooted during the investigation, which invalidated
      every session, so the ids in those log lines are already dead.

### 3. What the app does about it

- [x] A 5xx is not a permission problem, and the text said it was. Corrected 2026-09-04:
      500-599 now says the proxy or NAS did not answer and to retry, and names the proxy as the
      place to look; 401 and 403 name the File Station permission; other statuses keep the
      folder-and-permission wording. `DsmErrorTextTest` covers all three.
- [x] Say which call failed. **Done 2026-09-06:** the texts now read "čtení" or "ukládání souboru
      s lajky" from the call's method. The same commit corrected the 5xx wording, which claimed a
      5xx is between the proxy and the NAS and never a permission; DSM's nginx log says the request
      reaches DSM and DSM's worker dies, so the text now says the response never came and names the
      account's folder rights first. `DsmErrorTextTest` covers both.
- [ ] If the evidence says transient: one bounded retry for the likes sync only. The upload is an
      idempotent overwrite and the download is a read, so a second attempt is safe. Never for the
      login (plan.md §2, DSM auto-block). Unit test with `MockWebServer`: 502 then 200 succeeds,
      two 502s fail with the same text as today.

### 4. Verify

- [x] That account's likes sync succeeds: `likes.json` is in its home folder, a like survives an
      app restart, and Settings reads "V pořádku". **Verified on the device 2026-09-06**, all three.
- [x] The owner's account is unaffected (it syncs today; a retry must not change that).
      **Verified on his device 2026-09-06**, after the cookie change and the create-if-absent
      change: download and upload both ok, Settings reads "V pořádku". Pointed at
      `/home/OtdProbe2`, a folder that had never existed, his account answered **DSM error 408** and
      the upload created folder and file, so the missing-file crash is the other account's and not
      this DSM's. The probe folder was removed and his setting put back.

### 5. The first run of a new account cannot create the file

The defect this uncovered, and the only part still in the app's hands. The sync downloads before it
uploads, so an account whose likes file does not exist cannot make one: the download fails and the
upload that would have created it never runs. Decision 008's first-run path depended on the
download answering 408 or 404, which this DSM does not do for that account.

- [x] Decide the fix with the owner. **Done 2026-09-06**, and built: on a 5xx from the **download**
      the sync asks the NAS to write the file with **`overwrite=false`**. The NAS knows whether the
      file is there and the app does not, so the app stops guessing. Created means a genuine first
      run; refused with 1805 means a file exists, the 5xx was something else, and nothing has been
      overwritten, which keeps decision 008's rule intact and is why this is not a plain retry.
      An unreadable file arrives as the same `Malformed` type with no status and never takes this
      path. **Verified on the device:** the file and folder were deleted from that account's home,
      and the next app start logged `download: HTTP 502` then `upload: ok`, recreating both with
      byte-identical content.
      > Blocked: only the *creating* half is verified against the real NAS. Producing the other half
      > needs a 5xx download while the file exists, and on this account the download 5xxs only when
      > the file is absent, so the combination cannot be staged here. That DSM answers `overwrite=false`
      > with 1805 rather than overwriting is documented behaviour, covered by unit tests, and
      > unverified against this NAS. If DSM ever overwrote instead, a genuine transient 5xx while a
      > remote file existed would cost another device's likes.
- [ ] Whatever is chosen, the text for the case must name it: today the screen tells the user to
      check folder rights, and the folder rights are fine. Less urgent now that the case resolves
      itself, but a refused create still shows the old 5xx wording.

## Acceptance criteria

- [x] The cause of the 502 is written down, in the proxy's or DSM's own words, not inferred.
      DSM's nginx: `upstream prematurely closed connection while reading response header`, against
      `scgi://unix:/run/synoscgi.sock`. The trigger is a file that does not exist, established by
      making one exist. Why `synoscgi` exits rather than answering 404 stays unknown and unknowable
      from here; that is recorded rather than guessed at.
- [x] The second account either syncs, or this plan records exactly what has to change on the NAS
      and why the app cannot do it. **It syncs.** What had to change: the likes file created once by
      hand.
- [ ] Whatever the cause turns out to be, the text the user reads names it correctly. The 5xx text
      no longer denies that a permission could be involved, but it still cannot say "the file is not
      there yet", because the app cannot tell that case from a real gateway failure. Task 5 decides.

## On completion

1. Tick as verified, keep `Progress:` in step in the same commit.
2. Update `index.md`.
3. If the proxy or DSM configuration changed, amend decision 004; if a File Station shape was
   learned, add it to `documents/research/photos-web-api.md`.
