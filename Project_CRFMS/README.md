# DriveEasy CRFMS

DriveEasy is a working course prototype for the Car Rental & Fleet Management System (CRFMS) assignment. It follows the requirements in `../context/Assignment5.pdf` and the SRS/design choices in Assignments 1–4. The backend is Java 17 + Spring Boot; a responsive browser UI is served by the same application.

## Run locally

Requirements: Java 17+.

```bash
./mvnw spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080). The default database is a persistent H2 relational database stored under `data/`. The first run creates the schema and sample branches, vehicles, service records, and accounts.

### PostgreSQL

Docker Compose starts a local PostgreSQL database:

```bash
docker compose up -d database
SPRING_PROFILES_ACTIVE=postgres mvn spring-boot:run
```

Set `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD` to use another PostgreSQL instance. The database is durable in the `driveeasy-postgres` volume.

### Demo accounts

The seeded accounts all use `DriveEasy123!`:

| Role | Email |
|---|---|
| Customer | `customer@driveeasy.pk` |
| Branch staff | `staff@driveeasy.pk` |
| Driver | `driver@driveeasy.pk` |
| Fleet manager | `fleet@driveeasy.pk` |
| Admin | `admin@driveeasy.pk` |

Use the demo account selector on the sign-in screen for quick access. Registering through the sign-up screen creates a customer account.

## Implemented workflows

- Role-aware sign-in and customer registration; role-protected API operations for customer, branch staff, driver, fleet manager, and admin.
- Vehicle search by city, branch, dates, category, price, and transmission, using overlapping booking windows and scheduled service to filter availability.
- Simulated security deposits and payment methods; booking cancellation and simulated deposit refunds.
- CNIC/license image upload, AES-GCM encrypted files at rest, staff approval/rejection, and self-drive age/license-expiry checks.
- Vehicle/branch/category administration, configurable category rates, vehicle photo URLs, account disabling, and customer blacklisting by staff or admins.
- Driver assignment, driver trip views, trip status updates, and current fleet utilization in management dashboards.
- Digital agreement acceptance; immutable pickup/return inspection records with fuel, odometer, damage notes, and photo references.
- Return billing for rental, driver, late hours, fuel, extra mileage, damage, and a different return branch; the vehicle moves to the return branch and invoice totals use the rate captured when booked.
- Maintenance scheduling/history, service completion, fleet availability changes, in-app notifications, customer feedback, and complaints.
- Role-specific dashboards and CSV branch revenue reports.

## Security and prototype boundaries

Passwords are stored as BCrypt hashes and document images are encrypted with AES-GCM. Set `DOCUMENT_ENCRYPTION_KEY` to a private, persistent secret before uploading real documents; the built-in key is only for local demonstration. Basic authentication is used for this localhost course prototype and should be replaced with HTTPS-backed session/OAuth authentication before deployment. Payment is simulated; do not enter real card or wallet details.

This prototype does not connect to real GPS hardware, send SMS/email, or process actual payments. In-app reminders and notifications are implemented. Nightly database archives are written to `data/backups/` by default (configurable with `DATABASE_BACKUP_DIR`), include the schema, database records, and encrypted documents, and retain the 14 newest DriveEasy archives. Inspection photos are uploaded and encrypted, and saved inspection records cannot be edited or deleted through the API. The report/video deliverables are not part of the application code.

## Checks

```bash
./mvnw test
```

The brief also requires a public GitHub repository, a demo video under five minutes uploaded to Google Drive with link access enabled, and one PDF containing group names/roll numbers/sections plus both links. These submission steps still need to be completed; do not publish personal documents or secrets with the repository.
