# QLC Pro PWA — current scope

A first installable PWA shell is added under `pwa/`. It loads the existing Wix-hosted QLC app, provides a web app manifest, service worker shell caching, and install prompt.

## Important limitations
- This is an installable wrapper/shell, not a rebuilt standalone QLC interface.
- Wix content is cross-origin inside an iframe; PWA shell cannot directly inspect Wix login/session state or inject native printer calls into it.
- Native Bluetooth printing needs a documented JavaScript bridge exposed by the Android WebView and a supported call path from the actual QLC app. The current Wix app needs integration work before the one-tap print flow can be honestly called complete.
- GitHub Pages deployment must be enabled/configured for this repository, then test install on Android.
- Keep Supabase data and current production Wix app unchanged until login and payment/print workflows are verified.


## Standalone UI foundation (2026-12-18)
- Added `pwa/standalone-login.html`: responsive login screen, UI only; no credentials are sent.
- Added `pwa/standalone-dashboard.html`: standalone dashboard/navigation foundation; intentionally displays no fabricated customer or payment metrics.
- Neither page is wired to Supabase Auth/API yet. Do not present them as a production replacement.
- Next: implement Auth and owner-scoped API access, then connect real customer/payment views. Keep Wix production and its records unchanged until end-to-end tests pass.


## Recovery update (2026-12-19) — existing authenticated API found

- Supabase project already has active Edge Functions `qlc-pro-api` (v2) and `quan-ly-cuoc` (v12).
- Read the deployed `qlc-pro-api` source via Supabase tools. It verifies Supabase Auth access token, resolves the signed-in user's email to `app_users`, and reads customer/payment rows using that owner ID. Browser code must call this API rather than querying customer tables directly.
- Added `pwa/recovery-customers-connected.html`: login-session check, API `listCustomers`, diacritic-insensitive search, Vietnamese alphabetical sort, account copy, fee and CTV/contract details, reload and logout.
- `pwa/auth-login.html` already signs in via Supabase Auth and redirects to the connected customer list.
- This is a test page on the recovery branch only. No live app, schema, customer or payment data was changed. End-to-end browser testing and deployment remain pending.
- The earlier `standalone-customers.html` and `recovery-customers-ui.html` are prototypes; prefer the API-connected page for further integration.
