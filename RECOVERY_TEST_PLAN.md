# QLC Pro — Recovery Browser Test Plan

## Test setup
- Use the recovery branch only; keep the currently used production app unchanged.
- Open `pwa/recovery-index.html` through a static web host or local static server.
- Use a Supabase Auth account whose email exactly matches an authorized `app_users.email`.
- Do not share passwords, access tokens, or customer screenshots in chat.

## Test sequence
1. Open recovery index and confirm login state.
2. Sign in at `auth-login.html`; confirm it returns to recovery index.
3. Open Customers; confirm records load and search works with/without Vietnamese diacritics.
4. Open Cước tồn; verify default period is N−1, select a CTV and search; reconcile a few records against source payment entries.
5. Open Payment History; filter by period, CTV and paid/partial/unpaid status; reconcile a few entries against source records.
6. Navigate between the three tabs and verify session remains active.
7. Sign out and verify protected pages redirect to login or show an expired-session message.
8. Test on mobile viewport and check for horizontal overflow.

## Important data semantics
- API maps payment `amount_due` to `amountDue` and `amount` to `amountPaid`.
- Outstanding is `max(0, amountDue - amountPaid)` per payment row.
- If multiple payment rows exist for the same customer and billing period, confirm whether the data model stores cumulative totals or separate installments before relying on customer-level sums.
- Missing payment rows are not automatically treated as unpaid customer invoices.
- The page is read-only; no writes or deletes are performed.

## Current status
- API source inspected; field mappings confirmed.
- Three HTML pages and cross-page navigation committed to `qlc-pro-recovery`.
- Login redirect is being aligned to the recovery landing page.
- Browser login and live data display still require an authenticated end-to-end run.
