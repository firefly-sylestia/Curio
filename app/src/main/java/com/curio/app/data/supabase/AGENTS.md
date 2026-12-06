# Curio Online Layer (`data/supabase`) — AGENTS.md

## DOX Framework

This file is a child of the DOX hierarchy defined in `master.md`. Its parent DOX rail is `app/AGENTS.md`.

**DOX chain:** `master.md` ← `AGENTS.md` (root) ← `app/AGENTS.md` ← `app/src/main/java/com/curio/app/data/supabase/AGENTS.md` (this file)

Read `master.md` and root `AGENTS.md` first, then `app/AGENTS.md`, then this file.

## Purpose

Curio's entire online layer for the Android app: the Supabase REST/Auth client, the stored session, and the observable account state the Online Mode UI reads. Deliberately small and Android-only.

## Ownership

- `SupabaseClient.kt` — REST/Auth calls (sign up, sign in, refresh session, sign out, profile Online Mode PATCH). Hand-rolled OkHttp + `JSONObject`.
- `SupabaseSessionStore.kt` — session persistence: the access/refresh tokens go through `CurioSecureStore`, rewritten on sign-in, cleared on sign-out.
- `CurioSecureStore.kt` — the session VAULT and durable DM device binding: AES/GCM through the Android Keystore (one key, fresh IV per value, `iv:ciphertext` base64 in its own `curio_secure_store` prefs file); a readable DM identity is never silently replaced after a read failure.
- `SupabaseRealtime.kt` — the hand-rolled phoenix-protocol WebSocket behind the live social surfaces (`watch` / `unwatch` / `isLinked` / `lastProblem` / `reset`). No SDK, one `realtime:curio` channel.
- `SocialCache.kt` — the social disk cache (one JSON file per entry, per-kind TTL + eviction).
- `SocialPresence.kt` — the throttled last-active beacon (skipped entirely when the member hid activity).
- `OwnerSecurityApi.kt` — the owner's device-lock RPCs (`claimDevice` / `activeDevice`) and nothing else; the table is not written from the client.
- `OnlineAccount.kt` — observable `Compose` state plus the sign-in / sign-up / sign-out / Online Mode actions, the owner sign-in gate (takeover + TOTP), the device guard, and `onlineAuthMessage` (transport failure → UI-safe copy).

## Local Contracts

- **No service-role key, ever.** Only public client credentials are read (`BuildConfig.SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` with a `SUPABASE_ANON_KEY` fallback). Never read, store, export, log or ask for a service-role key.
- **Offline-first.** Room is the source of truth for captures; nothing here blocks local use. Online Mode (`AppPreferences.isOnlineModeEnabled`, default OFF) gates every online action, and the local preference wins over the server mirror.
- **Text only.** No capture media (images, audio, screenshots) may be uploaded. A capture that carries media is skipped, never trimmed.
- **A session token is never written in the clear.** Access and refresh tokens live ONLY inside `CurioSecureStore` (Keystore-sealed). Never add a plain `prefs.edit().putString("refresh_token", …)`, never log a token, and never log a `Session`. If the vault cannot be created, `SupabaseSessionStore.save` keeps NOTHING (in-memory session for that run) — do not add a plaintext fallback. `curio_secure_store.xml` + `curio_supabase_session.xml` stay out of cloud backup and device transfer (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`), and the vault's key is deleted on sign-out.
- **UI-safe errors.** Failures surface through `onlineAuthMessage` (auth) and `communityMessage` (REST): rate limits, unconfirmed emails and invalid credentials stay actionable; anything unrecognised collapses to one generic line so a raw response body can never reach the UI. A stale session and a server that predates the app are CONDITIONS with an action attached ("That session has expired…", "Curio needs its server update. Paste supabase/schema.sql…") and must be mapped BEFORE the pass-through of already-written text, because `SupabaseClient` reports them as plain `IllegalStateException`s. The stale-server condition covers a missing FUNCTION, a missing TABLE (PostgREST `PGRST205`) and a missing embedded RELATIONSHIP (`PGRST200`) — the last two are what a not-yet-pasted table looks like from the client, and neither may surface as PostgREST's own sentence about a schema cache. `CommunityError.transport` marks an IOException family failure, where the OUTCOME is unknown rather than refused — a write uses it to reconcile instead of claiming failure.
- **A refused token is refreshed and the request RETRIED, not reported.** `SupabaseClient.executeBody` sees the 401, calls `sessionRefresher` (`OnlineAccount.refreshForRetry` — blocking, on the REST layer's own IO thread; it reuses a token another call already minted, answers `Unreachable` for a device with no network and `Refused` when the refresh token itself was rejected) and re-sends the SAME request once with the new token. Requests that carried no token are never retried (a 401 on sign-in is about the credentials). REST timeouts are generous on purpose (connect 15s, read/write 30s): OkHttp's 10s defaults fired while a send was still on the wire, which read as "the message never sent" for a message that had arrived. Keep `refreshSessionBlocking` out of `executeBody`'s retry path — a refresh that goes through the retrying path recurses.
- **Direct-message delivery mode.** Encryption is server-owned per two-person conversation, never a local preference: a missing legacy row means encrypted, and a participant can switch the shared row so both phones send the same mode. New plaintext is permitted only while that row is off; existing encrypted history remains encrypted and is read with its exact key-version envelope. “Delete for me” is a local hide; “Unsend” is an author-only server recall for both participants.
- **DM cryptographic contract.** `CurioDmCrypto` uses 32-byte AES-256-GCM keys, fresh 12-byte nonces, 128-bit tags, and the canonical UTF-8 `dmConversationId` as AAD. Every ciphertext names one positive key version; receivers batch-fetch and install that exact device envelope before decrypting. RSA-OAEP-SHA256 envelopes are only for the registered target device, and private RSA keys never leave Android Keystore. Envelopes are immutable plain INSERTs: duplicate-key races are successful, while real RLS/validation/network failures must surface; never use a PostgREST envelope upsert because senders cannot SELECT recipient envelopes. Logs may include only redacted IDs, lengths, versions, state, and exception classes — never tokens, key material, plaintext, or ciphertext.
- **Realtime is a HINT, never the data.** `SupabaseRealtime.watch(owner, token, watches, onChange)` joins ONE channel with `postgres_changes` bindings plus the access token (that token is what makes it RLS-aware), and the callback only tells a screen to refetch through the normal REST path. The channel holds the bindings it was JOINED with, so ANY change to the union of every owner's sets re-joins (`bindingSignature()`): a screen re-declaring a different set AND a screen watching for the first time — a new owner used to reach `connect()`, find the socket already open and return, leaving its bindings unjoined and the screen silent on its safety tick; a join the server REJECTED is not retried until a new token or a changed binding set, while a `phx_close`/`phx_error` is a lost link (retried with backoff) that must clear `isLinked` so screens fall back to their fast tick.
- **The access token is kept fresh while the app runs** (`OnlineAccount.keepSessionFresh`: proactive refresh ~5 min before the JWT `exp`, retried, never a sign-out). Everything online — REST and the realtime channel — is authorised by that token, and a stale one is what makes live surfaces quietly stop updating.
- `OnlineAccount.restore` is safe to call from any entry point — an in-memory session is never overwritten by the stored one.

- **The owner's sign-in gate is three steps, and each step has one owner.** (1) After a successful sign-in, `beginOwnerSignIn` reads `owner_devices` and only CLAIMS the device when no other active one exists; a different active id raises `OwnerPrompt.Takeover` and must not claim until the member confirms. (2) Accepting claims the device and continues to the TOTP step; canceling signs the pending aal1 session out and leaves the old device untouched. (3) `OwnerPrompt.Mfa` verifies the code and `adoptVerifiedSession` swaps in the aal2 session. `guardOwnerDevice` runs on restore and on resume (`checkOwnerDevice` from `MainActivity.onResume`) and signs out any session whose device is no longer the active one. MFA state lives on the GoTrue session (`factors`, `aal`); never store a TOTP secret or an owner flag in prefs, and never treat `aal1` as protected.
- **Translation is local-only.** `CurioTranslate` is ML Kit, called from the UI; no token, no server route, no cache on disk. The online layer must never grow a translation endpoint.
- **The account backup is six text groups.** `PersonalBackupApi` pushes rows for `note`, `capture`, `cabinet`, `quests`, `progress` and `settings`; the group rows carry typed preference JSON in `body`, and notes/captures carry their document or format JSON in `extra`. `PersonalBackup` owns the selection and merge rules, so this layer stays a plain upsert and pull. Never add image or audio bytes to a row.

## Work Guidance

- Keep the layer thin; do not add a Supabase SDK dependency or a new networking library without asking the user first.
- Screens observe `OnlineAccount.state` instead of holding their own session copies.
- New online surfaces wear the settings design language (see `app/AGENTS.md` → UI) and carry the settings nav rail.

## Verification

- Gradle build/lint runs in CI only (this workspace has no Android SDK): validate with static checks (`git diff --check`, delimiter balance, grep for stale references) and confirm the CI run on the branch.
- CI needs `SUPABASE_URL` + one publishable/anon key secret; `android.yml` logs a warning when they are absent (the app then reports Online Mode as not set up instead of failing).

## Child DOX Index

No child AGENTS.md files defined yet.
