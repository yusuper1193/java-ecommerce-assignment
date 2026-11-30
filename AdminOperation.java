import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contains all operations related to the admin.
 * Follows the Singleton pattern and persists admin records in data/users.txt.
 */
public class AdminOperation {

    private static final Path USER_FILE = Paths.get("data-sample", "users.csv");
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd-MM-yyyy_HH:mm:ss");

    // Default admin credentials (ensure password meets validation: >= 5 chars, letter + digit)
    private static final String DEFAULT_ADMIN_ID = "u_9000000001";
    private static final String DEFAULT_ADMIN_NAME = "admin_user";
    private static final String DEFAULT_ADMIN_RAW_PASSWORD = "admin123";

    private static final Pattern FIELD_PATTERN =
            Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"");

    private static AdminOperation instance;

    private final Map<String, Admin> cache = new HashMap<>();
    private final Set<String> seenIds = new HashSet<>();

    private AdminOperation() {
    }

    /**
     * Returns the single instance of AdminOperation.
     *
     * @return AdminOperation instance
     */
    public static synchronized AdminOperation getInstance() {
        if (instance == null) {
            instance = new AdminOperation();
        }
        return instance;
    }

    /**
     * Creates a default admin account in data/users.txt if no admin exists yet.
     * Safe to call multiple times at startup without duplicating records or throwing.
     */
    public void registerAdmin() {
        try {
            List<String> lines = readLines();
            Set<String> fileIds = new HashSet<>();

            for (String line : lines) {
                Map<String, String> record = parseRecord(line);
                if (record == null) {
                    continue;
                }
                String role = record.get("user_role");
                String id = record.get("user_id");
                String name = record.get("user_name");

                if (id != null) {
                    fileIds.add(id);
                }
                // An admin account already exists (or default admin is already present)
                if ("admin".equals(role) || DEFAULT_ADMIN_NAME.equals(name)) {
                    Admin existing = toAdmin(record);
                    if (existing != null) {
                        cache.put(existing.getUserId(), existing);
                        seenIds.add(existing.getUserId());
                    }
                    return;
                }
            }

            String adminId = chooseAdminId(fileIds);
            String registerTime = LocalDateTime.now().format(TIME_FORMAT);

            // Store password encrypted if UserOperation is already available in the project
            String storedPassword = encryptIfAvailable(DEFAULT_ADMIN_RAW_PASSWORD);

            Admin admin = new Admin(adminId, DEFAULT_ADMIN_NAME, storedPassword,
                    registerTime, "admin");

            lines.add(admin.toString());
            writeLines(lines);

            cache.put(admin.getUserId(), admin);
            seenIds.add(admin.getUserId());
        } catch (IOException | IllegalArgumentException e) {
            // Keep operation safe so it never causes an unhandled runtime crash
        }
    }

    /**
     * Retrieves a cached or persisted Admin by ID if present.
     *
     * @param adminId The admin's user ID
     * @return Admin instance or null if not found
     */
    public Admin getAdminById(String adminId) {
        if (adminId == null) {
            return null;
        }
        if (cache.containsKey(adminId)) {
            return cache.get(adminId);
        }
        try {
            for (String line : readLines()) {
                Map<String, String> record = parseRecord(line);
                if (record != null
                        && adminId.equals(record.get("user_id"))
                        && "admin".equals(record.get("user_role"))) {
                    Admin admin = toAdmin(record);
                    if (admin != null) {
                        cache.put(adminId, admin);
                        seenIds.add(adminId);
                    }
                    return admin;
                }
            }
        } catch (IOException e) {
            return null;
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private String chooseAdminId(Set<String> fileIds) {
        if (!fileIds.contains(DEFAULT_ADMIN_ID) && !seenIds.contains(DEFAULT_ADMIN_ID)) {
            return DEFAULT_ADMIN_ID;
        }
        long candidate = 9000000002L;
        while (candidate <= 9999999999L) {
            String id = String.format("u_%010d", candidate++);
            if (!fileIds.contains(id) && !seenIds.contains(id)) {
                return id;
            }
        }
        throw new IllegalStateException("No available admin ID in range");
    }

    private String encryptIfAvailable(String plainPassword) {
        try {
            Class<?> userOpClass = Class.forName("UserOperation");
            Object opInstance = userOpClass.getMethod("getInstance").invoke(null);
            Object encrypted = userOpClass
                    .getMethod("encryptPassword", String.class)
                    .invoke(opInstance, plainPassword);
            if (encrypted instanceof String) {
                return (String) encrypted;
            }
        } catch (ReflectiveOperationException ignored) {
            // Fallback if UserOperation is not compiled yet
        }
        return plainPassword;
    }

    private List<String> readLines() throws IOException {
        if (!Files.exists(USER_FILE)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Files.readAllLines(USER_FILE, StandardCharsets.UTF_8));
    }

    private void writeLines(List<String> lines) throws IOException {
        Path parent = USER_FILE.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(USER_FILE, lines, StandardCharsets.UTF_8);
    }

    private Map<String, String> parseRecord(String line) {
        if (line == null) {
            return null;
        }
        Matcher matcher = FIELD_PATTERN.matcher(line);
        Map<String, String> record = new HashMap<>();
        while (matcher.find()) {
            record.put(matcher.group(1), matcher.group(2));
        }
        return record.containsKey("user_id") ? record : null;
    }

    private Admin toAdmin(Map<String, String> record) {
        String id = record.get("user_id");
        String name = record.getOrDefault("user_name", "");
        String password = record.getOrDefault("user_password", "");
        String registerTime = record.getOrDefault("user_register_time",
                LocalDateTime.now().format(TIME_FORMAT));

        Admin existing = cache.get(id);
        if (existing != null) {
            existing.setUserName(name);
            existing.setUserPassword(password);
            return existing;
        }
        try {
            return new Admin(id, name, password, registerTime, "admin");
        } catch (IllegalArgumentException e) {
            // ID already registered in User.usedIds by another instance
            return null;
        }
    }
}