# QLC Pro Recovery — regain source and deployment control

Date: 2026-12-19
Branch: qlc-pro-recovery
Production reference: Wix-hosted QLC Pro (site ID held in project notes; live app must not be overwritten during recovery).

## Verified repository state

- This repository is named `hoangvuongng-create/qlc-android`.
- `README.md` describes an Android WebView wrapper experiment for the existing QLC website, with a proposed Bluetooth thermal-print bridge. It explicitly says it is not a release APK and MPT-II compatibility is unverified.
- `PWA_STATUS.md` says the current PWA is initially a shell/wrapper and standalone login/dashboard screens are UI foundations only. It says Auth and owner-scoped API access are not wired yet.
- `pwa/index.html` redirects to `auth-login.html`.
- Therefore this repository is **not verified as a copy of the production Wix app source** and is not yet a production replacement.
- The production Wix source retrieval endpoint previously returned `SITE_CODE_UNAVAILABLE`. That is a source/deployment-control problem, not proof that customer records are lost.

## Recovery objective

Make QLC Pro buildable, deployable, and maintainable from a source repository owned by the app owner. Preserve the production app and database until a replacement is tested; user has authorized accepting feature/data loss during rebuilding, but this document does not itself delete or overwrite anything.

## Work sequence

1. Freeze and archive the current live app, repository default branch, API contract, and database schema where access permits.
2. Reconstruct an independent responsive web app from known requirements; label reconstructed code as a new baseline, never as recovered original source.
3. Wire sign-in and owner-scoped backend calls. Never put service-role secrets in browser code or Git.
4. Build customer list, search, CTV filtering, payment history, receipts, and outstanding-currency view in priority order.
5. Validate import/export, payment reconciliation, login/session, mobile UX, and printer flow with test data.
6. Publish the test build on a separate URL; only after owner approval switch production traffic.
7. Keep tagged releases, database backups, rollback instructions, and the full deployment recipe in the repository.

## First implementation gate

Before connecting the rebuilt UI, inspect the existing Supabase tables, policies, and backend/API functions read-only. Confirm the actual schema and auth flow instead of guessing. The live production app and customer data remain untouched until a tested migration is approved.

## Plain-language incident description

“QLC Pro is still running online, but its exact deployed source code cannot currently be retrieved through the original site editor/API. The code in our GitHub repository is a separate prototype and has not been proven to match the live version. We need to rebuild a controlled version from requirements and backend contracts, then deploy and maintain it from our own repository to eliminate source and deployment lock-in.”
