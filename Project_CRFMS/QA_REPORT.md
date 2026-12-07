# DriveEasy CRFMS QA Report

**Result:** PASS — 106 API checks passed, role-based browser workflows passed, and the automated test suite passed.

## Coverage

| Area | Result |
|---|---|
| Sign-up, duplicate accounts, sign-in, and all five demo roles | PASS |
| Customer, staff, driver, fleet-manager, and admin dashboards and permissions | PASS |
| Vehicle search, filters, pricing, availability, and booking conflicts | PASS |
| Document upload, encrypted retrieval, review, rejection, and resubmission | PASS |
| Booking dates, agreements, cancellation, refunds, and rental history | PASS |
| Pickup/return inspections, photos, odometer validation, billing, and invoices | PASS |
| Driver availability, assignment conflicts, and ordered trip updates | PASS |
| Vehicle/branch/account administration and missing-record handling | PASS |
| Maintenance scheduling, completion, and vehicle availability states | PASS |
| Notifications, feedback, complaints, dashboards, and CSV reports | PASS |
| Static app assets and navigation across all role pages | PASS |
| Database archive content, restoration, and backup retention | PASS |
| PostgreSQL 16 profile startup, schema seeding, dashboards, search, and booking lifecycle | PASS |
| Customer reservation dialog open, close-button, and backdrop behavior | PASS |

The API count comprises 65 workflow checks, 25 validation/state checks, and 16 cancellation, eligibility, and permission checks. Browser QA also verified sign-up followed by sign-in, all seeded roles, and each role's available navigation pages.

## Defects fixed

- Fixed the login screen remaining visible after sign-in, which pushed the application below the fold; the app now opens at the top without an extra scroll.
- Fixed registration failing after the account had already been created because the async handler accessed `event.currentTarget` after awaiting the request.
- Required condition photos for pickup and return inspections, and rejected pickup/return odometer readings that move backward.
- Prevented customers from attaching complaints to nonexistent or another customer's booking.
- Changed admin updates of nonexistent vehicles, branches, users, and complaints to return `404` rather than a success response. Vehicle creation/editing now validates that the referenced branch is active.
- Centralized vehicle-status recalculation so completing a rental or maintenance work does not incorrectly mark an actively rented or service-due vehicle as available.
- Made document storage location configurable to keep QA uploads isolated.
- Included configurable vehicle-category pricing in database backups and limited retention cleanup to DriveEasy archive files.
- Fixed the reservation dialog close button, whose delegated handler was listening on a different DOM subtree.

## Verification

- `./mvnw -q test` — passed, including three new controller regression tests.
- `node --check src/main/resources/static/app.js` — passed.
- `git diff --check` — passed.
- Backup archive tests verify category-pricing data is present and retention preserves unrelated ZIP files.
- End-to-end API matrix against a fresh in-memory H2 instance — 106 checks passed.
- Browser checks against the five seeded roles — passed.
- Firefox UI regression verified opening the reservation dialog, closing from its close button, preserving it when clicking inside, and dismissing it via the backdrop.
- PostgreSQL 16 profile against a disposable local instance: schema/demo seeding, all five role dashboards, category/vehicle search, booking, and cancellation/refund — passed.

## Scope and limitations

The broad 106-check API matrix used an isolated in-memory H2 database; PostgreSQL was separately smoke-tested for startup, seeded data, dashboard/search queries, and booking writes. Payment actions are simulated by the course prototype and do not connect to a real payment provider. Presentation-prompt, video, and GitHub-publishing deliverables are outside this QA pass.
