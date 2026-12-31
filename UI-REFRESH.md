# Partner Finder — UI refresh & backend alignment

This pass improves usability, visibility and features, and aligns the app with the
**updated backend** (`toncus-start/partner-finder-backend`, PR #1 “advanced search
filters: age range + interests with facet endpoints”).

---

## 1. Backend alignment (the important part)

| Backend capability | Before | Now |
|---|---|---|
| `minAge` / `maxAge` search params | not sent | **Age-range slider** in the filters card → sends both params |
| `interests` search param | not sent | **Multi-select interest chips** → sends comma-separated tags |
| `GET /api/partners/ages` | unused | bounds the age slider to the real min/max in the directory |
| `GET /api/partners/interests` | unused | builds the interest chip row |
| `PartnerDTO.age` | not parsed | shown on the card (`Private No: 7849 · 32 yrs`) and as a detail row |
| `PartnerDTO.interests` | not parsed | shown as a detail row (`Interests: Music, Travel`) |
| `POST /api/auth/logout` | unused | logout now revokes the token server-side |
| `DELETE /api/history/{id}` | unused | per-row delete in History, with **Undo** |
| Optional filters (browse with empty query) | required text | the app browses the whole directory on launch, and filters alone are enough to search |

`ApiService.searchPartners(...)` now matches the backend signature exactly:

```
name, mode, searchBy, gender, country, state, minAge, maxAge, interests, page, size
```

All filters AND-combine, matching `PartnerRepository#buildQuery`. Interests are an
OR-group on the server, which the UI states explicitly (“Pick one or more · partners
matching any interest”).

---

## 2. UI / usability improvements

**Search screen**
- Pill search field with a built-in clear (✕) button, IME “Search” action, and a hint
  that changes with *Search by* (“Search by name” / “Search by email” / “Enter Private No”).
- Keyboard now collapses after a search so results are immediately visible.
- Filters toggle shows how many filters are active (`Filters · 3`), and the results
  header carries a one-tap **Clear filters** action.
- New filters card, grouped into labelled sections: *Search options*, *Location*,
  *Age range* (range slider with live “19 – 48 yrs” label), *Interests* (scrollable chips).
- Country/state dropdowns gained clear (✕) end icons.
- Results header states exactly what you're looking at:
  `All partners · 48 results`, `7 results for “ani”`, `12 results` when filtering.
- Pagination footer: a spinner while the next page loads, then
  `End of results · 48 total` — previously there was no signal that the list had ended.
- Empty and error states now carry an illustration, a specific message, a hint and a
  **Retry** button (errors used to be a toast over a blank screen).
- Filters (including age and interests), the panel state and the query survive rotation.
- Pull-to-refresh, debounced typing search, stale-response guarding, favourites and
  active-user subtitle all preserved.

**Partner cards**
- Header: avatar, name, `Private No · age`, gender badge, star and chevron — less
  crowded than the previous three-icon row.
- Details: location, email (tap to copy, with a copy icon), **age**, **interests**,
  next billing (now formatted nicely), UID and a **Copy Private No** action.
- Star toggles announce state via content descriptions.

**History**
- Meta line shows search field label, mode, result count **and relative time**
  (`2 hr ago`, `3 days ago`), plus a live count subtitle in the app bar.
- Per-row delete with **Undo**, and “Clear all history” now asks for confirmation.

**Favourites**
- Saved count in the subtitle, friendlier empty state explaining how to add favourites,
  and consistent 401 handling.

**Login**
- Inline error banner (instead of toast-only) for bad credentials/network, keyboard
  “Done” submits, fields disable while signing in, and the active-user pill is
  properly positioned under the subtitle (it previously floated unconstrained).

**Theming / a11y**
- All new surfaces use Material 3 role colours, so light/dark and the existing tonal
  palette work unchanged; new strings (no hard-coded copy), content descriptions on
  icon-only buttons, 44–48 dp touch targets.

---

## 3. New files

```
app/src/main/java/com/partnerfinder/app/utils/FormatUtils.java      // dates, relative time, interest tags
app/src/main/java/com/partnerfinder/app/utils/AuthHelper.java       // logout + token revoke + redirect
app/src/main/java/com/partnerfinder/app/widget/MaxHeightNestedScrollView.java  // bounds the filter card
app/src/main/res/layout/item_footer.xml                             // pagination footer
app/src/main/res/layout/item_interest_chip.xml                      // interest filter chip
app/src/main/res/drawable/ic_cake.xml, ic_interests.xml, ic_close.xml, ic_info.xml
app/src/main/res/values/arrays.xml                                  // initial slider values
```

---

## 4. Verifying the build

The changes were written and reviewed statically in this environment (it has no JDK or
Android SDK installed, and the live backend host is unreachable from here). On a machine
with the toolchain:

```bash
./gradlew :app:assembleDebug     # compile
./gradlew :app:lintDebug         # lint
```

Every resource reference (`R.id.*`, `@string/*`, `@style/*`, `@drawable/*`, `@dimen/*`,
`@array/*`) used by the new code resolves, all layouts are well-formed XML, and all Java
sources parse.

---

## 5. Note about the backend login

The backend's `README.md` says the in-memory user is `admin` / `admin123`, but
`SecurityConfig` actually registers `{noop}123456` (the `admin123` line is in a comment).
The app does not hardcode credentials, so if signing in fails with a correct-looking
password, check the backend's `SecurityConfig`.

---

## 6. Follow-up pass — long names, clipped chips, professional filters, responsive layout

**Long names / unreadable cards (your screenshot)**
- The card header now holds only two trailing actions (star, expand). The gender
  pill moved out of the header, so the text column is ~165 dp instead of ~120 dp
  on a 360 dp phone — that was the real cause of `Ramya Krish…`.
- The name may take **two lines** before it ellipsises (`maxLines="2"`), so
  "Ramya Krishnan Subramanian" is shown in full.
- The meta line is `singleLine` + ellipsised, so `Private No: 7889` can never wrap
  onto a second line again.
- Gender is now communicated by the **avatar tint** (blue / pink / grey, with
  matching icon colour, tuned separately for dark mode) plus a spelled-out
  `Gender: …` row inside the details. Nothing in the header competes with the name.
- Long-press anywhere on a card copies the private number (the copy icon used to
  take header space; it still exists in the details as *Copy Private No*).

**Filter arrangement**
- The gender chips no longer share a row with the Filters button — that is what
  clipped the last chip (`U…`) in your screenshot. They now get their own
  full-width row, are outlined, wrap instead of scrolling, and are centred.
- A dedicated **filter bar** replaces the old crowded row:
  `[Filters · n]  [Clear]  ………  12 results` — filters, reset and the result count
  in one predictable place.
- The filters card is a sectioned sheet with leading icons and hairline dividers:
  *Age range* (slider + live value) · *Interests* (wrapping chips) ·
  *Location* (country + state) · *Search options* (field + mode), and a sticky
  action bar with **Reset** and **Show results**.
- Filters still apply live (debounced), and "Show results" closes the sheet and
  jumps the list back to the top.

**Responsive**
- Result grids use a responsive column count: 1 column on phones, **2 columns on
  tablets** (`values-sw600dp`), via `GridLayoutManager` + a `SpanSizeLookup`
  (the pagination footer spans the full row; Favourites hides the footer).
- `values-sw600dp/dimens.xml` adds wider screen margins and card padding so cards
  do not stretch edge-to-edge on big screens.
- Buttons use `wrap_content` + `minHeight` instead of fixed heights, so large
  system font sizes scale without clipping; the filter sheet is capped at 58 % of
  the window height and scrolls internally (landscape-safe).
- Chips wrap onto a second line instead of being cut in half on narrow screens.

---

## 7. Follow-up pass — "previous names" (backend PR #2: nightly OpenTalk sync)

Backend branch `arena/138894e0-partner-finder-backend` (PR #2, *nightly OpenTalk sync
with rename-alias handling*) adds one contract field and changes one behaviour. The app
is updated to use both **and stays compatible with the currently deployed backend**
(the field is optional, so an older server simply yields no aliases).

| Backend change | Android change |
|---|---|
| `PartnerDTO.searchNames` — comma-joined current name **+ every previous name** (denormalized `search_names` column) | `Partner.searchNames` parsed; aliases derived by filtering out the current name (`FormatUtils.aliasesOf`) |
| Name search (`PATTERN`/`PREFIX`/`EXACT*`) now matches `search_names` as well, so **old names still find the partner** | The card explains the match: collapsed meta line shows `Private No: 7849 · 32 yrs · was "Akash"`; the expanded details add an "Also known as: …" row with the matching alias bolded |
| `GET /api/favourites` now returns `age`, `interests` **and** `searchNames` (they were null before) | Nothing to change — favourites reuse the same card, so age/interests/aliases now appear there automatically |
| Upsert keeps `age`/`interests` when the sync sends `NULL` | No client impact |
| No endpoint or parameter changes (sync is server-side, `app.sync.enabled=false` by default) | `ApiService` unchanged |

Empty-state copy now tells users that previous names are searched too
(`no_matches_hint`), so a rename no longer looks like "partner disappeared".

New resource: `drawable/ic_aliases.xml` (rename icon), strings `aliases_label`,
`was_known_as`, `cd_aliases`; model helper `FormatUtils.aliasesOf/matchesQuery/firstMatchingAlias`.

---

## 8. Follow-up pass — partner avatars (`photoUrl`, backend PR #3)

The backend now stores each user's OpenTalk avatar (`partners.photo_url`, filled by the
nightly sync from `/sendGetOtherUserProfile`'s `photo_url`) and exposes it as
`photoUrl` in **both** `/api/partners/search` and `/api/favourites`. The app renders the
image straight from that URL — the same "browser loads the CDN image directly, no proxy"
approach as the web frontend.

| Backend change | Android change |
|---|---|
| `PartnerDTO.photoUrl` (`partners.photo_url VARCHAR(1000)`, nullable) | `Partner.photoUrl` + `getPhotoUrl()` / `hasPhotoUrl()`; parsed automatically by Gson |
| Same field on the favourites payload (`FavouriteRepository` now selects `photo_url`) | Nothing extra — favourites reuse the same card, so avatars appear there too |
| Nightly sync / `SYNC_BACKFILL=true` populate the column over time | No client impact; rows without a photo keep the initial/icon fallback |
| No endpoint, parameter or DTO-shape change | `ApiService` unchanged |

**Rendering.** The avatar is now a three-step cascade inside the same 48dp circle, in this
order of preference:

1. **Real photo** — `ShapeableImageView` (`app:shapeAppearance="@style/ShapeAppearance.PartnerFinder.Full"`)
   is drawn on top of the fallbacks with `centerCrop`, so the circular clip comes free from
   Material and the fallbacks are simply covered once the bitmap arrives. A 2dp ring tinted
   with the **gender accent** (blue / pink / grey) keeps gender readable at a glance even
   when a face is showing.
2. **Initial** — the partner's first letter in the gender accent colour (new
   `tvAvatarInitial`), which reads far better than a generic silhouette on a list of names.
3. **Person icon** — unchanged, used only when the name is missing/unusable.

**Loading.** No new Gradle dependency (no Glide/Picasso, no annotation processor): the new
`utils/PhotoLoader` does the job with the OkHttp client that already ships with Retrofit —

- memory `LruCache` (≈1/16 of the heap) **plus** a small disk cache in `cacheDir/avatars`,
  keyed by a SHA-1 of the URL, so scrolling never re-downloads a face;
- `inSampleSize` decoding against the view's pixel width, so a 1024px CDN image does not
  become a full-size bitmap in a 48dp circle;
- **request tagging**: `ImageView#setTag(url)` is the request token and the callback only
  paints when the tag still matches, so a recycled row can never flash someone else's photo;
- every network/decode failure is swallowed → the fallback stays visible (offline, missing
  photo, or a CDN hiccup), which is why no error UI is needed.

**URL hygiene** (`FormatUtils.photoUrlOf`): trims, turns protocol-relative `//host/…` into
`https://…`, rejects non-http(s) schemes, and upgrades Google avatars from `=s96-c` to
`=s256-c` so the circle is sharp on high-density screens instead of upscaling a 96px thumb.

New resources: `cd_partner_photo`, `tvAvatarInitial` / `ivPhoto` ids; new class
`utils/PhotoLoader.java`; new helpers `FormatUtils.photoUrlOf` / `initialsOf`.

**Deploy order is irrelevant** — `photoUrl` is optional on the wire. Against today's server
the app shows initials; as soon as the backend build with `photo_url` is deployed (and the
sync/backfill fills rows), the photos appear with no app change.

> Note: the same backend release also added `POST /api/sync/run` (a manual on-demand sync
> trigger for `forward`/`backfill`). That is an ops/debug endpoint with no end-user surface,
> so the app intentionally does not call it.

---

## 9. Follow-up pass — crash safety, interests filter removed, location filter fixed

Feedback round covering three real issues (a fourth was a design question, see the end).

### 9.1 Unexpected app closes (401 / session expiry, and a real NPE)

An expired bearer token (or one invalidated by a backend restart) used to reach callbacks that only
looked at `isSuccessful()`, leaving screens stuck or half-initialised. Two concrete fixes:

| Problem | Fix |
|---|---|
| Every request handled 401 differently (or not at all: facets, favourites, history, active-users). | `AuthHelper.handleSessionExpired(activity, response, session)` — one line at the top of every callback. It clears the stored token, toasts `session_expired` **once** (3 s debounce), clears the task and shows the login screen. `AuthHelper.expireSession(...)` is the same path for non-Response triggers. |
| **NPE crash:** if the app opened without a session, `SearchActivity#onCreate` returned *before* `setContentView`, yet `onResume()` still ran and called `loadFavouriteIds()` / `fetchActiveUsers()` on a null `apiService`. | New `uiReady` flag: `onResume`/`onPause`/`onSaveInstanceState` do nothing until the views and the API client exist. `ActiveUsersHelper` also null-guards its client. |
| Stale `Bundle` could index past `SearchModes.LABELS` / `SearchBy.LABELS` (`ArrayIndexOutOfBoundsException`). | `clampIndex(...)` when restoring the dropdown selection. |

Everything else stays fail-soft: network failures keep the current list and show a retry, no callback
throws when a late response lands after the screen is gone.

### 9.2 Interests filter removed from the UI

- The "Interests" section (chips + hint) is gone from the filter panel; `ApiService.searchPartners`
  no longer has the `interests` query parameter, `ApiService.getInterests()` and the chip layout
  (`item_interest_chip.xml`) are deleted, and `FormatUtils.joinInterests` went with them.
- **The backend is untouched and stays compatible**: `interests=` is optional there, so this app
  simply stops sending it (any other client can keep using it).
- Interests are still *displayed* on a partner card (`Interests: …` row) — only the filter was removed.

### 9.3 Location filter (Country / State) now actually works

The backend was never the problem (`country = ?` / `state = ?` were already correct). The wiring was:

1. **The pickers could not be opened.** Both fields were `AutoCompleteTextView`s with
   `android:inputType="none"` *and* `app:endIconMode="custom"` (a clear-X). The ExposedDropdownMenu
   style's "tap to open" behaviour comes from `endIconMode="dropdown_menu"`, which the custom icon
   replaced — so there was no way to see the list at all. They are now explicit pickers: tapping the
   field (or its chevron) opens a `MaterialAlertDialog` single-choice list, and the end icon becomes an
   **X** once a value is set (`updateLocationUi()`), so a filter can be cleared in place.
2. **The facets were fetched exactly once at launch.** A 401, a sleeping Render instance or a blip left
   `countryList` empty for the rest of the session. Now: `ensureCountriesLoaded()` is retryable (on
   filter open, on pull-to-refresh, and on tap when empty), shows a clear message instead of doing
   nothing, and re-opens the picker automatically once the list arrives
   (`openCountryPickerWhenLoaded`).
3. **States follow the country.** `loadStates(country, userInitiated)` drops stale responses (a reply
   for a country the user already changed away from is ignored), distinguishes "loading" / "empty" /
   "failed", and the State field is disabled until a country is chosen. Picking a new country clears
   the old state (a state never belongs to two countries).
4. Both lists include an **"All countries" / "All states"** first entry, so "no location filter" is an
   explicit choice rather than an empty field.
5. The values are sent to `GET /api/partners/search?country=…&state=…` exactly as before — verified
   against `PartnerController` (`@RequestParam country`, `@RequestParam state`, plus
   `/api/partners/countries` and `/api/partners/states?country=`).

### 9.4 Collapsible filter panel — kept as is (no bug)

Collapsible/expandable filters are a legitimate pattern and nothing was broken there; with the
interests block removed the panel is also noticeably shorter, and it still caps at 58 % of the window
height with an internal scroll plus Reset / Show results. A bottom-sheet or a dedicated filter screen
would be a design change, not a fix — say the word and it can be done as its own pass.

### New strings

`cd_open_country`, `cd_open_state`, `location_any_country`, `location_any_state`,
`select_country_first`, `countries_loading`, `countries_load_failed`, `states_loading`,
`states_load_failed`, `no_states`. Removed: `interests_hint`, `interests_selected`,
`section_interests` (`interests_label` and `cd_interests` stay — they label real data on a card).

---

## 10. Follow-up pass — staying signed in (persistent token) & 5xx is not a logout

Paired with the backend's reliable token validation (DB-persisted UUID token, `P7D` validity that
survives Render sleep/wake). The app side needed three things; two already existed and are now
enforced rather than assumed.

### 10.1 The token is persisted, not held in memory

`SessionManager` already wrote the token to a private `SharedPreferences` file, and `LoginActivity`
already skips the form when a token exists — so a cold start goes straight to the search screen.
Hardened:

- writes use `commit()` instead of `apply()` on login/logout, so the token is on disk before the
  login screen hands over to the search screen (a fast kill can no longer lose it);
- the token is normalized on read and write (trimmed, a stray `"Bearer "` prefix is stripped), and a
  blank stored token is treated as "no session" and cleared — previously `""` would have been sent as
  `Authorization: Bearer `, which the backend answers with 401 and the app would have interpreted as
  "session expired";
- `getLoginAt()` records when the token was stored (diagnostics only).

### 10.2 Authorization is attached automatically to every request

New `api/AuthInterceptor` (OkHttp interceptor, registered in `ApiClient`) adds
`Authorization: Bearer <persisted token>` to **every** outgoing call, reading `SessionManager` on the
worker thread:

- no endpoint can forget the header (the public `/api/stats/active-users` gets it too, and future
  endpoints are covered by default);
- the header is always taken from the **current** session, overriding a stale token captured in an
  old callback — a re-login can no longer be shadowed by an out-of-date header;
- `getApiService(Context)` is the single entry point (only the application context is retained), and
  body logging is now debug-only so the token never lands in a release logcat.

### 10.3 Only 401 ends the session; 5xx never does

`AuthHelper.isTransientServerError(code)` — `5xx`, `408`, `429` — is now a first-class concept:

| Response | Behaviour |
|---|---|
| `401` | Only case that clears the token and returns to login (`handleSessionExpired`, 3 s debounce). |
| `5xx` / `408` / `429` | Stay signed in, keep the current screen and data. Search shows “Server hiccup — you’re still signed in. Tap retry.” with a **Retry** action; Favourites/History keep their rows and show the same message. |
| network failure (`onFailure`) | Retry message only — never a logout. |
| anything else (`4xx`) | Normal error message; session untouched. |

### 10.4 Sliding expiry (backend, no app change needed)

If the backend refreshes `expires_at` on each authenticated request, the app needs **nothing**: it
sends the same token until a 401 arrives. Worth adding on the backend side — it removes the
"logged out mid-use after 7 days" edge entirely.

New/removed resources: added `server_error_retry`; new class `api/AuthInterceptor.java`;
`ApiClient.getApiService()` → `getApiService(Context)` (4 call sites updated).

---

## 11. 401 hardening: an endpoint-specific 401 must not end the session

Supersedes the `401` row of §10.3 (the rest of that table still holds).

**What the device log showed.** With one bearer token that the backend kept accepting on
`GET /api/partners/search`, `GET /api/history`, `GET /api/favourites/ids` and
`GET /api/stats/active-users` (all `200`), the fire-and-forget `POST /api/history` was answered:

```
POST /api/history  ->  401
www-authenticate: Basic realm="Realm"
content-length: 0
```

`Basic realm="Realm"` is Spring Security's *entry point*: the request reached the filter chain
without an authentication, i.e. `TokenAuthFilter` did not accept the token **for that request**,
while it accepted the same token milliseconds earlier for a GET. The app interpreted that single
401 as “your session expired”, cleared the token and opened `LoginActivity` — mid-search, every
time. There was no `FATAL EXCEPTION` in the log; the “crash” the user saw was this logout loop.

**New rules in `AuthHelper`**

| Situation | Behaviour |
|---|---|
| 2xx on an authenticated call | `AuthInterceptor` records “this token was accepted just now” (`noteAuthenticatedSuccess`). |
| `401` while the same token was accepted in the last **30 s** | Session is **kept**; the 401 is logged as `PF-AUTH` (“endpoint-specific rejection, not an expired token”) and the screen shows its normal error. |
| `401` with no recent accepted call | Genuine expiry/revocation → clear token, toast, login screen (unchanged). |
| `401` on a **background write** (`POST /api/history`, `POST/DELETE /api/favourites/{no}`) | Never a logout — logged and ignored, the search keeps working. `handleBackgroundUnauthorized`. |
| `5xx` / `408` / `429` / offline | Never a logout (unchanged, §10.3). |

Because `saveHistoryToBackend` no longer ends the session, the search results, favourites and
autocomplete keep working even while that one endpoint is refusing writes; a genuinely dead token
is still detected by the next read.

**Diagnostics.** Every dropped 401 is logged under the `PF-AUTH` tag with method + path, so
`adb logcat -s PF-AUTH` names the exact endpoint that is misbehaving:

```
adb logcat -s PF-AUTH
W/PF-AUTH: 401 from POST /api/history on a background write - ignored, the session is kept
```

**Backend follow-up (root cause).** The same token must be accepted on *every* method. Quick check
on the deployed service:

```
TOKEN=<value from POST /api/auth/login>
curl -i -H "Authorization: Bearer $TOKEN" https://partner-finder-backend-latest.onrender.com/api/history
curl -i -X POST -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
     -d '{"mode":"PATTERN","query":"test","resultCount":0}' \
     https://partner-finder-backend-latest.onrender.com/api/history
```

If the GET is `200` and the POST is `401` (that is what the app’s log showed), the problem is
server-side: the deployed build is not the current `main` (where `csrf` is disabled and
`TokenAuthFilter` runs for every method), or a proxy in front of it drops `Authorization` on
non-GET requests. Two cheap server-side hardenings: `TokenAuthFilter` is a `@Component` **and**
added with `addFilterBefore`, so Spring Boot registers it twice — exclude the auto-registration
(`FilterRegistrationBean#setEnabled(false)`) and let the security chain own it; and the
history/favourites controllers already authenticate every call themselves
(`userFromHeader(...)` → `401`), so their paths can be `permitAll` in `SecurityConfig` without
weakening auth.
