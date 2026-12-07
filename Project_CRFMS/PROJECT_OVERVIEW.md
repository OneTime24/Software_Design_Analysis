# DriveEasy CRFMS — Project Overview

## What the project does

DriveEasy is a course prototype for a Car Rental and Fleet Management System (CRFMS). It supports the rental lifecycle from vehicle discovery and booking through pickup, return inspection, invoice calculation, and fleet follow-up. The system also provides role-specific tools for branch staff, drivers, fleet managers, and administrators.

## Technology and architecture

- **Backend:** Java 17, Spring Boot 3.4, Spring MVC, Spring Security, Bean Validation, and JDBC.
- **Database:** H2 for local development by default; PostgreSQL is supported through the `postgres` Spring profile.
- **Frontend:** Static HTML, CSS, and JavaScript served by the Spring Boot application.
- **Persistence:** Relational tables for users, branches, vehicles and category pricing, bookings, inspections, invoices, payments, maintenance, documents, locations, notifications, feedback, and complaints.

The backend is organized around controllers for authentication, CRFMS operations, and fleet location; services handle document storage, notifications, reminders, sample data, and database backups. Domain classes encapsulate vehicle pricing and rental charges.

## Main functional modules

### Accounts and access control

Users can register as customers and sign in. The seeded demo roles are customer, branch staff, driver, fleet manager, and administrator. Passwords are BCrypt-hashed, and API operations enforce role-based permissions.

### Vehicle discovery, pricing, and booking

Customers can search available vehicles by city, branch, dates, category, price, and transmission. Search excludes unavailable vehicles and considers overlapping bookings and scheduled service. Category rates are configurable, and a booking stores a rate snapshot so later rate changes do not alter its rental charge. Booking includes eligibility checks, a simulated security deposit/payment, cancellation, and a digital rental agreement.

### Documents and eligibility

Customers can upload identity and driving-license documents. Files are encrypted at rest using AES-GCM; staff or administrators can review submissions. Self-drive booking checks the customer's age, license validity, and document approval.

### Rental operations and billing

Branch staff record pickup and return inspections, including fuel, odometer, damage notes, and condition photos. Return processing calculates rental, driver, late, fuel, extra-mileage, damage, and return-branch charges; it creates an invoice and applies the deposit to the balance or refund. Inspection records are immutable through the API.

### Fleet and driver management

Staff and managers can assign drivers and manage trip statuses. Drivers can view assigned trips and submit vehicle locations. Managers can schedule and complete maintenance, review fleet utilization, and monitor vehicle availability.

### Customer support and reporting

The application provides in-app notifications and rental/maintenance reminders, customer feedback, complaints and resolutions, role-specific dashboards, and CSV branch-revenue reports.

### Database backups

Nightly archives are written to `data/backups/` by default, configurable with `DATABASE_BACKUP_DIR`. They contain the schema, database records—including custom vehicle-category pricing—and encrypted document files; retention keeps the 14 newest generated archives.

## Running the application

Requirements: Java 17 or newer.

```bash
./mvnw spring-boot:run
```

The default H2 database is stored under `data/`. The seeded demo accounts use `DriveEasy123!`; their email addresses and roles are listed in `README.md`.

To run with PostgreSQL using Docker Compose:

```bash
docker compose up -d database
SPRING_PROFILES_ACTIVE=postgres ./mvnw spring-boot:run
```

The database URL, username, and password can be overridden with `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`.

## Verification and boundaries

The automated suite passes with 14 tests (`./mvnw -q verify`); the browser JavaScript syntax check also passes. `QA_REPORT.md` records the broader API and browser QA matrix. The PostgreSQL profile was additionally exercised against a temporary PostgreSQL 16 instance: application startup and seeding, all five role dashboards, vehicle/category searches, and a booking/cancellation/refund flow passed.

This is a course prototype, not a production payment or identity platform. Payments are simulated; the app does not connect to GPS hardware or send SMS/email. Basic authentication is suitable only for the local prototype; a deployed system should use HTTPS and a production-grade session or OAuth approach. Set a private, persistent `DOCUMENT_ENCRYPTION_KEY` before storing real documents.

## Remaining submission work

The project code and tested workflows are in place, but the README still lists submission deliverables to complete: publish the repository, upload a demo video under five minutes to Google Drive with link access enabled, and prepare one PDF containing group names, roll numbers, sections, and both links. The Assignment 5 PDF referenced by the README was not available at the expected path during this pass, so verify final compliance against the instructor's original brief.

## Modules to prioritize in the explaining video

For a short video, prioritize one end-to-end customer booking and rental flow rather than trying to demonstrate every screen:

1. **Customer booking:** vehicle search, pricing, eligibility/document state, booking, and deposit.
2. **Branch operations:** agreement, pickup inspection, return inspection, and the resulting invoice/refund.
3. **Fleet management:** driver assignment or trip status, maintenance scheduling, and the fleet dashboard.
4. **System design and trust:** roles/security, encrypted document storage, relational database, and backup support.

Briefly introduce the goal and roles first, then spend most of the video on the booking-to-return flow; close with the manager view and key prototype limitations.
