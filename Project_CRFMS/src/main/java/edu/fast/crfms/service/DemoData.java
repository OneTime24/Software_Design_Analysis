package edu.fast.crfms.service;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class DemoData implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public DemoData(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class) > 0) return;

        addUser("DriveEasy Admin", "admin@driveeasy.pk", "03000000001", "ADMIN", null, null, null);
        addUser("Ayesha Staff", "staff@driveeasy.pk", "03000000002", "BRANCH_STAFF", null, null, null);
        addUser("Hamza Fleet", "fleet@driveeasy.pk", "03000000003", "FLEET_MANAGER", null, null, null);
        addUser("Bilal Driver", "driver@driveeasy.pk", "03000000004", "DRIVER", null, null, null);
        long customerId = addUser("Sara Customer", "customer@driveeasy.pk", "03000000005", "CUSTOMER",
                LocalDate.now().minusYears(25), "35202-1234567-8", LocalDate.now().plusYears(2));

        List<Object[]> branches = List.of(
                new Object[]{"Lahore Central", "Lahore", "Gulberg III, Lahore"},
                new Object[]{"Lahore Airport", "Lahore", "Airport Road, Lahore"},
                new Object[]{"Lahore DHA", "Lahore", "DHA Phase 5, Lahore"},
                new Object[]{"Islamabad Blue Area", "Islamabad", "Blue Area, Islamabad"},
                new Object[]{"Islamabad F-7", "Islamabad", "F-7 Markaz, Islamabad"},
                new Object[]{"Karachi Clifton", "Karachi", "Clifton Block 5, Karachi"},
                new Object[]{"Karachi Airport", "Karachi", "Jinnah International Airport, Karachi"},
                new Object[]{"Karachi Gulshan", "Karachi", "Gulshan-e-Iqbal, Karachi"}
        );
        for (Object[] branch : branches) {
            jdbc.update("INSERT INTO branch(name,city,address) VALUES (?,?,?)", branch);
        }
        long lahore = branchId("Lahore Central");
        long lahoreAirport = branchId("Lahore Airport");
        long lahoreDha = branchId("Lahore DHA");
        long islamabad = branchId("Islamabad Blue Area");
        long islamabadF7 = branchId("Islamabad F-7");
        long karachi = branchId("Karachi Clifton");
        long karachiAirport = branchId("Karachi Airport");
        long karachiGulshan = branchId("Karachi Gulshan");
        addVehicle("LEA-101", "Toyota", "Corolla", "SEDAN", lahore, 9500, "AUTOMATIC", 24000,
                "https://images.unsplash.com/photo-1621007947382-bb3c3994e3fb?auto=format&fit=crop&w=1200&q=80");
        addVehicle("LEA-102", "Honda", "Civic", "SEDAN", lahore, 11000, "AUTOMATIC", 18000,
                "https://images.unsplash.com/photo-1590362891991-f776e747a588?auto=format&fit=crop&w=1200&q=80");
        addVehicle("ISB-201", "Kia", "Sportage", "SUV", islamabad, 14500, "AUTOMATIC", 12000,
                "https://images.unsplash.com/photo-1519641471654-76ce0107ad1b?auto=format&fit=crop&w=1200&q=80");
        addVehicle("KHI-301", "Suzuki", "Cultus", "ECONOMY", karachi, 6500, "MANUAL", 32000,
                "https://images.unsplash.com/photo-1533473359331-0135ef1b58bf?auto=format&fit=crop&w=1200&q=80");
        addVehicle("LEA-103", "Toyota", "Hiace", "VAN", lahore, 17000, "MANUAL", 38000,
                "https://images.unsplash.com/photo-1549317661-bd32c8ce0db2?auto=format&fit=crop&w=1200&q=80");
        addVehicle("ISB-202", "Mercedes", "C-Class", "LUXURY", islamabad, 26000, "AUTOMATIC", 8000,
                "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?auto=format&fit=crop&w=1200&q=80");
        addVehicle("LHE-104", "Hyundai", "Tucson", "SUV", lahoreAirport, 15000, "AUTOMATIC", 16000,
                "https://images.unsplash.com/photo-1519641471654-76ce0107ad1b?auto=format&fit=crop&w=1200&q=80");
        addVehicle("LHE-105", "Suzuki", "Alto", "ECONOMY", lahoreDha, 5500, "MANUAL", 21000,
                "https://images.unsplash.com/photo-1533473359331-0135ef1b58bf?auto=format&fit=crop&w=1200&q=80");
        addVehicle("ISB-203", "Toyota", "Hiace", "VAN", islamabadF7, 18000, "MANUAL", 28000,
                "https://images.unsplash.com/photo-1549317661-bd32c8ce0db2?auto=format&fit=crop&w=1200&q=80");
        addVehicle("KHI-302", "Honda", "City", "SEDAN", karachiAirport, 9000, "AUTOMATIC", 17000,
                "https://images.unsplash.com/photo-1590362891991-f776e747a588?auto=format&fit=crop&w=1200&q=80");
        addVehicle("KHI-303", "Suzuki", "Swift", "ECONOMY", karachiGulshan, 7000, "AUTOMATIC", 19000,
                "https://images.unsplash.com/photo-1533473359331-0135ef1b58bf?auto=format&fit=crop&w=1200&q=80");
        jdbc.update("""
                INSERT INTO customer_document(customer_id,cnic_front_name,cnic_back_name,license_name,status)
                VALUES (?,?,?,?, 'APPROVED')
                """, customerId, "sample-cnic-front.jpg", "sample-cnic-back.jpg", "sample-license.jpg");
        jdbc.update("""
                INSERT INTO maintenance(vehicle_id,description,due_date,due_km,status)
                SELECT id,'Routine oil and filter service',?,mileage+1500,'SCHEDULED'
                FROM vehicle WHERE registration_no='ISB-201'
                """, LocalDate.now().plusDays(10));
        jdbc.update("""
                INSERT INTO maintenance(vehicle_id,description,due_date,due_km,status)
                SELECT id,'Brake inspection',?,mileage+500,'SCHEDULED'
                FROM vehicle WHERE registration_no='KHI-301'
                """, LocalDate.now().plusDays(25));
    }

    private long addUser(String name, String email, String mobile, String role, LocalDate birthday,
                         String cnic, LocalDate licenseExpiry) {
        jdbc.update("""
                INSERT INTO app_user(name,email,mobile,password_hash,role,birth_date,cnic,license_expiry)
                VALUES (?,?,?,?,?,?,?,?)
                """, name, email, mobile, passwordEncoder.encode("DriveEasy123!"), role,
                birthday, cnic, licenseExpiry);
        return jdbc.queryForObject("SELECT id FROM app_user WHERE email=?", Long.class, email);
    }

    private long branchId(String name) {
        return jdbc.queryForObject("SELECT id FROM branch WHERE name=?", Long.class, name);
    }

    private void addVehicle(String registration, String make, String model, String category, long branch,
                            int rate, String transmission, int mileage, String imageUrl) {
        jdbc.update("""
                INSERT INTO vehicle(registration_no,make,model,category,branch_id,daily_rate,transmission,
                                    mileage,image_url)
                VALUES (?,?,?,?,?,?,?,?,?)
                """, registration, make, model, category, branch, rate, transmission, mileage, imageUrl);
    }
}
