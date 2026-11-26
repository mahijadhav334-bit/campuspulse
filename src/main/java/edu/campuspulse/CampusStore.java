package edu.campuspulse;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

final class CampusStore {
    private static final Logger LOG = Logger.getLogger(CampusStore.class.getName());
    private static final Set<String> COLLECTIONS =
            Set.of("students", "faculty", "courses", "resources", "events", "bookings");
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ObjectMapper json = new ObjectMapper();
    private final String jdbcUrl;

    CampusStore() throws IOException, SQLException {
        this(Path.of(System.getenv().getOrDefault("CAMPUS_DB", "data/campuspulse.db")));
    }

    CampusStore(Path configuredPath) throws IOException, SQLException {
        Path databasePath = configuredPath.toAbsolutePath();
        Path parent = databasePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        jdbcUrl = "jdbc:sqlite:" + databasePath;
        initialize();
    }

    List<Map<String, Object>> list(String collection) throws SQLException, IOException {
        requireCollection(collection);
        String table = collection.equals("bookings") ? "bookings" : "items";
        String sql = collection.equals("bookings")
                ? "SELECT payload FROM bookings ORDER BY booking_date, start_time"
                : "SELECT payload FROM items WHERE collection = ? ORDER BY name COLLATE NOCASE";
        List<Map<String, Object>> result = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (table.equals("items")) {
                statement.setString(1, collection);
            }
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(json.readValue(rows.getString(1), MAP_TYPE));
                }
            }
        }
        return result;
    }

    synchronized Map<String, Object> create(String collection, Map<String, Object> input)
            throws SQLException, IOException {
        requireCollection(collection);
        Map<String, Object> record = normalize(input, null, collection);
        if (collection.equals("bookings")) {
            writeBooking(record, false);
        } else {
            try (Connection connection = open();
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT INTO items(collection, id, name, payload) VALUES(?, ?, ?, ?)")) {
                statement.setString(1, collection);
                statement.setString(2, (String) record.get("id"));
                statement.setString(3, (String) record.get("name"));
                statement.setString(4, json.writeValueAsString(record));
                statement.executeUpdate();
            }
        }
        return record;
    }

    synchronized Map<String, Object> update(String collection, String id, Map<String, Object> input)
            throws SQLException, IOException {
        requireCollection(collection);
        Map<String, Object> current = find(collection, id);
        if (current == null) {
            throw new RecordNotFoundException("That campus record no longer exists.");
        }
        Map<String, Object> merged = new LinkedHashMap<>(current);
        merged.putAll(input);
        Map<String, Object> record = normalize(merged, id, collection);

        if (collection.equals("bookings")) {
            writeBooking(record, true);
        } else {
            try (Connection connection = open();
                 PreparedStatement statement = connection.prepareStatement(
                         "UPDATE items SET name = ?, payload = ? WHERE collection = ? AND id = ?")) {
                statement.setString(1, (String) record.get("name"));
                statement.setString(2, json.writeValueAsString(record));
                statement.setString(3, collection);
                statement.setString(4, id);
                if (statement.executeUpdate() == 0) {
                    throw new RecordNotFoundException("That campus record no longer exists.");
                }
            }
        }
        return record;
    }

    synchronized boolean delete(String collection, String id) throws SQLException {
        requireCollection(collection);
        if (collection.equals("resources") && hasUpcomingBookings(id)) {
            throw new ResourceInUseException("Cancel upcoming reservations before removing this space.");
        }
        String sql = collection.equals("bookings")
                ? "DELETE FROM bookings WHERE id = ?"
                : "DELETE FROM items WHERE collection = ? AND id = ?";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (collection.equals("bookings")) {
                statement.setString(1, id);
            } else {
                statement.setString(1, collection);
                statement.setString(2, id);
            }
            return statement.executeUpdate() > 0;
        }
    }

    private boolean hasUpcomingBookings(String resourceId) throws SQLException {
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT 1 FROM bookings
                     WHERE resource_id = ?
                       AND (booking_date > ? OR (booking_date = ? AND end_time > ?))
                       AND status <> 'Cancelled'
                     LIMIT 1
                     """)) {
            statement.setString(1, resourceId);
            statement.setString(2, LocalDate.now().toString());
            statement.setString(3, LocalDate.now().toString());
            statement.setString(4, LocalTime.now().toString());
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private Map<String, Object> find(String collection, String id) throws SQLException, IOException {
        String sql = collection.equals("bookings")
                ? "SELECT payload FROM bookings WHERE id = ?"
                : "SELECT payload FROM items WHERE collection = ? AND id = ?";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (collection.equals("bookings")) {
                statement.setString(1, id);
            } else {
                statement.setString(1, collection);
                statement.setString(2, id);
            }
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? json.readValue(row.getString(1), MAP_TYPE) : null;
            }
        }
    }

    private void writeBooking(Map<String, Object> record, boolean update) throws SQLException, IOException {
        BookingSlot requested = bookingSlot(record);
        String id = (String) record.get("id");
        Map<String, Object> resource = find("resources", requested.resourceId());
        if (resource == null) {
            throw new IllegalArgumentException("Choose a space from the campus directory.");
        }
        if (!"Cancelled".equalsIgnoreCase(String.valueOf(record.get("status")))
                && "Closed".equalsIgnoreCase(String.valueOf(resource.get("status")))) {
            throw new IllegalArgumentException("That space is currently closed.");
        }
        String conflictSql = """
                SELECT 1 FROM bookings
                WHERE resource_id = ? AND booking_date = ? AND status <> 'Cancelled' AND id <> ?
                  AND start_time < ? AND end_time > ?
                LIMIT 1
                """;
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                if (!"Cancelled".equalsIgnoreCase(String.valueOf(record.get("status")))) {
                    try (PreparedStatement conflict = connection.prepareStatement(conflictSql)) {
                        conflict.setString(1, requested.resourceId());
                        conflict.setString(2, requested.date().toString());
                        conflict.setString(3, id);
                        conflict.setString(4, requested.end().toString());
                        conflict.setString(5, requested.start().toString());
                        try (ResultSet result = conflict.executeQuery()) {
                            if (result.next()) {
                                throw new BookingConflictException(
                                        "That space is already booked for part of this time. Try another slot.");
                            }
                        }
                    }
                }

                String sql = update
                        ? """
                          UPDATE bookings SET resource_id = ?, booking_date = ?, start_time = ?,
                            end_time = ?, status = ?, payload = ? WHERE id = ?
                          """
                        : """
                          INSERT INTO bookings(resource_id, booking_date, start_time, end_time, status, payload, id)
                            VALUES(?, ?, ?, ?, ?, ?, ?)
                          """;
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setString(1, requested.resourceId());
                    statement.setString(2, requested.date().toString());
                    statement.setString(3, requested.start().toString());
                    statement.setString(4, requested.end().toString());
                    statement.setString(5, String.valueOf(record.getOrDefault("status", "Confirmed")));
                    statement.setString(6, json.writeValueAsString(record));
                    statement.setString(7, id);
                    if (statement.executeUpdate() == 0) {
                        throw new RecordNotFoundException("That booking no longer exists.");
                    }
                }
                connection.commit();
            } catch (SQLException | IOException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private BookingSlot bookingSlot(Map<String, Object> record) {
        try {
            return new BookingSlot(
                    String.valueOf(record.getOrDefault("resourceId", "")),
                    LocalDate.parse(String.valueOf(record.getOrDefault("date", ""))),
                    LocalTime.parse(String.valueOf(record.getOrDefault("startTime", ""))),
                    LocalTime.parse(String.valueOf(record.getOrDefault("endTime", ""))));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Choose a resource and a valid date and time range.");
        }
    }

    private Map<String, Object> normalize(Map<String, Object> input, String existingId, String collection) {
        Map<String, Object> record = new LinkedHashMap<>(input);
        String id = existingId != null ? existingId : String.valueOf(record.getOrDefault("id", UUID.randomUUID()));
        record.put("id", id);
        Object name = record.get("name");
        if (name == null || String.valueOf(name).isBlank()) {
            throw new IllegalArgumentException("A name is required.");
        }
        record.put("name", String.valueOf(name).trim());
        if (collection.equals("bookings") && record.get("status") == null) {
            record.put("status", "Confirmed");
        }
        return record;
    }

    private void initialize() throws SQLException, IOException {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS items(
                      collection TEXT NOT NULL,
                      id TEXT NOT NULL,
                      name TEXT NOT NULL,
                      payload TEXT NOT NULL,
                      PRIMARY KEY(collection, id)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS bookings(
                      id TEXT PRIMARY KEY,
                      resource_id TEXT NOT NULL,
                      booking_date TEXT NOT NULL,
                      start_time TEXT NOT NULL,
                      end_time TEXT NOT NULL,
                      status TEXT NOT NULL,
                      payload TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE INDEX IF NOT EXISTS booking_lookup
                    ON bookings(resource_id, booking_date, start_time, end_time)
                    """);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS app_meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        }

        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                boolean needsSeed;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT 1 FROM app_meta WHERE key = 'seeded'");
                     ResultSet result = statement.executeQuery()) {
                    needsSeed = !result.next();
                }
                if (needsSeed) {
                    seed(connection);
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO app_meta(key, value) VALUES('seeded', 'yes')")) {
                        statement.executeUpdate();
                    }
                    LOG.info("Added the starter campus directory and events to the database.");
                }
                connection.commit();
            } catch (SQLException | IOException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private void seed(Connection connection) throws SQLException, IOException {
        List<CampusRecord> students = List.of(
                new Student("s-101", "Aarav Mehta", "aarav.mehta@campus.edu", "Computing", "Computer Science", 3),
                new Student("s-102", "Maya Iyer", "maya.iyer@campus.edu", "Design", "Interaction Design", 2),
                new Student("s-103", "Noah Thomas", "noah.thomas@campus.edu", "Computing", "Data Science", 4),
                new Student("s-104", "Zara Khan", "zara.khan@campus.edu", "Engineering", "Robotics", 2));
        List<CampusRecord> faculty = List.of(
                new Faculty("f-201", "Dr. Leena Rao", "leena.rao@campus.edu", "Computing", "Associate Professor", "North 214"),
                new Faculty("f-202", "Prof. Eli Park", "eli.park@campus.edu", "Design", "Studio Lead", "Arts 108"),
                new Faculty("f-203", "Dr. Amara Okafor", "amara.okafor@campus.edu", "Engineering", "Professor", "Lab 03"),
                new Faculty("f-204", "Prof. Lucas Chen", "lucas.chen@campus.edu", "Sciences", "Lecturer", "South 312"));
        List<CampusRecord> resources = List.of(
                new CampusResource("r-301", "The Quiet Corner", "Study lounge", "Library · Level 3", 12, 96, "Available", "Low-noise nook with window desks."),
                new CampusResource("r-302", "Orbit Studio", "Design lab", "Arts · Level 2", 18, 68, "Available", "Project tables, big screens, bright ideas."),
                new CampusResource("r-303", "Makers' Bay", "Workshop", "Innovation Hub · Ground", 24, 58, "Available", "Prototyping benches and tool wall."),
                new CampusResource("r-304", "Fern & Foundry", "Study lounge", "Commons · Garden side", 20, 91, "Available", "A green, sunlit place to reset."),
                new CampusResource("r-305", "Signal Room", "Media booth", "Media Centre · Level 1", 6, 82, "Available", "Sound-treated recording suite."),
                new CampusResource("r-306", "Skyline 204", "Classroom", "North Block · Level 2", 40, 74, "Available", "Flexible seminar room with a view."));
        List<CampusRecord> courses = List.of(
                new Course("c-401", "Object-Oriented Programming", "CS 2303", "Dr. Leena Rao", 38, 48),
                new Course("c-402", "Human-Centred Design", "DS 2102", "Prof. Eli Park", 26, 32),
                new Course("c-403", "Data Structures", "CS 2201", "Dr. Leena Rao", 42, 48),
                new Course("c-404", "Robotics Studio", "EN 3204", "Dr. Amara Okafor", 19, 24),
                new Course("c-405", "Creative Computing", "CS 2406", "Prof. Lucas Chen", 31, 40));

        LocalDate today = LocalDate.now();
        LocalDate nextDay = today.plusDays(1);
        List<CampusRecord> events = List.of(
                new CampusEvent("e-501", "Designing for the in-between", "Studio talk", today.plusDays(1).toString(), "16:00", "Orbit Studio", "An open conversation on the spaces between disciplines.", 68),
                new CampusEvent("e-502", "Midweek makers' table", "Community", today.plusDays(2).toString(), "12:30", "Makers' Bay", "Bring a half-finished idea. Leave with new collaborators.", 32),
                new CampusEvent("e-503", "The small systems showcase", "Exhibition", today.plusDays(4).toString(), "14:00", "The Commons", "Student-built tools for better everyday campus life.", 124),
                new CampusEvent("e-504", "After-hours listening room", "Wellbeing", today.plusDays(6).toString(), "18:30", "Fern & Foundry", "A low-key, no-agenda reset with a live ambient set.", 41));

        for (CampusRecord item : students) {
            insertSeed(connection, "students", item.toMap());
        }
        for (CampusRecord item : faculty) {
            insertSeed(connection, "faculty", item.toMap());
        }
        for (CampusRecord item : resources) {
            insertSeed(connection, "resources", item.toMap());
        }
        for (CampusRecord item : courses) {
            insertSeed(connection, "courses", item.toMap());
        }
        for (CampusRecord item : events) {
            insertSeed(connection, "events", item.toMap());
        }
        insertSeedBooking(connection, booking("b-601", "r-302", "Orbit Studio working session", "Maya Iyer",
                nextDay.toString(), "11:00", "12:00", "Project collaboration"));
        insertSeedBooking(connection, booking("b-602", "r-305", "Podcast recording", "Noah Thomas",
                nextDay.toString(), "14:00", "15:30", "Course project"));
    }

    private void insertSeed(Connection connection, String collection, Map<String, Object> record)
            throws SQLException, IOException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO items(collection, id, name, payload) VALUES(?, ?, ?, ?)")) {
            statement.setString(1, collection);
            statement.setString(2, (String) record.get("id"));
            statement.setString(3, String.valueOf(record.get("name")));
            statement.setString(4, json.writeValueAsString(record));
            statement.executeUpdate();
        }
    }

    private void insertSeedBooking(Connection connection, Map<String, Object> record)
            throws SQLException, IOException {
        BookingSlot slot = bookingSlot(record);
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT OR IGNORE INTO bookings(id, resource_id, booking_date, start_time, end_time, status, payload)
                VALUES(?, ?, ?, ?, ?, ?, ?)
                """)) {
            statement.setString(1, String.valueOf(record.get("id")));
            statement.setString(2, slot.resourceId());
            statement.setString(3, slot.date().toString());
            statement.setString(4, slot.start().toString());
            statement.setString(5, slot.end().toString());
            statement.setString(6, String.valueOf(record.get("status")));
            statement.setString(7, json.writeValueAsString(record));
            statement.executeUpdate();
        }
    }

    private static Map<String, Object> booking(String id, String resourceId, String name, String organizer,
                                                String date, String startTime, String endTime, String purpose) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", id);
        fields.put("resourceId", resourceId);
        fields.put("name", name);
        fields.put("organizer", organizer);
        fields.put("date", date);
        fields.put("startTime", startTime);
        fields.put("endTime", endTime);
        fields.put("purpose", purpose);
        fields.put("status", "Confirmed");
        return fields;
    }

    private Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private static void requireCollection(String collection) {
        if (!COLLECTIONS.contains(collection)) {
            throw new IllegalArgumentException("Unknown campus collection.");
        }
    }
}

final class BookingConflictException extends RuntimeException {
    BookingConflictException(String message) {
        super(message);
    }
}

final class RecordNotFoundException extends RuntimeException {
    RecordNotFoundException(String message) {
        super(message);
    }
}

final class ResourceInUseException extends RuntimeException {
    ResourceInUseException(String message) {
        super(message);
    }
}
