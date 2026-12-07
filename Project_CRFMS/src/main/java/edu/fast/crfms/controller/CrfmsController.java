package edu.fast.crfms.controller;

import edu.fast.crfms.domain.Charge;
import edu.fast.crfms.domain.VehiclePricing;
import edu.fast.crfms.service.DocumentStorageService;
import edu.fast.crfms.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class CrfmsController {
    private static final BigDecimal DEPOSIT = new BigDecimal("5000");
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final DocumentStorageService documentStorage;
    private final PasswordEncoder passwordEncoder;

    public CrfmsController(JdbcTemplate jdbc, NotificationService notifications,
                           DocumentStorageService documentStorage, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.documentStorage = documentStorage;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/branches")
    public List<Map<String, Object>> branches() {
        return jdbc.queryForList("SELECT id,name,city,address FROM branch WHERE active=TRUE ORDER BY city,name");
    }

    @GetMapping("/vehicles/search")
    public List<Map<String, Object>> searchVehicles(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String transmission,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String pickupAt,
            @RequestParam(required = false) String returnAt) {
        String estimatedRate = "v.daily_rate*vc.daily_multiplier+vc.daily_addon";
        StringBuilder sql = new StringBuilder("""
                SELECT v.id,v.registration_no,v.make,v.model,v.category,v.branch_id,b.name branch_name,
                       b.city,v.daily_rate,""" + estimatedRate + """
                       AS estimated_daily_rate,v.transmission,v.mileage,v.status,v.image_url
                FROM vehicle v JOIN branch b ON b.id=v.branch_id
                JOIN vehicle_category vc ON vc.category=v.category AND vc.active=TRUE
                WHERE v.enabled=TRUE AND v.status NOT IN ('UNDER_MAINTENANCE','DISABLED','RENTED')
                  AND b.active=TRUE
                """);
        List<Object> args = new ArrayList<>();
        if (city != null && !city.isBlank()) {
            sql.append(" AND LOWER(b.city)=LOWER(?)");
            args.add(city.trim());
        }
        if (branchId != null) {
            sql.append(" AND v.branch_id=?");
            args.add(branchId);
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND UPPER(v.category)=UPPER(?)");
            args.add(category);
        }
        if (transmission != null && !transmission.isBlank()) {
            sql.append(" AND UPPER(v.transmission)=UPPER(?)");
            args.add(transmission);
        }
        if (minPrice != null) {
            sql.append(" AND (").append(estimatedRate).append(")>=?");
            args.add(minPrice);
        }
        if (maxPrice != null) {
            sql.append(" AND (").append(estimatedRate).append(")<=?");
            args.add(maxPrice);
        }
        if (pickupAt != null && !pickupAt.isBlank() && returnAt != null && !returnAt.isBlank()) {
            LocalDateTime pickup = dateTime(pickupAt);
            LocalDateTime returning = dateTime(returnAt);
            validateDates(pickup, returning);
            sql.append("""
                     AND NOT EXISTS (SELECT 1 FROM booking bk WHERE bk.vehicle_id=v.id
                         AND bk.status NOT IN ('CANCELLED','COMPLETED')
                         AND bk.pickup_at < ? AND bk.return_at > ?)
                     AND NOT EXISTS (SELECT 1 FROM maintenance m WHERE m.vehicle_id=v.id
                         AND m.status='SCHEDULED' AND m.due_date <= CAST(? AS DATE))
                    """);
            args.add(Timestamp.valueOf(returning));
            args.add(Timestamp.valueOf(pickup));
            args.add(returning.toLocalDate());
        }
        sql.append(" ORDER BY estimated_daily_rate");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @GetMapping("/categories")
    public List<Map<String, Object>> categories() {
        return jdbc.queryForList("""
                SELECT category,name,daily_multiplier,daily_addon FROM vehicle_category
                WHERE active=TRUE ORDER BY name
                """);
    }

    @GetMapping("/categories/all")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> allCategories() {
        return jdbc.queryForList("SELECT * FROM vehicle_category ORDER BY name");
    }

    @PostMapping("/categories")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(CREATED)
    public Map<String, Object> addCategory(@Valid @RequestBody CategoryRequest request) {
        String category = request.category().trim().toUpperCase(Locale.ROOT);
        try {
            jdbc.update("""
                    INSERT INTO vehicle_category(category,name,daily_multiplier,daily_addon)
                    VALUES (?,?,?,?)
                    """, category, request.name().trim(), request.dailyMultiplier(), request.dailyAddon());
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new ResponseStatusException(CONFLICT, "That vehicle category already exists");
        }
        return Map.of("message", "Vehicle category added");
    }

    @PutMapping("/categories/{category}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> updateCategory(@PathVariable String category,
                                               @Valid @RequestBody CategoryRequest request) {
        String key = category.trim().toUpperCase(Locale.ROOT);
        if (!key.equals(request.category().trim().toUpperCase(Locale.ROOT))) {
            throw new ResponseStatusException(BAD_REQUEST, "Category key cannot be changed");
        }
        if (jdbc.update("""
                UPDATE vehicle_category SET name=?,daily_multiplier=?,daily_addon=?,active=? WHERE category=?
                """, request.name().trim(), request.dailyMultiplier(), request.dailyAddon(),
                request.active(), key) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Vehicle category was not found");
        }
        return Map.of("message", "Vehicle category updated");
    }

    @PostMapping("/documents")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public Map<String, Object> uploadDocuments(@AuthenticationPrincipal UserDetails principal,
                                               @RequestParam MultipartFile cnicFront,
                                               @RequestParam MultipartFile cnicBack,
                                               @RequestParam MultipartFile license) {
        long customerId = userId(principal);
        String front = documentStorage.store(cnicFront);
        String back = documentStorage.store(cnicBack);
        String licenseFile = documentStorage.store(license);
        int updated = jdbc.update("""
                UPDATE customer_document SET cnic_front_name=?,cnic_back_name=?,license_name=?,
                    status='PENDING',review_reason=NULL,updated_at=CURRENT_TIMESTAMP WHERE customer_id=?
                """, front, back, licenseFile, customerId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO customer_document(customer_id,cnic_front_name,cnic_back_name,license_name,status)
                    VALUES (?,?,?,?,'PENDING')
                    """, customerId, front, back, licenseFile);
        }
        long adminId = firstUserId("ADMIN");
        notifications.send(adminId, "Customer documents are waiting for review.");
        return Map.of("message", "Documents uploaded securely and sent for staff review.");
    }

    @GetMapping("/documents/pending")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    public List<Map<String, Object>> pendingDocuments() {
        return jdbc.queryForList("""
                SELECT d.id,d.customer_id,u.name customer_name,u.email,u.cnic,u.blacklisted,
                       d.status,d.review_reason,d.updated_at
                FROM customer_document d JOIN app_user u ON u.id=d.customer_id
                WHERE d.status='PENDING' ORDER BY d.updated_at
                """);
    }

    @GetMapping("/documents/{id}/{kind}")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    public ResponseEntity<byte[]> readDocument(@PathVariable long id, @PathVariable String kind) {
        String column = switch (kind) {
            case "cnic-front" -> "cnic_front_name";
            case "cnic-back" -> "cnic_back_name";
            case "license" -> "license_name";
            default -> throw new ResponseStatusException(NOT_FOUND, "Document was not found");
        };
        Map<String, Object> row = one("SELECT " + column + " FROM customer_document WHERE id=?", id);
        String stored = string(row, column);
        if (stored.isBlank()) throw new ResponseStatusException(NOT_FOUND, "Document was not found");
        DocumentStorageService.DocumentContent document = documentStorage.read(stored);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(document.contentType()))
                .body(document.bytes());
    }

    @GetMapping("/documents/status")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> documentStatus(@AuthenticationPrincipal UserDetails principal) {
        List<Map<String, Object>> documents = jdbc.queryForList("""
                SELECT status,review_reason,updated_at FROM customer_document WHERE customer_id=?
                """, userId(principal));
        if (documents.isEmpty()) return Map.of("status", "NOT_SUBMITTED");
        return documents.get(0);
    }

    @PostMapping("/documents/{id}/review")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    @Transactional
    public Map<String, Object> reviewDocuments(@PathVariable long id, @Valid @RequestBody ReviewRequest request) {
        Map<String, Object> document = one("SELECT customer_id FROM customer_document WHERE id=?", id);
        String status = request.approved() ? "APPROVED" : "REJECTED";
        jdbc.update("UPDATE customer_document SET status=?,review_reason=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",
                status, request.approved() ? null : request.reason(), id);
        long customerId = number(document, "customer_id");
        if (request.approved()) {
            jdbc.update("UPDATE booking SET status='CONFIRMED' WHERE customer_id=? AND status='PENDING_VERIFICATION'",
                    customerId);
        }
        notifications.send(customerId, "Your submitted documents were " + status.toLowerCase(Locale.ROOT) + ".");
        return Map.of("status", status);
    }

    @PostMapping("/bookings")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public Map<String, Object> createBooking(@AuthenticationPrincipal UserDetails principal,
                                             @Valid @RequestBody BookingRequest request) {
        long customerId = userId(principal);
        LocalDateTime pickup = dateTime(request.pickupAt());
        LocalDateTime returning = dateTime(request.returnAt());
        validateDates(pickup, returning);
        Map<String, Object> customer = one("""
                SELECT birth_date,license_expiry,blacklisted FROM app_user WHERE id=?
                """, customerId);
        if (Boolean.TRUE.equals(customer.get("blacklisted"))) {
            throw new ResponseStatusException(FORBIDDEN, "This account cannot make bookings");
        }
        if ("SELF_DRIVE".equalsIgnoreCase(request.driveType())) {
            LocalDate birthDate = dateValue(customer.get("birth_date"));
            LocalDate licenseExpiry = dateValue(customer.get("license_expiry"));
            if (birthDate == null || birthDate.plusYears(21).isAfter(pickup.toLocalDate())) {
                throw new ResponseStatusException(BAD_REQUEST, "Self-drive rentals require a customer aged 21 or older");
            }
            if (licenseExpiry == null || licenseExpiry.isBefore(returning.toLocalDate())) {
                throw new ResponseStatusException(BAD_REQUEST, "A valid driving license is required through the return date");
            }
            String verification = jdbc.query("""
                    SELECT status FROM customer_document WHERE customer_id=?
                    """, (rs, row) -> rs.getString(1), customerId)
                    .stream().findFirst().orElse("NOT_SUBMITTED");
            if (!"APPROVED".equals(verification)) {
                throw new ResponseStatusException(BAD_REQUEST, "Upload your CNIC and license and wait for staff approval before self-drive booking");
            }
        }
        Map<String, Object> vehicle = one("""
                SELECT v.*,c.daily_multiplier,c.daily_addon FROM vehicle v JOIN vehicle_category c
                    ON c.category=v.category AND c.active=TRUE
                WHERE v.id=? AND v.enabled=TRUE FOR UPDATE
                """, request.vehicleId());
        int activeBranches = jdbc.queryForObject("""
                SELECT COUNT(*) FROM branch WHERE active=TRUE AND id IN (?,?)
                """, Integer.class, request.pickupBranchId(), request.returnBranchId());
        int expectedBranches = request.pickupBranchId() == request.returnBranchId() ? 1 : 2;
        if (activeBranches != expectedBranches) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose active pickup and return branches");
        }
        if (number(vehicle, "branch_id") != request.pickupBranchId()) {
            throw new ResponseStatusException(BAD_REQUEST, "Pickup branch must match the vehicle's current branch");
        }
        int scheduledService = jdbc.queryForObject("""
                SELECT COUNT(*) FROM maintenance WHERE vehicle_id=? AND status='SCHEDULED'
                    AND ((due_date IS NOT NULL AND due_date<=?)
                      OR (due_km IS NOT NULL AND due_km<=?))
                """, Integer.class, request.vehicleId(), returning.toLocalDate(),
                intValue(vehicle, "mileage") + Math.toIntExact(daysBetween(pickup, returning) * 250));
        if (scheduledService > 0) {
            throw new ResponseStatusException(CONFLICT, "This vehicle has scheduled service before your return date");
        }
        if ("LUXURY".equalsIgnoreCase(string(vehicle, "category"))
                && !"WITH_DRIVER".equalsIgnoreCase(request.driveType())) {
            throw new ResponseStatusException(BAD_REQUEST, "Luxury vehicles are only available with a driver");
        }
        boolean available = jdbc.queryForObject("""
                SELECT COUNT(*)=0 FROM booking WHERE vehicle_id=?
                    AND status NOT IN ('CANCELLED','COMPLETED') AND pickup_at < ? AND return_at > ?
                """, Boolean.class, request.vehicleId(), Timestamp.valueOf(returning), Timestamp.valueOf(pickup));
        if (!available || List.of("UNDER_MAINTENANCE", "DISABLED", "RENTED")
                .contains(string(vehicle, "status"))) {
            throw new ResponseStatusException(CONFLICT, "That vehicle is no longer available for these dates");
        }
        String docStatus = jdbc.query("""
                SELECT status FROM customer_document WHERE customer_id=? ORDER BY updated_at DESC
                """,
                (rs, row) -> rs.getString(1), customerId)
                .stream().findFirst().orElse("PENDING");
        BigDecimal deposit = request.deposit() == null ? DEPOSIT : request.deposit();
        if (deposit.compareTo(DEPOSIT) < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "The security deposit must be at least Rs. 5,000");
        }
        String status = "APPROVED".equals(docStatus) ? "CONFIRMED" : "PENDING_VERIFICATION";
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO booking(customer_id,vehicle_id,pickup_branch_id,return_branch_id,pickup_at,
                                        return_at,drive_type,status,deposit,daily_rate_snapshot,
                                        rate_multiplier_snapshot,rate_addon_snapshot)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, customerId);
            statement.setLong(2, request.vehicleId());
            statement.setLong(3, request.pickupBranchId());
            statement.setLong(4, request.returnBranchId());
            statement.setTimestamp(5, Timestamp.valueOf(pickup));
            statement.setTimestamp(6, Timestamp.valueOf(returning));
            statement.setString(7, request.driveType().toUpperCase(Locale.ROOT));
            statement.setString(8, status);
            statement.setBigDecimal(9, deposit);
            statement.setBigDecimal(10, decimal(vehicle.get("daily_rate")));
            statement.setBigDecimal(11, decimal(vehicle.get("daily_multiplier")));
            statement.setBigDecimal(12, decimal(vehicle.get("daily_addon")));
            return statement;
        }, key);
        Map<String, Object> generatedKeys = Objects.requireNonNull(key.getKeys());
        Object generatedId = generatedKeys.getOrDefault("id", generatedKeys.get("ID"));
        if (!(generatedId instanceof Number bookingKey)) {
            throw new IllegalStateException("The database did not return the new booking ID");
        }
        long bookingId = bookingKey.longValue();
        refreshVehicleStatus(request.vehicleId());
        jdbc.update("INSERT INTO payment(booking_id,amount,method,purpose) VALUES (?,?,?,'DEPOSIT')",
                bookingId, deposit, request.paymentMethod());
        notifications.send(customerId, "Booking #" + bookingId + " has been " + status.toLowerCase(Locale.ROOT) + ".");
        return Map.of("id", bookingId, "status", status, "deposit", deposit);
    }

    @GetMapping("/bookings/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Map<String, Object>> myBookings(@AuthenticationPrincipal UserDetails principal) {
        return jdbc.queryForList("""
                SELECT bk.*,v.make,v.model,v.registration_no,b.name pickup_branch,
                       rb.name return_branch,i.id invoice_id,i.rent_amount,i.driver_charge,i.late_charge,
                       i.fuel_charge,i.mileage_charge,i.damage_charge,i.extra_branch_fee,
                       i.total_amount,i.refund_amount
                FROM booking bk JOIN vehicle v ON v.id=bk.vehicle_id
                JOIN branch b ON b.id=bk.pickup_branch_id JOIN branch rb ON rb.id=bk.return_branch_id
                LEFT JOIN invoice i ON i.booking_id=bk.id
                WHERE bk.customer_id=? ORDER BY bk.created_at DESC
                """, userId(principal));
    }

    @PutMapping("/bookings/{id}/dates")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public Map<String, Object> changeBookingDates(@PathVariable long id,
            @AuthenticationPrincipal UserDetails principal, @Valid @RequestBody DateChangeRequest request) {
        Map<String, Object> booking = booking(id);
        if (number(booking, "customer_id") != userId(principal)) {
            throw new ResponseStatusException(FORBIDDEN, "You can only change your own booking");
        }
        if (!List.of("PENDING_VERIFICATION", "CONFIRMED").contains(string(booking, "status"))
                || !LocalDateTime.now().isBefore(dateTime(booking.get("pickup_at")))) {
            throw new ResponseStatusException(BAD_REQUEST, "Only future bookings can have their dates changed");
        }
        LocalDateTime pickup = dateTime(request.pickupAt());
        LocalDateTime returning = dateTime(request.returnAt());
        validateDates(pickup, returning);
        long vehicleId = number(booking, "vehicle_id");
        one("SELECT id FROM vehicle WHERE id=? FOR UPDATE", vehicleId);
        int conflicts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking WHERE vehicle_id=? AND id<>?
                    AND status NOT IN ('CANCELLED','COMPLETED') AND pickup_at < ? AND return_at > ?
                """, Integer.class, vehicleId, id, Timestamp.valueOf(returning), Timestamp.valueOf(pickup));
        if (conflicts > 0) throw new ResponseStatusException(CONFLICT, "That car is already booked for those dates");
        int serviceConflict = jdbc.queryForObject("""
                SELECT COUNT(*) FROM maintenance WHERE vehicle_id=? AND status='SCHEDULED'
                    AND ((due_date IS NOT NULL AND due_date<=?)
                      OR (due_km IS NOT NULL AND due_km<=?))
                """, Integer.class, vehicleId, returning.toLocalDate(),
                intValue(one("SELECT mileage FROM vehicle WHERE id=?", vehicleId), "mileage")
                        + Math.toIntExact(daysBetween(pickup, returning) * 250));
        if (serviceConflict > 0) {
            throw new ResponseStatusException(CONFLICT, "The vehicle has service scheduled before your return date");
        }
        jdbc.update("UPDATE booking SET pickup_at=?,return_at=? WHERE id=?",
                Timestamp.valueOf(pickup), Timestamp.valueOf(returning), id);
        notifications.send(number(booking, "customer_id"), "Booking #" + id + " rental dates were updated.");
        return Map.of("message", "Rental dates updated");
    }

    @PostMapping("/bookings/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public Map<String, Object> cancelBooking(@PathVariable long id,
                                             @AuthenticationPrincipal UserDetails principal) {
        Map<String, Object> booking = booking(id);
        if (number(booking, "customer_id") != userId(principal)) {
            throw new ResponseStatusException(FORBIDDEN, "You can only cancel your own booking");
        }
        if (!LocalDateTime.now().isBefore(dateTime(booking.get("pickup_at")))) {
            throw new ResponseStatusException(BAD_REQUEST, "Bookings cannot be cancelled after pickup time");
        }
        if (!List.of("PENDING_VERIFICATION", "CONFIRMED").contains(string(booking, "status"))) {
            throw new ResponseStatusException(BAD_REQUEST, "This booking can no longer be cancelled");
        }
        jdbc.update("UPDATE booking SET status='CANCELLED' WHERE id=?", id);
        long vehicleId = number(booking, "vehicle_id");
        refreshVehicleStatus(vehicleId);
        jdbc.update("INSERT INTO payment(booking_id,amount,method,purpose) VALUES (?,?,?,'REFUND')",
                id, decimal(booking.get("deposit")), "SIMULATED");
        notifications.send(number(booking, "customer_id"), "Booking #" + id + " was cancelled and its deposit refunded.");
        return Map.of("status", "CANCELLED");
    }

    @PostMapping("/bookings/{id}/agreement")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> signAgreement(@PathVariable long id,
                                             @AuthenticationPrincipal UserDetails principal) {
        Map<String, Object> booking = booking(id);
        if (number(booking, "customer_id") != userId(principal)) {
            throw new ResponseStatusException(FORBIDDEN, "You can only sign your own agreement");
        }
        if (!"CONFIRMED".equals(string(booking, "status"))) {
            throw new ResponseStatusException(BAD_REQUEST, "The booking must be confirmed before signing");
        }
        jdbc.update("UPDATE booking SET agreement_signed=TRUE WHERE id=?", id);
        return Map.of("message", "Rental agreement signed", "signedAt", LocalDateTime.now());
    }

    @PostMapping(value = "/bookings/{id}/pickup", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    @Transactional
    public Map<String, Object> pickup(@PathVariable long id, @Valid @RequestBody InspectionRequest request) {
        return recordPickup(id, request);
    }

    @PostMapping(value = "/bookings/{id}/pickup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    @Transactional
    public Map<String, Object> pickupWithPhotos(@PathVariable long id,
            @RequestParam @Min(0) @Max(100) int fuelLevel,
            @RequestParam @PositiveOrZero int odometer,
            @RequestParam(required = false) String damageNotes,
            @RequestParam(required = false) List<MultipartFile> photos) {
        return recordPickup(id, inspectionRequest(fuelLevel, odometer, damageNotes, null, photos, "CASH"));
    }

    private Map<String, Object> recordPickup(long id, InspectionRequest request) {
        Map<String, Object> booking = booking(id);
        if (!"CONFIRMED".equals(string(booking, "status"))) {
            throw new ResponseStatusException(BAD_REQUEST, "Only confirmed bookings can be picked up");
        }
        if (!Boolean.TRUE.equals(booking.get("agreement_signed"))) {
            throw new ResponseStatusException(BAD_REQUEST, "Customer must sign the rental agreement first");
        }
        Map<String, Object> vehicle = one("SELECT mileage FROM vehicle WHERE id=?", number(booking, "vehicle_id"));
        if (request.odometer() < intValue(vehicle, "mileage")) {
            throw new ResponseStatusException(BAD_REQUEST, "Pickup odometer cannot be lower than the vehicle's recorded mileage");
        }
        saveInspection(id, "PICKUP", request);
        jdbc.update("UPDATE booking SET status='PICKED_UP' WHERE id=?", id);
        jdbc.update("UPDATE vehicle SET status='RENTED' WHERE id=?", number(booking, "vehicle_id"));
        notifications.send(number(booking, "customer_id"), "Pickup inspection is recorded. Have a safe trip!");
        return Map.of("status", "PICKED_UP");
    }

    @PostMapping(value = "/bookings/{id}/return", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    @Transactional
    public Map<String, Object> returnVehicle(@PathVariable long id, @Valid @RequestBody InspectionRequest request) {
        return recordReturn(id, request);
    }

    @PostMapping(value = "/bookings/{id}/return", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    @Transactional
    public Map<String, Object> returnVehicleWithPhotos(@PathVariable long id,
            @RequestParam @Min(0) @Max(100) int fuelLevel,
            @RequestParam @PositiveOrZero int odometer,
            @RequestParam(required = false) String damageNotes,
            @RequestParam(required = false) BigDecimal damageCharge,
            @RequestParam(required = false) List<MultipartFile> photos,
            @RequestParam(defaultValue = "CASH") String paymentMethod) {
        return recordReturn(id, inspectionRequest(fuelLevel, odometer, damageNotes, damageCharge, photos, paymentMethod));
    }

    private Map<String, Object> recordReturn(long id, InspectionRequest request) {
        Map<String, Object> booking = booking(id);
        if (!"PICKED_UP".equals(string(booking, "status"))) {
            throw new ResponseStatusException(BAD_REQUEST, "Only an active rental can be returned");
        }
        Map<String, Object> pickup = one("SELECT * FROM inspection WHERE booking_id=? AND type='PICKUP'", id);
        if (request.odometer() < intValue(pickup, "odometer")) {
            throw new ResponseStatusException(BAD_REQUEST, "Return odometer cannot be lower than the pickup odometer");
        }
        saveInspection(id, "RETURN", request);
        long days = Math.max(1, (long) Math.ceil(Duration.between(
                dateTime(booking.get("pickup_at")), dateTime(booking.get("return_at")))
                .toMinutes() / 1440.0));
        Map<String, Object> vehicle = one("""
                SELECT v.*,c.daily_multiplier,c.daily_addon FROM vehicle v
                JOIN vehicle_category c ON c.category=v.category WHERE v.id=?
                """, number(booking, "vehicle_id"));
        BigDecimal rate = booking.get("daily_rate_snapshot") == null
                ? decimal(vehicle.get("daily_rate")) : decimal(booking.get("daily_rate_snapshot"));
        BigDecimal multiplier = booking.get("rate_multiplier_snapshot") == null
                ? decimal(vehicle.get("daily_multiplier")) : decimal(booking.get("rate_multiplier_snapshot"));
        BigDecimal addon = booking.get("rate_addon_snapshot") == null
                ? decimal(vehicle.get("daily_addon")) : decimal(booking.get("rate_addon_snapshot"));
        BigDecimal rent = VehiclePricing.configured(rate, multiplier, addon).calculateRent(days);
        BigDecimal driver = "WITH_DRIVER".equals(string(booking, "drive_type"))
                ? new BigDecimal("3000").multiply(BigDecimal.valueOf(days)) : BigDecimal.ZERO;
        long lateHours = Math.max(0, (long) Math.ceil(Duration.between(
                dateTime(booking.get("return_at")), LocalDateTime.now()).toMinutes() / 60.0));
        BigDecimal late = Charge.late(lateHours).calculate();
        BigDecimal fuel = Charge.fuel(intValue(pickup, "fuel_level"), request.fuelLevel()).calculate();
        BigDecimal mileage = Charge.mileage(intValue(pickup, "odometer"), request.odometer(),
                Math.toIntExact(days * 250)).calculate();
        BigDecimal damage = Charge.damage(request.damageCharge() == null ? BigDecimal.ZERO : request.damageCharge()).calculate();
        BigDecimal branchFee = number(booking, "pickup_branch_id") == number(booking, "return_branch_id")
                ? BigDecimal.ZERO : new BigDecimal("5000");
        BigDecimal total = rent.add(driver).add(late).add(fuel).add(mileage).add(damage).add(branchFee)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal deposit = decimal(booking.get("deposit"));
        BigDecimal refund = deposit.subtract(total).max(BigDecimal.ZERO);
        BigDecimal balanceDue = total.subtract(deposit).max(BigDecimal.ZERO);
        jdbc.update("""
                INSERT INTO invoice(booking_id,rent_amount,driver_charge,late_charge,fuel_charge,mileage_charge,
                                    damage_charge,extra_branch_fee,total_amount,deposit,refund_amount)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, id, rent, driver, late, fuel, mileage, damage, branchFee, total, deposit, refund);
        jdbc.update("INSERT INTO payment(booking_id,amount,method,purpose) VALUES (?,?,?,'FINAL_BILL')",
                id, balanceDue, request.paymentMethod());
        if (refund.signum() > 0) {
            jdbc.update("INSERT INTO payment(booking_id,amount,method,purpose) VALUES (?,?,?,'REFUND')",
                    id, refund, request.paymentMethod());
        }
        jdbc.update("UPDATE booking SET status='COMPLETED' WHERE id=?", id);
        long vehicleId = number(booking, "vehicle_id");
        jdbc.update("UPDATE vehicle SET mileage=?,fuel_level=?,branch_id=? WHERE id=?",
                request.odometer(), request.fuelLevel(), number(booking, "return_branch_id"), vehicleId);
        refreshVehicleStatus(vehicleId);
        notifications.send(number(booking, "customer_id"),
                "Return complete. Invoice total Rs. " + total + "; deposit refund Rs. " + refund + ".");
        Map<String, Object> invoiceSummary = new LinkedHashMap<>();
        invoiceSummary.put("rent", rent);
        invoiceSummary.put("driver", driver);
        invoiceSummary.put("late", late);
        invoiceSummary.put("fuel", fuel);
        invoiceSummary.put("mileage", mileage);
        invoiceSummary.put("damage", damage);
        invoiceSummary.put("extraBranchFee", branchFee);
        invoiceSummary.put("total", total);
        invoiceSummary.put("deposit", deposit);
        invoiceSummary.put("refund", refund);
        invoiceSummary.put("balanceDue", balanceDue);
        return invoiceSummary;
    }

    @GetMapping("/bookings/active")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','FLEET_MANAGER','ADMIN')")
    public List<Map<String, Object>> activeBookings() {
        return jdbc.queryForList("""
                SELECT bk.id,bk.status,bk.drive_type,bk.pickup_at,bk.return_at,bk.deposit,bk.agreement_signed,
                       c.name customer_name,c.mobile customer_mobile,v.registration_no,v.make,v.model,
                       b.name pickup_branch,rb.name return_branch
                FROM booking bk JOIN app_user c ON c.id=bk.customer_id
                JOIN vehicle v ON v.id=bk.vehicle_id JOIN branch b ON b.id=bk.pickup_branch_id
                JOIN branch rb ON rb.id=bk.return_branch_id
                WHERE bk.status IN ('PENDING_VERIFICATION','CONFIRMED','PICKED_UP')
                ORDER BY bk.pickup_at
                """);
    }

    @PostMapping("/bookings/{id}/driver")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','FLEET_MANAGER','ADMIN')")
    @Transactional
    public Map<String, Object> assignDriver(@PathVariable long id, @Valid @RequestBody DriverAssignment request) {
        Map<String, Object> booking = booking(id);
        if (!"WITH_DRIVER".equals(string(booking, "drive_type"))) {
            throw new ResponseStatusException(BAD_REQUEST, "Only bookings with a driver can be assigned a driver");
        }
        if (!"CONFIRMED".equals(string(booking, "status"))
                || !LocalDateTime.now().isBefore(dateTime(booking.get("pickup_at")))) {
            throw new ResponseStatusException(BAD_REQUEST, "Drivers can only be assigned to confirmed future bookings");
        }
        one("SELECT id FROM app_user WHERE id=? AND role='DRIVER' AND status='ACTIVE' FOR UPDATE",
                request.driverId());
        int conflictingTrips = jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking WHERE driver_id=?
                    AND status NOT IN ('CANCELLED','COMPLETED') AND pickup_at < ? AND return_at > ?
                """, Integer.class, request.driverId(), booking.get("return_at"), booking.get("pickup_at"));
        if (conflictingTrips > 0) throw new ResponseStatusException(CONFLICT, "Driver is already assigned for these dates");
        jdbc.update("UPDATE booking SET driver_id=? WHERE id=?", request.driverId(), id);
        notifications.send(request.driverId(), "You have been assigned to booking #" + id + ".");
        return Map.of("bookingId", id, "driverId", request.driverId());
    }

    @GetMapping("/drivers/available")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','FLEET_MANAGER','ADMIN')")
    public List<Map<String, Object>> drivers(@RequestParam String pickupAt, @RequestParam String returnAt) {
        LocalDateTime pickup = dateTime(pickupAt);
        LocalDateTime returning = dateTime(returnAt);
        validateDates(pickup, returning);
        return jdbc.queryForList("""
                SELECT u.id,u.name,u.mobile FROM app_user u WHERE u.role='DRIVER' AND u.status='ACTIVE'
                    AND NOT EXISTS (SELECT 1 FROM booking b WHERE b.driver_id=u.id
                        AND b.status NOT IN ('CANCELLED','COMPLETED') AND b.pickup_at < ? AND b.return_at > ?)
                ORDER BY u.name
                """, Timestamp.valueOf(returning), Timestamp.valueOf(pickup));
    }

    @GetMapping("/drivers/trips")
    @PreAuthorize("hasRole('DRIVER')")
    public List<Map<String, Object>> driverTrips(@AuthenticationPrincipal UserDetails principal) {
        return jdbc.queryForList("""
                SELECT bk.id,bk.status,bk.driver_trip_status,bk.pickup_at,bk.return_at,bk.drive_type,c.name customer_name,
                       c.mobile customer_mobile,v.make,v.model,b.address pickup_address
                FROM booking bk JOIN app_user c ON c.id=bk.customer_id JOIN vehicle v ON v.id=bk.vehicle_id
                JOIN branch b ON b.id=bk.pickup_branch_id WHERE bk.driver_id=? ORDER BY bk.pickup_at
                """, userId(principal));
    }

    @PutMapping("/drivers/trips/{id}/status")
    @PreAuthorize("hasRole('DRIVER')")
    public Map<String, Object> updateTripStatus(@PathVariable long id, @Valid @RequestBody TripStatus request,
                                                @AuthenticationPrincipal UserDetails principal) {
        Map<String, Object> booking = booking(id);
        if (!Objects.equals(number(booking, "driver_id"), userId(principal))) {
            throw new ResponseStatusException(FORBIDDEN, "This trip is not assigned to you");
        }
        if (!List.of("STARTED", "CUSTOMER_PICKED", "COMPLETED").contains(request.status())) {
            throw new ResponseStatusException(BAD_REQUEST, "Use Started, Customer Picked, or Completed");
        }
        String currentStatus = Objects.toString(booking.get("driver_trip_status"), "");
        String nextStatus = switch (currentStatus) {
            case "" -> "STARTED";
            case "STARTED" -> "CUSTOMER_PICKED";
            case "CUSTOMER_PICKED" -> "COMPLETED";
            default -> "";
        };
        if (!request.status().equals(nextStatus)) {
            throw new ResponseStatusException(BAD_REQUEST, "Trip updates must progress in order: Started, Customer Picked, Completed");
        }
        jdbc.update("UPDATE booking SET driver_trip_status=? WHERE id=?", request.status(), id);
        notifications.send(number(booking, "customer_id"), "Your driver updated trip status to " + request.status());
        return Map.of("bookingId", id, "tripStatus", request.status());
    }

    @GetMapping("/dashboard")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> dashboard(@AuthenticationPrincipal UserDetails principal) {
        String role = jdbc.queryForObject("SELECT role FROM app_user WHERE LOWER(email)=LOWER(?)",
                String.class, principal.getUsername());
        long userId = userId(principal);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role", role);
        switch (role) {
            case "CUSTOMER" -> {
                result.put("bookings", jdbc.queryForObject("SELECT COUNT(*) FROM booking WHERE customer_id=?", Integer.class, userId));
                result.put("activeBookings", jdbc.queryForObject("""
                        SELECT COUNT(*) FROM booking WHERE customer_id=? AND status IN
                        ('PENDING_VERIFICATION','CONFIRMED','PICKED_UP')
                        """, Integer.class, userId));
            }
            case "DRIVER" -> result.put("trips", jdbc.queryForList("""
                    SELECT id,status,pickup_at,return_at FROM booking WHERE driver_id=? ORDER BY pickup_at
                    """, userId));
            case "BRANCH_STAFF" -> {
                result.put("pendingDocuments", jdbc.queryForObject("SELECT COUNT(*) FROM customer_document WHERE status='PENDING'", Integer.class));
                result.put("activeRentals", jdbc.queryForObject("SELECT COUNT(*) FROM booking WHERE status='PICKED_UP'", Integer.class));
                result.put("bookings", jdbc.queryForObject("SELECT COUNT(*) FROM booking WHERE status IN ('PENDING_VERIFICATION','CONFIRMED','PICKED_UP')", Integer.class));
            }
            case "ADMIN", "FLEET_MANAGER" -> {
                result.put("revenue", jdbc.queryForObject("SELECT COALESCE(SUM(total_amount),0) FROM invoice", BigDecimal.class));
                result.put("activeRentals", jdbc.queryForObject("SELECT COUNT(*) FROM booking WHERE status='PICKED_UP'", Integer.class));
                result.put("lateRentals", jdbc.queryForObject("""
                        SELECT COUNT(*) FROM booking WHERE status='PICKED_UP' AND return_at<CURRENT_TIMESTAMP
                        """, Integer.class));
                int fleetSize = jdbc.queryForObject("SELECT COUNT(*) FROM vehicle WHERE enabled=TRUE", Integer.class);
                result.put("vehicles", fleetSize);
                result.put("pendingMaintenance", jdbc.queryForObject("""
                        SELECT COUNT(*) FROM maintenance m JOIN vehicle v ON v.id=m.vehicle_id
                        WHERE m.status='SCHEDULED' AND
                          ((m.due_date IS NOT NULL AND m.due_date<=CURRENT_DATE+7)
                            OR (m.due_km IS NOT NULL AND m.due_km<=v.mileage+1000))
                        """, Integer.class));
                result.put("fleetUsage", jdbc.queryForObject("""
                        SELECT CASE WHEN COUNT(DISTINCT v.id)=0 THEN 0
                            ELSE ROUND(100.0*COUNT(DISTINCT CASE WHEN bk.status='PICKED_UP' THEN v.id END)
                                /COUNT(DISTINCT v.id),1) END
                        FROM vehicle v LEFT JOIN booking bk ON bk.vehicle_id=v.id AND bk.status='PICKED_UP'
                        WHERE v.enabled=TRUE
                        """, BigDecimal.class));
                result.put("revenueByBranch", jdbc.queryForList("""
                        SELECT b.name branch,COALESCE(SUM(i.total_amount),0) revenue
                        FROM branch b LEFT JOIN booking bk ON bk.pickup_branch_id=b.id
                        LEFT JOIN invoice i ON i.booking_id=bk.id GROUP BY b.id,b.name ORDER BY revenue DESC
                        """));
                result.put("popularVehicles", jdbc.queryForList("""
                        SELECT v.make,v.model,COUNT(bk.id) rentals FROM vehicle v
                        LEFT JOIN booking bk ON bk.vehicle_id=v.id AND bk.status IN ('PICKED_UP','COMPLETED')
                        GROUP BY v.id,v.make,v.model
                        ORDER BY rentals DESC FETCH FIRST 5 ROWS ONLY
                        """));
            }
            default -> throw new ResponseStatusException(FORBIDDEN, "No dashboard exists for this role");
        }
        return result;
    }

    @GetMapping("/vehicles")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','BRANCH_STAFF')")
    public List<Map<String, Object>> vehicles() {
        return jdbc.queryForList("""
                SELECT v.*,b.name branch_name,c.name category_name,
                       v.daily_rate*c.daily_multiplier+c.daily_addon estimated_daily_rate FROM vehicle v
                JOIN branch b ON b.id=v.branch_id JOIN vehicle_category c ON c.category=v.category ORDER BY v.id
                """);
    }

    @PostMapping("/vehicles")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> addVehicle(@Valid @RequestBody VehicleRequest request) {
        one("SELECT id FROM branch WHERE id=? AND active=TRUE", request.branchId());
        one("SELECT category FROM vehicle_category WHERE category=? AND active=TRUE",
                request.category().toUpperCase(Locale.ROOT));
        jdbc.update("""
                INSERT INTO vehicle(registration_no,make,model,category,branch_id,daily_rate,transmission,mileage,image_url)
                VALUES (?,?,?,?,?,?,?,?,?)
                """, request.registrationNo(), request.make(), request.model(), request.category().toUpperCase(),
                request.branchId(), request.dailyRate(), request.transmission().toUpperCase(),
                request.mileage(), request.imageUrl());
        return Map.of("message", "Vehicle added to fleet");
    }

    @PutMapping("/vehicles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> editVehicle(@PathVariable long id, @Valid @RequestBody VehicleRequest request) {
        one("SELECT id FROM branch WHERE id=? AND active=TRUE", request.branchId());
        one("SELECT category FROM vehicle_category WHERE category=? AND active=TRUE",
                request.category().toUpperCase(Locale.ROOT));
        if (jdbc.update("""
                UPDATE vehicle SET registration_no=?,make=?,model=?,category=?,branch_id=?,daily_rate=?,
                    transmission=?,mileage=?,image_url=? WHERE id=?
                """, request.registrationNo(), request.make(), request.model(), request.category().toUpperCase(),
                request.branchId(), request.dailyRate(), request.transmission().toUpperCase(),
                request.mileage(), request.imageUrl(), id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Vehicle was not found");
        }
        return Map.of("message", "Vehicle updated");
    }

    @DeleteMapping("/vehicles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> disableVehicle(@PathVariable long id) {
        if (jdbc.update("UPDATE vehicle SET enabled=FALSE,status='DISABLED' WHERE id=?", id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Vehicle was not found");
        }
        return Map.of("message", "Vehicle disabled");
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> users() {
        return jdbc.queryForList("""
                SELECT id,name,email,mobile,role,status,blacklisted FROM app_user ORDER BY id
                """);
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(CREATED)
    public Map<String, Object> addUser(@Valid @RequestBody UserRequest request) {
        try {
            jdbc.update("""
                    INSERT INTO app_user(name,email,mobile,password_hash,role,birth_date,cnic,license_expiry)
                    VALUES (?,?,?,?,?,?,?,?)
                    """, request.name(), request.email().trim().toLowerCase(), request.mobile(),
                    passwordEncoder.encode(request.password()),
                    request.role().toUpperCase(), request.birthDate(), request.cnic(), request.licenseExpiry());
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "An account with this email already exists");
        }
        return Map.of("message", "User account created");
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> setUserStatus(@PathVariable long id, @Valid @RequestBody UserStatus request) {
        if (jdbc.update("UPDATE app_user SET status=?,blacklisted=? WHERE id=?",
                request.active() ? "ACTIVE" : "DISABLED", request.blacklisted(), id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "User was not found");
        }
        return Map.of("message", "Account updated");
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    public List<Map<String, Object>> customers() {
        return jdbc.queryForList("""
                SELECT id,name,email,mobile,status,blacklisted FROM app_user
                WHERE role='CUSTOMER' ORDER BY name
                """);
    }

    @PatchMapping("/customers/{id}/blacklist")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    public Map<String, Object> blacklistCustomer(@PathVariable long id,
                                                  @Valid @RequestBody BlacklistRequest request) {
        if (jdbc.update("""
                UPDATE app_user SET blacklisted=? WHERE id=? AND role='CUSTOMER'
                """, request.blacklisted(), id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Customer was not found");
        }
        return Map.of("blacklisted", request.blacklisted());
    }

    @PostMapping("/branches")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> addBranch(@Valid @RequestBody BranchRequest request) {
        jdbc.update("INSERT INTO branch(name,city,address) VALUES (?,?,?)", request.name(), request.city(), request.address());
        return Map.of("message", "Branch added");
    }

    @PutMapping("/branches/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> updateBranch(@PathVariable long id, @Valid @RequestBody BranchRequest request) {
        if (jdbc.update("UPDATE branch SET name=?,city=?,address=? WHERE id=?",
                request.name(), request.city(), request.address(), id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Branch was not found");
        }
        return Map.of("message", "Branch updated");
    }

    @GetMapping("/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','BRANCH_STAFF')")
    public List<Map<String, Object>> maintenance() {
        return jdbc.queryForList("""
                SELECT m.*,v.registration_no,v.make,v.model,v.mileage FROM maintenance m
                JOIN vehicle v ON v.id=m.vehicle_id ORDER BY CASE WHEN m.status='SCHEDULED' THEN 0 ELSE 1 END,m.due_date
                """);
    }

    @PostMapping("/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @Transactional
    public Map<String, Object> scheduleMaintenance(@Valid @RequestBody MaintenanceRequest request) {
        one("SELECT id FROM vehicle WHERE id=?", request.vehicleId());
        jdbc.update("""
                INSERT INTO maintenance(vehicle_id,description,due_date,due_km)
                VALUES (?,?,?,?)
                """, request.vehicleId(), request.description(), request.dueDate(), request.dueKm());
        refreshVehicleStatus(request.vehicleId());
        return Map.of("message", "Maintenance schedule saved");
    }

    @PostMapping("/maintenance/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','BRANCH_STAFF')")
    @Transactional
    public Map<String, Object> completeMaintenance(@PathVariable long id,
                                                   @Valid @RequestBody MaintenanceCompletion request) {
        Map<String, Object> record = one("SELECT vehicle_id FROM maintenance WHERE id=?", id);
        jdbc.update("""
                UPDATE maintenance SET status='COMPLETED',cost=?,completed_at=CURRENT_TIMESTAMP WHERE id=?
                """, request.cost(), id);
        long vehicleId = number(record, "vehicle_id");
        refreshVehicleStatus(vehicleId);
        return Map.of("message", "Service recorded");
    }

    @GetMapping("/notifications")
    public List<Map<String, Object>> notifications(@AuthenticationPrincipal UserDetails principal) {
        return jdbc.queryForList("""
                SELECT id,message,created_at,is_read FROM notification WHERE user_id=? ORDER BY created_at DESC
                """, userId(principal));
    }

    @PostMapping("/feedback")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> feedback(@AuthenticationPrincipal UserDetails principal,
                                        @Valid @RequestBody FeedbackRequest request) {
        Map<String, Object> booking = booking(request.bookingId());
        if (number(booking, "customer_id") != userId(principal)
                || !"COMPLETED".equals(string(booking, "status"))) {
            throw new ResponseStatusException(BAD_REQUEST, "Feedback is available for your completed rentals");
        }
        jdbc.update("INSERT INTO feedback(booking_id,customer_id,rating,comment) VALUES (?,?,?,?)",
                request.bookingId(), userId(principal), request.rating(), request.comment());
        return Map.of("message", "Thank you for your feedback");
    }

    @PostMapping("/complaints")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> complaint(@AuthenticationPrincipal UserDetails principal,
                                         @Valid @RequestBody ComplaintRequest request) {
        long customerId = userId(principal);
        if (request.bookingId() != null) {
            Map<String, Object> booking = booking(request.bookingId());
            if (number(booking, "customer_id") != customerId) {
                throw new ResponseStatusException(FORBIDDEN, "You can only report a booking from your own account");
            }
        }
        jdbc.update("INSERT INTO complaint(customer_id,booking_id,subject,description) VALUES (?,?,?,?)",
                customerId, request.bookingId(), request.subject(), request.description());
        notifications.send(firstUserId("BRANCH_STAFF"), "A new customer complaint needs attention.");
        return Map.of("message", "Complaint submitted");
    }

    @GetMapping("/complaints")
    public List<Map<String, Object>> complaints(@AuthenticationPrincipal UserDetails principal) {
        String role = jdbc.queryForObject("SELECT role FROM app_user WHERE LOWER(email)=LOWER(?)",
                String.class, principal.getUsername());
        if ("CUSTOMER".equals(role)) {
            return jdbc.queryForList("SELECT * FROM complaint WHERE customer_id=? ORDER BY created_at DESC",
                    userId(principal));
        }
        if (!Set.of("BRANCH_STAFF", "ADMIN", "FLEET_MANAGER").contains(role)) {
            throw new ResponseStatusException(FORBIDDEN, "You cannot view complaints");
        }
        return jdbc.queryForList("""
                SELECT c.*,u.name customer_name FROM complaint c JOIN app_user u ON u.id=c.customer_id
                ORDER BY c.created_at DESC
                """);
    }

    @PatchMapping("/complaints/{id}")
    @PreAuthorize("hasAnyRole('BRANCH_STAFF','ADMIN')")
    public Map<String, Object> resolveComplaint(@PathVariable long id, @Valid @RequestBody ComplaintResolution request) {
        if (jdbc.update("UPDATE complaint SET status='RESOLVED',resolution=? WHERE id=?",
                request.resolution(), id) == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Complaint was not found");
        }
        return Map.of("status", "RESOLVED");
    }

    @GetMapping("/reports/export")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    public ResponseEntity<String> exportReport() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT b.name branch,COUNT(DISTINCT bk.id) bookings,COALESCE(SUM(i.total_amount),0) revenue,
                       COALESCE(SUM(i.late_charge),0) late_fines,COALESCE(SUM(i.damage_charge),0) damage_charges,
                       COUNT(DISTINCT CASE WHEN bk.status='PICKED_UP' THEN bk.vehicle_id END) active_vehicles
                FROM branch b LEFT JOIN booking bk ON bk.pickup_branch_id=b.id
                LEFT JOIN invoice i ON i.booking_id=bk.id GROUP BY b.name ORDER BY b.name
                """);
        StringBuilder csv = new StringBuilder("branch,bookings,revenue,late_fines,damage_charges,active_vehicles\n");
        for (Map<String, Object> row : rows) {
            csv.append(csvValue(row.get("branch"))).append(',').append(row.get("bookings")).append(',')
                    .append(row.get("revenue")).append(',').append(row.get("late_fines")).append(',')
                    .append(row.get("damage_charges")).append(',').append(row.get("active_vehicles")).append('\n');
        }
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=driveeasy-branch-report.csv")
                .body(csv.toString());
    }

    private void saveInspection(long bookingId, String type, InspectionRequest request) {
        if (request.photos().isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "At least one condition photo is required");
        }
        jdbc.update("""
                INSERT INTO inspection(booking_id,type,fuel_level,odometer,damage_notes,photo_names)
                VALUES (?,?,?,?,?,?)
                """, bookingId, type, request.fuelLevel(), request.odometer(), request.damageNotes(),
                String.join(",", request.photos()));
    }

    private InspectionRequest inspectionRequest(int fuelLevel, int odometer, String damageNotes,
                                                 BigDecimal damageCharge, List<MultipartFile> photos,
                                                 String paymentMethod) {
        List<String> storedPhotos = photos == null ? List.of()
                : photos.stream().filter(photo -> !photo.isEmpty()).map(documentStorage::store).toList();
        return new InspectionRequest(fuelLevel, odometer, damageNotes, damageCharge,
                storedPhotos, paymentMethod);
    }

    private void refreshVehicleStatus(long vehicleId) {
        Map<String, Object> vehicle = one("SELECT mileage FROM vehicle WHERE id=?", vehicleId);
        int activeRentals = jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking WHERE vehicle_id=? AND status='PICKED_UP'
                """, Integer.class, vehicleId);
        int dueMaintenance = jdbc.queryForObject("""
                SELECT COUNT(*) FROM maintenance WHERE vehicle_id=? AND status='SCHEDULED'
                    AND ((due_date IS NOT NULL AND due_date<=CURRENT_DATE)
                      OR (due_km IS NOT NULL AND due_km<=?))
                """, Integer.class, vehicleId, intValue(vehicle, "mileage"));
        int bookedVehicles = jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking WHERE vehicle_id=?
                    AND status IN ('PENDING_VERIFICATION','CONFIRMED')
                    AND return_at>CURRENT_TIMESTAMP
                """, Integer.class, vehicleId);
        String status = activeRentals > 0 ? "RENTED"
                : dueMaintenance > 0 ? "UNDER_MAINTENANCE"
                : bookedVehicles > 0 ? "BOOKED" : "AVAILABLE";
        jdbc.update("UPDATE vehicle SET status=? WHERE id=?", status, vehicleId);
    }

    private Map<String, Object> booking(long id) {
        return one("SELECT * FROM booking WHERE id=?", id);
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> results = jdbc.queryForList(sql, args);
        if (results.isEmpty()) throw new ResponseStatusException(NOT_FOUND, "Requested record was not found");
        return results.get(0);
    }

    private long userId(UserDetails principal) {
        return jdbc.queryForObject("SELECT id FROM app_user WHERE LOWER(email)=LOWER(?)",
                Long.class, principal.getUsername());
    }

    private long firstUserId(String role) {
        return jdbc.queryForObject("SELECT id FROM app_user WHERE role=? ORDER BY id FETCH FIRST 1 ROW ONLY",
                Long.class, role);
    }

    private long number(Map<String, Object> row, String name) {
        Object value = row.get(name);
        if (value instanceof Number number) return number.longValue();
        return Long.parseLong(value.toString());
    }

    private int intValue(Map<String, Object> row, String name) {
        return Math.toIntExact(number(row, name));
    }

    private BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal amount) return amount;
        return new BigDecimal(value.toString());
    }

    private LocalDate dateValue(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDate date) return date;
        return LocalDate.parse(value.toString());
    }

    private String string(Map<String, Object> row, String name) {
        return Objects.toString(row.get(name), "");
    }

    private LocalDateTime dateTime(String value) {
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ex) {
            try {
                return java.time.OffsetDateTime.parse(value)
                        .atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
            } catch (DateTimeParseException parseException) {
                throw new ResponseStatusException(BAD_REQUEST, "Date and time must use ISO local format");
            }
        }
    }

    private LocalDateTime dateTime(Object value) {
        if (value instanceof Timestamp timestamp) return timestamp.toLocalDateTime();
        if (value instanceof LocalDateTime localDateTime) return localDateTime;
        if (value == null) throw new IllegalArgumentException("A date and time value is required");
        return dateTime(value.toString().replace(' ', 'T'));
    }

    private void validateDates(LocalDateTime pickup, LocalDateTime returning) {
        if (!pickup.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(BAD_REQUEST, "Pickup time must be in the future");
        }

        if (!returning.isAfter(pickup)) {
            throw new ResponseStatusException(BAD_REQUEST, "Return must be after pickup");
        }
    }

    private long daysBetween(LocalDateTime pickup, LocalDateTime returning) {
        return Math.max(1, (long) Math.ceil(Duration.between(pickup, returning).toMinutes() / 1440.0));
    }

    private String csvValue(Object value) {
        String text = Objects.toString(value, "");
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    public record ReviewRequest(boolean approved, String reason) {}
    public record BookingRequest(@Positive long vehicleId, @Positive long pickupBranchId,
                                 @Positive long returnBranchId, @NotBlank String pickupAt,
                                 @NotBlank String returnAt, @NotBlank @Pattern(regexp = "(?i)SELF_DRIVE|WITH_DRIVER") String driveType,
                                 BigDecimal deposit, @NotBlank @Pattern(regexp = "(?i)CARD|JAZZCASH|EASYPAISA|CASH") String paymentMethod) {}
    public record DateChangeRequest(@NotBlank String pickupAt, @NotBlank String returnAt) {}
    public record InspectionRequest(@Min(0) @Max(100) int fuelLevel, @PositiveOrZero int odometer,
                                    String damageNotes, BigDecimal damageCharge,
                                    List<String> photos, @Pattern(regexp = "(?i)CARD|JAZZCASH|EASYPAISA|CASH") String paymentMethod) {
        public InspectionRequest {
            photos = photos == null ? List.of() : List.copyOf(photos);
            damageNotes = damageNotes == null ? "" : damageNotes;
            paymentMethod = paymentMethod == null ? "CASH" : paymentMethod;
        }
    }
    public record DriverAssignment(@Positive long driverId) {}
    public record TripStatus(@NotBlank String status) {}
    public record VehicleRequest(@NotBlank String registrationNo, @NotBlank String make, @NotBlank String model,
                                 @NotBlank @Pattern(regexp = "(?i)[A-Z][A-Z0-9_]{1,29}") String category,
                                 @Positive long branchId, @Positive BigDecimal dailyRate,
                                 @Pattern(regexp = "(?i)MANUAL|AUTOMATIC") String transmission,
                                 @PositiveOrZero int mileage, String imageUrl) {}
    public record CategoryRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]{1,29}") String category,
            @NotBlank String name,
            @NotNull @jakarta.validation.constraints.DecimalMin("0.001") BigDecimal dailyMultiplier,
            @NotNull @jakarta.validation.constraints.DecimalMin("0.00") BigDecimal dailyAddon,
            boolean active) {}
    public record UserStatus(boolean active, boolean blacklisted) {}
    public record BlacklistRequest(boolean blacklisted) {}
    public record UserRequest(@NotBlank String name, @NotBlank @jakarta.validation.constraints.Email String email,
                              @NotBlank String mobile, @NotBlank @Pattern(regexp = ".{8,}") String password,
                              @NotBlank @Pattern(regexp = "(?i)CUSTOMER|BRANCH_STAFF|DRIVER|FLEET_MANAGER|ADMIN") String role,
                              LocalDate birthDate, String cnic, LocalDate licenseExpiry) {}
    public record BranchRequest(@NotBlank String name, @NotBlank String city, @NotBlank String address) {}
    public record MaintenanceRequest(@Positive long vehicleId, @NotBlank String description,
                                     LocalDate dueDate, @Positive Integer dueKm) {}
    public record MaintenanceCompletion(@PositiveOrZero BigDecimal cost) {}
    public record FeedbackRequest(@Positive long bookingId, @Min(1) @Max(5) int rating, String comment) {}
    public record ComplaintRequest(Long bookingId, @NotBlank String subject, @NotBlank String description) {}
    public record ComplaintResolution(@NotBlank String resolution) {}
}
