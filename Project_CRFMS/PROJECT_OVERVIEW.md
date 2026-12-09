# DriveEasy Car Rental and Fleet Management System

DriveEasy CRFMS is a working course prototype for managing a multi-branch car-rental business. It connects the customer booking journey with identity checks, counter operations, drivers, vehicle servicing, billing, customer support, and management reporting. This document describes the current implementation—not a proposed design—and distinguishes prototype behavior from production integrations.

## At a glance

| Area | Current implementation |
|---|---|
| Application | Java 17, Spring Boot 3.4.3, Spring MVC REST controllers, Spring Security, Bean Validation |
| Browser UI | Static HTML, CSS, and vanilla JavaScript served by Spring Boot |
| Database access | Spring JDBC (`JdbcTemplate`) and SQL; no ORM or separate repository layer |
| Databases | Persistent H2 by default; PostgreSQL 16 supported with the `postgres` profile |
| Main users | Customer, branch staff, driver, fleet manager, administrator |
| Local address | `http://localhost:8080` |
| Main schema | `src/main/resources/schema.sql` |
| Main browser application | `src/main/resources/static/index.html` and `app.js` |

## What the system solves

A rental operation has interdependent work: a car must not be promised to two customers for overlapping dates; customers need eligibility checks; staff need a traceable pickup and return record; the final bill must reflect the booking's agreed rate and condition; and servicing must prevent unsafe or unavailable vehicles from being rented. DriveEasy puts these processes and the data they share into one application.

The application supports a complete simulated rental lifecycle:

1. A customer registers or signs in, searches vehicles across active branches, and submits a booking.
2. The system checks date validity, vehicle/branch availability, scheduled service, deposit, account status, and (for self-drive) age, license expiry, and approved identity documents.
3. Staff review submitted documents when required. An approved booking can proceed to digital agreement acceptance and counter pickup.
4. Staff record pickup condition, photos, fuel, and odometer. If a driver is assigned, that driver can update ordered trip states and share browser-device location.
5. Staff record the return inspection. The system calculates the invoice and deposit reconciliation, updates vehicle mileage, fuel, and branch, and recalculates availability.
6. Customers can review completed rentals or submit complaints; operational and management users can work on maintenance, fleet records, and reports.

Payments and refunds are records in the application, not transactions with a bank, card network, or wallet provider.

## Users and permissions

The browser builds its navigation from the signed-in user's database role. Backend method authorization is the actual access boundary; hiding a page in the UI is not treated as authorization.

| Role | Main responsibilities and views |
|---|---|
| **Customer** | Search and book, upload verification documents, sign agreements, change or cancel eligible future bookings, view rental history/invoices/notifications, and submit feedback or complaints. |
| **Branch staff** | Review customer documents, manage counter bookings and pickup/return inspections, view customers and blacklist them, see maintenance history and mark service complete, and handle complaints. |
| **Driver** | View assigned trips, progress each trip through its allowed states, and opt into periodic browser geolocation sharing during an active rental. |
| **Fleet manager** | View fleet, bookings, maintenance and complaints; schedule service; assign drivers; monitor locations; and access fleet dashboards and branch CSV reports. |
| **Administrator** | Perform management functions plus manage accounts, branches, vehicles, and categories/rates. |

Customers can create their own accounts through registration; self-registration always creates the `CUSTOMER` role. Administrators can create accounts with the other supported roles. Account status and customer blacklisting are separate checks/controls.

## Architecture and how the parts connect

```text
Browser (index.html + app.js + CSS)
    │  HTTP/JSON, multipart uploads, Basic Authorization header
    ▼
Spring Boot application
    ├── AuthController ── registration, login checks, current user
    ├── CrfmsController ── booking, documents, inspections, fleet, support, reports
    ├── FleetLocationController ── driver location updates and manager location view
    ├── SecurityConfig + DatabaseUserDetailsService ── authentication and role checks
    ├── DocumentStorageService ── encrypted file bytes on disk
    ├── NotificationService ── in-app notification rows
    ├── RentalReminderScheduler ── due booking/service reminders
    ├── DatabaseBackupService ── scheduled database/document archives
    └── VehiclePricing + Charge ── polymorphic rental and return charge calculations
    │
    ├── JdbcTemplate ── SQL reads/writes and transactions
    ▼
Relational database (H2 or PostgreSQL) + encrypted document directory
```

The browser uses the same Spring Boot process and origin as the API. `app.js` builds role-specific pages, sends API requests, renders returned data, and submits forms. It keeps the Basic-auth credential in browser `sessionStorage` for that tab; logout clears that browser value. Spring Security authenticates requests against the database via `DatabaseUserDetailsService`, verifies BCrypt password hashes, and applies endpoint-level roles. There is no separate token/session API or server-side logout endpoint.

Controllers own HTTP request/response behavior and use `JdbcTemplate` directly for persistence. Spring transactions protect multi-step operations such as booking creation, document review, pickup, return, driver assignment, and maintenance updates. The database schema is relational, but the project does not define a Java ORM entity/repository layer: query rows are generally handled as maps. `VehiclePricing` and `Charge` are the principal object-oriented domain abstractions used by billing.

### Source map

| Location | Responsibility |
|---|---|
| `src/main/java/edu/fast/crfms/CrfmsApplication.java` | Spring Boot entry point and scheduler enablement |
| `controller/AuthController.java` | Customer registration, login lockout, and `/api/auth/me` |
| `controller/CrfmsController.java` | Main CRFMS API and database workflows |
| `controller/FleetLocationController.java` | Authorized location update/read API |
| `controller/ApiExceptionHandler.java` | Consistent JSON errors for validation and expected request failures |
| `security/SecurityConfig.java`, `DatabaseUserDetailsService.java` | Basic authentication, BCrypt, URL/method access rules, DB user lookup |
| `domain/VehiclePricing.java`, `domain/Charge.java` | Extensible category rent and charge calculations |
| `service/DocumentStorageService.java` | Validate, encrypt, save, and decrypt documents/inspection photos |
| `service/NotificationService.java`, `InAppNotificationService.java` | Notification abstraction and database-backed implementation |
| `service/RentalReminderScheduler.java` | Periodic booking and service notifications |
| `service/DatabaseBackupService.java` | Nightly ZIP backup, SQL snapshot, document files, and retention |
| `service/DemoData.java` | Seeds category pricing and initial demo accounts/fleet on an empty user database |
| `src/main/resources/schema.sql` | Relational table definitions and forward-compatible added columns |
| `src/main/resources/static/` | UI, styles, vehicle illustrations, and client-side application logic |
| `src/test/java/` | Controller, pricing/charges, and backup regression tests |

## The important end-to-end workflows

### Registration, login, and identity verification

Registration validates name/email/mobile and a minimum eight-character password, normalizes email casing, hashes the password with BCrypt, and creates a customer account. Reusing an email returns a conflict. For a known account, five incorrect password attempts set a 15-minute lock; successful authentication clears the counter. Disabled accounts cannot authenticate.

Customers submit the front/back of a CNIC and a driving-license image. The backend accepts JPG, PNG, or WebP up to 8 MB per file, creates a random UUID reference, and stores the bytes as AES-GCM ciphertext under the configured document directory. The nonce is stored with the encrypted bytes; database fields keep the reference and content type, not the image itself. Staff/admin can retrieve and review documents. Approval changes a customer's pending-verification bookings to confirmed; rejection records the reason/status and a notification. A customer can resubmit documents, returning the review state to pending.

Self-drive validation uses the customer's date of birth (at least 21 on the pickup date), license expiry (valid through the return date), and approved document status. The prototype's seeded customer/document are demo data, not a substitute for real identity verification.

### Search, rates, and booking

Search filters active vehicles by city, branch, category, transmission, minimum/maximum estimated daily price, and requested dates. The displayed category price is `vehicle.daily_rate × category.daily_multiplier + category.daily_addon`. Search excludes disabled, rented, maintenance, and overlapping active bookings; it also considers service due before the planned return.

Booking creation repeats critical checks on the server rather than trusting search results. It requires future pickup and return-after-pickup; the vehicle must belong to the requested pickup branch, both branches must be active, the account cannot be blacklisted, no conflicting booking or scheduled service may exist, and luxury vehicles require a driver. A minimum Rs. 5,000 deposit is recorded with a simulated payment method. The new booking stores the vehicle base rate, category multiplier, and daily add-on as snapshots so later price edits do not rewrite an existing agreement/invoice. The booking starts as `CONFIRMED` when documents are approved and otherwise `PENDING_VERIFICATION`. Status recalculation then reflects the booking in vehicle availability.

Date changes are limited to the customer's own future pending/confirmed booking and repeat conflict/service checks. Cancellation is only allowed by that customer before pickup and while pending/confirmed; it marks the booking cancelled and records a simulated deposit refund. These checks and the booking insert run transactionally; the vehicle row is locked during booking creation to reduce concurrent reservation conflicts.

### Agreement, pickup, trip, and return

A customer can accept the digital agreement after booking confirmation. Staff/admin can record pickup only for a confirmed, signed booking. Each pickup/return inspection must contain at least one photo, fuel percentage, and odometer; backward odometer readings are rejected. Inspection rows are unique per booking and type and are not editable/deletable through the API. In the browser, staff/admin can save inspections to IndexedDB while offline; queued submissions are retried when connectivity returns and discarded when the booking has already advanced past that inspection state.

For `WITH_DRIVER` bookings, staff/fleet manager/admin can assign an active driver only to a confirmed future booking with no overlapping assigned trip. Driver progress must be ordered: `STARTED` → `CUSTOMER_PICKED` → `COMPLETED`. During an active rental the driver can enable browser geolocation; the browser sends latitude/longitude and optional speed to the backend every 20 seconds. Managers/admins can view last-known coordinates and an OpenStreetMap view. This is browser geolocation, not a dedicated GPS hardware integration.

Return is permitted only for a picked-up booking. The return odometer must not be below pickup. On completion, the server creates an invoice and payment records, marks the booking complete, updates vehicle mileage/fuel/current branch to the return branch, and recalculates the vehicle status. Current charge rules are:

| Component | Calculation used |
|---|---|
| Rent | `ceil(rental duration in days)` (at least one day) × (booking's snapshotted base rate × multiplier + daily add-on) |
| Driver | Rs. 3,000 per billed day for `WITH_DRIVER`; otherwise zero |
| Late return | Rs. 500 for each started hour beyond scheduled return |
| Fuel shortfall | Rs. 100 for each percentage point below pickup fuel |
| Extra mileage | Rs. 20 per kilometre beyond 250 included km per billed day |
| Damage | Non-negative assessed damage amount provided at return |
| Different return branch | Rs. 5,000 when return branch differs from pickup branch |
| Reconciliation | Refund is `max(deposit − total, 0)`; additional balance is `max(total − deposit, 0)` |

The configured base rate/multiplier/add-on and charge rates are prototype rules, not dynamically managed price contracts. The invoice stores line items and total; payments record the deposit, final balance (which may be zero), and any refund as simulated entries.

### Fleet operations, maintenance, and support

Admins maintain branches, vehicles, user accounts, and category pricing. Removing a vehicle disables it rather than deleting rental history. Branches can be activated/deactivated in schema, although current branch UI primarily adds/edits branch details. Staff can blacklist customers; only admins can create user accounts or manage vehicle/category records. Fleet users schedule maintenance by date and/or odometer, complete service with cost, and see service history. A due service makes a vehicle ineligible for search; the shared status-refresh logic prioritizes `RENTED`, then due maintenance, then future booked reservations, then `AVAILABLE`.

The notification service writes in-app messages to `notification`. Booking lifecycle events and document review send notifications; the reminder scheduler checks every five minutes for pickup within 24 hours, return within 12 hours, overdue rentals, and maintenance due within seven days / 1,000 km. Repeated identical reminders are suppressed by checking for an existing same-user message.

Customers can submit one 1–5 star feedback record per completed booking and can file complaints optionally tied only to their own booking. Branch staff/admin resolve complaints with a recorded resolution. Customer views are scoped to their records; operational roles have broader complaint views. Admin/fleet manager dashboards aggregate revenue, active/late rentals, fleet usage, pending maintenance, branch revenue, and popular vehicles; they can export a CSV branch report.

## Data model and how records relate

All tables below are defined in `schema.sql`; foreign keys preserve ownership and history.

| Table | What it stores and key links |
|---|---|
| `app_user` | Customer and staff identities, role/status, hashed password, eligibility data, blacklist and login lockout |
| `branch` | Branch name/location/activity; vehicles belong to a current branch; bookings reference pickup and return branches |
| `vehicle_category` | Category display name and active flag plus rate multiplier/add-on |
| `vehicle` | Fleet identity, category, branch, rate, mileage/fuel, operational status and service thresholds |
| `customer_document` | One customer document-review row with encrypted-file references and review state |
| `booking` | Customer + vehicle + branches + dates + drive type + optional driver + lifecycle state + deposit + rate snapshots |
| `inspection` | Pickup/return condition, photos, fuel and odometer; one of each type per booking |
| `invoice` | One finalized invoice per booking, line-item amounts, total, deposit and refund |
| `payment` | Simulated deposit/final-bill/refund entries associated with a booking |
| `maintenance` | Vehicle service date/km, description, cost and scheduled/completed state |
| `vehicle_location` | Latest known location per vehicle, linked to active booking and driver |
| `notification` | User-specific in-app messages and read state |
| `feedback` | One customer rating/comment per booking |
| `complaint` | Customer complaint, optional booking link, open/resolved state and resolution |

## Key statuses and invariants

- **Booking:** `PENDING_VERIFICATION` → `CONFIRMED` → `PICKED_UP` → `COMPLETED`; a future pending/confirmed booking may instead become `CANCELLED`. Verification approval promotes pending bookings for that customer. Return finalizes the invoice and closes the booking.
- **Vehicle:** status is recalculated from active rentals, due scheduled maintenance, and future pending/confirmed reservations. Disabled vehicles stay out of public search; historical bookings remain.
- **Document review:** `NOT_SUBMITTED` (derived if no row), `PENDING`, `APPROVED`, or `REJECTED`; resubmission returns review to pending.
- **Driver trip:** `STARTED`, `CUSTOMER_PICKED`, `COMPLETED`, in that order; this is separate from the booking's rental status.
- **Maintenance:** `SCHEDULED` → `COMPLETED`; due date/km gates availability and produces reminders.
- **Inspection:** pickup and return evidence is immutable through the API after insertion; a return cannot have a lower odometer than pickup.
- **Booking conflicts:** date intervals overlap when `existing.pickup < requested.return` and `existing.return > requested.pickup`; cancelled/completed bookings are excluded.

## Setup and running

### Requirements

- Java 17 or newer.
- Internet access on first use may be required for Maven Wrapper/dependency downloads.
- For PostgreSQL mode: Docker Compose or an accessible PostgreSQL database.

### Default local run (H2)

From `Project_CRFMS/`:

```bash
./mvnw spring-boot:run
```

Open `http://localhost:8080`. The default H2 database persists under `data/driveeasy` and initializes from `schema.sql`. On an empty user database, demo seed data creates five role accounts, sample branches/vehicles, category rates, an approved sample customer document, and sample service schedules. The browser sign-in page lists the demo roles and shared demo password.

### PostgreSQL with Docker Compose

```bash
docker compose up -d database
SPRING_PROFILES_ACTIVE=postgres ./mvnw spring-boot:run
```

The Compose service publishes PostgreSQL on port 5432 and persists data in the `driveeasy-postgres` volume. Set `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD` to use another database. The JDBC driver can be overridden with `DATABASE_DRIVER`.

### Useful configuration

| Environment/configuration | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP port |
| `DATABASE_URL` | file-backed H2 URL | JDBC URL |
| `DATABASE_USERNAME`, `DATABASE_PASSWORD` | `sa`, empty (H2) | Database credentials |
| `DATABASE_DRIVER` | H2 driver | JDBC driver override |
| `DATABASE_BACKUP_DIR` | `data/backups` | Nightly archive location |
| `DOCUMENT_STORAGE_DIR` | `data/private-documents` | Encrypted file storage |
| `DOCUMENT_ENCRYPTION_KEY` | Local-demo key | Secret from which the AES key is derived |

Before using any real personal documents, set a private, persistent `DOCUMENT_ENCRYPTION_KEY`, protect the database and backup directories, and use HTTPS. Changing the encryption key makes previously stored documents unreadable unless they are migrated/re-encrypted. The checked-in demo key is not suitable for deployment.

## Requirements coverage and current boundaries

The Assignment 5 requirements are implemented as browser/backend workflows for role-based access, administration, customer verification, fleet maintenance, search/booking, drivers, inspection, billing, support, dashboards, and reports. The course QA report records 106 API checks, role-based browser checks, a PostgreSQL 16 smoke test, JavaScript syntax validation, and automated tests. The automated test suite covers controller/business regressions, pricing/charges, and backup behavior; it is not a replacement for a live payment or identity provider.

Completed stabilization work documented in `QA_REPORT.md` includes fixes for registration after async submission, role navigation after login, required inspection photos and odometer monotonicity, complaint ownership validation, not-found responses for missing admin records, centralized vehicle-status recalculation, configurable document paths, portable backups with category pricing and safe retention, and reservation-dialog dismissal.

This is a course prototype, not a production-ready rental/payment/identity platform:

- Payment methods are simulated; no real charge/refund is made.
- CNIC/license review is a staff workflow; no external identity validation is integrated.
- Basic authentication is used. Browser credentials are held in `sessionStorage`; production should use HTTPS and a carefully designed session/OAuth flow with CSRF protections and secure credential handling.
- Driver location depends on browser geolocation permission and sends coordinates to the application. The manager map embeds OpenStreetMap, so location coordinates are also sent to that map provider when it loads.
- Email/SMS notifications and real GPS hardware integrations are not present; reminders are in-app only.
- Local seed/demo identities and built-in secrets are for demonstration only. Do not publish real documents, passwords, encryption keys, database files, or backups.

## Reports and deliverables

- `PROJECT_OVERVIEW.md`: detailed living explanation of implementation, data, workflows, setup, and boundaries.
- `QA_REPORT.md`: QA coverage, verification notes, and stabilization fixes.
- `docs/DriveEasy_Architecture_Diagrams.pdf`: activity diagram, booking flowchart, and UML-style class/data model.
- `docs/DriveEasy_Project_Overview.pdf`: concise project introduction and run guide.
- The source HTML files beside the PDFs can be edited; regenerate both with `python docs/render_pdfs.py` (requires WeasyPrint 70 or newer).

The assignment submission additionally calls for a public repository, a demo video under five minutes shared through Google Drive, and a submission PDF with all group members' names/roll numbers/sections and both links. These external submission details are intentionally not invented or included in the generated project overview; complete them with the group and course staff.
