# Our Screen · notes for AI agents and other helpers

Read this before changing anything here. Add to it whenever you change the code. Keep the newest change at the bottom.

## What this is

Our Screen is a home screen for a Fire TV Stick with a phone remote. This repository is the public copy, given away at [unfunded.ai/our-screen](https://unfunded.ai/our-screen/). The README is written for the people who install it.

- `server/worker.js` · the whole server, one Cloudflare Worker: the TV pages (`/tv`), the phone pages (`/m`), the film data and the link between phone and stick. Styles are in `server/tv.css` and `server/phone.css`.
- `firestick/` · the small Android app for the stick (Java), built with `build.ps1`.
- Film data comes from TMDB only. Where a title streams comes from TMDB's watch-provider data.

## Rules

- This repository is public. Never put personal details in it: no names of people or households, no home or network details, no private addresses, no account or database ids, no keys or tokens, no lists of what anybody watches or owns. Code comments stay neutral ("a user asked").
- Change by pull request. Never push straight to `main`. The owner merges.
- Stay inside what was asked. No redesign, no new features on the side. Never move, remove or redraw the logo.
- Everything goes on the TV and on the phone, unless the request names one of them.
- No em dashes or en dashes anywhere. Use a comma, a full stop or a middot.

## Checks before you open a pull request

- `node --check server/worker.js` must pass.
- The scripts that run in the browser sit inside template strings in `worker.js`. Text you add there must contain no backslash, no backtick and no dollar sign followed by an opening brace. One of those breaks the script on every page.
- Never put code on the same line after a `//` comment.
- Load `/tv` and check that `typeof window.__cur === 'function'`. Look at TV pages at 1920 x 1080 and phone pages at 393 wide.
- One page may make about 50 outside lookups on Cloudflare's free plan. Heavy work belongs in a request of its own (see `/api/herowarm`).

## Changes

### 18 Dec 2026 · suggestions, superhero switch, top spots, row scrolling, hold menu, remote pad

All in `server/worker.js`. No new app for the stick is needed.

- **Hearts count most in suggestions.** In `taste()`: your own hearts weigh 8, hearts given on the TV 6 (and every heart 6 when the TV asks), another person's 2, and a heart younger than 14 days counts one and a half times. Purchases weigh 3 (was 4). A suggestion that only one title points to is multiplied by 0.6 (was 0.35).
- **"Not interested" teaches the rows.** `nopeVeto()`: a title that TMDB lists as similar to two or more turned-down titles is left out, unless two or more of the household's own titles (hearts, Queue, purchases) point to it. Their own titles are never left out. On a phone only that person's no's count (plus the TV's and "Remove forever"); on the TV everybody's. Used in the "For you" rows, the Home top spot, "New on your services", "Popular on your services", the Movies and Shows rows and their "See all" pages. Search is not touched. It works from the look-alike lists already kept in D1 (`recs`), so it costs no extra TMDB lookups.
- **The Marvel switch is now a superhero switch.** Same switch, same setting (`nomarvel`), off by default. When on, TMDB discover gets `without_companies` for the Marvel and DC companies and `without_keywords` for the superhero keywords (`HERO_CO_M`, `HERO_CO_T`, `HERO_KW`). The stored list of blocked titles (KV `marvel:ids`, now version 2) is built from the same companies and keywords by `heroBuild()` in a request of its own, `/api/herowarm`, which a hidden image on Home asks for when the list is missing or older than 7 days. It is never built inside a page. The wording in Settings and in the README says "superhero" now.
- **Top spots take turns.** Home: the best 24 new films (was 8), a new one every 20 minutes (was 2 hours), never a title marked as watched. Movies and Shows: the top spot goes through the 16 most popular titles not seen, queued or hidden, every 20 minutes (it was always number 1).
- **Rows take turns.** On Movies and Shows, rows after the first two ask TMDB for page 1, 2 or 3, a different one every 12 hours. A page with fewer than 8 titles falls back to page 1, at most 20 times a page, to stay inside the lookup limit.
- **Hold menu: "Remove from Queue"** on any queued title, in the TV sheet and the phone bubble (`window.__unq`, action `our` with `on: false`).
- **Phone remote pad.** A tap counts as OK only when the finger moved 12 px or less and lifted within 400 ms (was any touch under 600 ms that did not become a swipe). HOLD needs 20 px or less. Swiping is unchanged (45 px a step).
- **TV rows scroll like the big streaming apps.** In `set(e)`: the highlighted poster stays at the left while the row slides under it, also in pop-up rows, and the highlighted row always sits at the same height (its heading 96 px from the top). Grids and Search keep the old rule. Near the end of a page a row can sit lower, because the page cannot scroll further.
- **The two YouTube rows are off Home.** The helpers `ytList`, `ytTile` and `ytNext` are still in the file, unused for now.

Checked on a local copy with stand-in film data: every page loads, the row and top-spot rules above, the switch, the hold menu on TV (held OK) and phone, and the pad with real touch events. Not yet checked on a real Fire TV Stick or a real phone.

### 25 Dec 2026 · Fire Stick app 0.36: the stick finds the LG TV on its own network

In `firestick/src/land/boing/ourscreen/RemoteService.java` and `firestick/AndroidManifest.xml`. The stick needs the new app (build and install again). Nothing changed in `server/`.

- **Why.** A user's LG TV got a new address after a power cut and did not answer the stick's question on the network (SSDP). `findTv()` then only looked through the network of the old address, so with no old address, or an old address on another network, the TV was never found: volume, Power, Fresh start and the arrows inside other apps stayed dead until the address was set by hand.
- **`findTv()`** now looks through the stick's own network first (`sweep(myAddress())`), then through the old address's network when that is a different one (`sameNet()`). The wait between two searches is 3 minutes (was 10).
- **`sweep()`** accepts every home network range: 192.168.x.x, 10.x.x.x and 172.16 to 172.31 (it was 192.168.x.x only). It still looks through the last 254 addresses only, and still only a TV that accepts the stored key counts.
- **`myAddress()`** reads the stick's Wi-Fi address. That needs the permission `ACCESS_WIFI_STATE`, added to the manifest (no question on the TV). A stick on a network cable has no Wi-Fi address, so for it only the old address's network is looked through, as before.
- **README**, under Questions: what to do when volume and Power stop working on the phone, and when a film keeps stopping to load.

Checked on one real Fire TV Stick 4K Max and LG TV, both on a 192.168.x.x network: after the install the stick logged the TV's new address by itself, and volume, mute, arrows inside another app, Back, Home and Fresh start worked from the phone. The app builds. Not checked on a real network: the 10.x.x.x and 172.16 ranges, and a first search with no address stored at all.

### 25 Dec 2026 · Back from an actor's or director's page returns to the title

In `server/worker.js` only. No new app for the stick is needed.

- **Why.** A user opened a film's details (the pop-up), tapped an actor to read the bio, and pressed Back. Back landed on the list page and the pop-up was gone. The TV had the same fault, and one more Back there left the page.
- **What happens now.** When someone leaves a title pop-up for a person's page (any link with `/person/` in it), the pop-up is kept for that step of the browser history: its content, how far it was scrolled, the pop-ups under it, and on the TV the poster it was opened from. It is kept in `sessionStorage` (`os_pkr:<id>`, at most four, listed in `os_pkr_ix`) and the history step is marked with `history.replaceState({pkr:id},'')`. On the way back `restore()` puts the pop-up up again through `pkBack()`, exactly as it was. On the TV the highlight returns to the actor that was pressed, and one more Back closes the pop-up and lands on the poster. It works several steps deep.
- **The mark is cleared at once**, so a later reload does not bring the pop-up back by mistake.
- **Home-screen app on the phone.** The two rules that send a reopened app to Home (`visibilitychange` and `pageshow`) do nothing while the history step carries the mark.
- The block sits in the first browser script, right after the line that opens a title from `?open=`. Search for `os_pkr_ix`.

Checked on a local copy with stand-in film data, old version next to new: phone 393 wide with touch (title, actor, Back; a pop-up inside a pop-up; two steps deep; reload) and TV 1920 x 1080 with real arrow keys, OK and Back. The same change runs on one real household's server. Not yet checked on a real phone or a real Fire TV Stick with this public copy.
