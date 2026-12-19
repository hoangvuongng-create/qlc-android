# QLC Pro — Cước tồn integration plan (safe draft)

This branch is isolated from the default branch. No production app, database rows, or Edge Function were changed.

## Verified live data model
- `customers`: `id`, `owner_id`, `customer_name`, `account`, `ctv_code`, `monthly_fee`, `status`, `monthly_file_status`, `payment_history` and related contact/contract fields.
- `payments`: `customer_id`, `owner_id`, `billing_period`, `amount_due`, `amount`, `paid_at`, collector and snapshot fields.
- Existing Edge Function `quan-ly-cuoc` authenticates a Wix member token and exposes owner-scoped `listCustomers` / `listPayments` actions.
- Current PWA `standalone-customers.html` signs in with Supabase Auth and invokes `qlc-pro-api`, so it is not compatible with the verified live Wix-auth API as-is.

## Proposed Cước tồn calculations
1. Default period: previous month (N−1), but allow manual period selection.
2. Per customer + period: amount due from the matching payment row when present; otherwise use customer monthly fee as a provisional due amount only if the monthly file marks the customer as active/current.
3. Amount paid: sum payments for the same customer and billing period; avoid summing all-period history.
4. Balance: `max(0, due - paid)`.
5. Status: `Chưa thu` when paid=0; `Thu một phần` when 0<paid<due; `Đã thu` when paid>=due; `Không phát sinh` when due=0.
6. Summary cards: customer count with balance, total due, total paid, total outstanding.
7. Filters: CTV code, period, status, normalized Vietnamese search across customer, account, phone, address, contract.
8. Account tap/copy action; export CSV; sorted by customer name.

## Before live integration
- Confirm billing-period format and whether `monthly_file_status` represents current month import vs service status.
- Confirm whether payment history in `customers.payment_history` is still source-of-truth or `payments` table is authoritative; deduplicate and reconcile both before calculating.
- Add the tab only after reusing the existing Wix login/session and `quan-ly-cuoc` API path, not Supabase Auth in a parallel standalone page.
- Test against a read-only sample first. No write actions are needed for the Cước tồn tab.
