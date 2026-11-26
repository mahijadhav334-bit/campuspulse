package edu.campuspulse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampusStoreTest {
    @TempDir
    Path temporaryDirectory;

    private CampusStore store;

    @BeforeEach
    void setUp() throws Exception {
        store = new CampusStore(temporaryDirectory.resolve("campuspulse-test.db"));
    }

    @Test
    void initializesCampusDirectoriesAndPersistsCrudChanges() throws Exception {
        assertEquals(4, store.list("students").size());
        assertEquals(4, store.list("faculty").size());
        assertEquals(5, store.list("courses").size());
        assertEquals(6, store.list("resources").size());
        assertEquals(4, store.list("events").size());

        Map<String, Object> student = new LinkedHashMap<>();
        student.put("id", "test-student");
        student.put("name", "Taylor Test");
        student.put("email", "taylor@campus.edu");
        store.create("students", student);
        assertEquals("Taylor Test", store.list("students").stream()
                .filter(item -> item.get("id").equals("test-student"))
                .findFirst().orElseThrow().get("name"));

        Map<String, Object> update = new LinkedHashMap<>();
        update.put("name", "Taylor Updated");
        store.update("students", "test-student", update);
        assertEquals("Taylor Updated", store.list("students").stream()
                .filter(item -> item.get("id").equals("test-student"))
                .findFirst().orElseThrow().get("name"));

        assertTrue(store.delete("students", "test-student"));
        assertFalse(store.delete("students", "test-student"));
    }

    @Test
    void completesAndRerunsAnInterruptedSeedWithoutDuplicatingRecords() throws Exception {
        Path databasePath = temporaryDirectory.resolve("partially-seeded.db");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
             Statement schema = connection.createStatement()) {
            schema.executeUpdate("""
                    CREATE TABLE items(
                      collection TEXT NOT NULL,
                      id TEXT NOT NULL,
                      name TEXT NOT NULL,
                      payload TEXT NOT NULL,
                      PRIMARY KEY(collection, id)
                    )
                    """);
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO items(collection, id, name, payload) VALUES('students', 's-101', ?, ?)")) {
                insert.setString(1, "Aarav Mehta");
                insert.setString(2, """
                        {"id":"s-101","name":"Aarav Mehta","email":"aarav.mehta@campus.edu","department":"Computing","program":"Computer Science","year":3,"status":"Active"}
                        """);
                insert.executeUpdate();
            }
        }

        CampusStore recovered = new CampusStore(databasePath);
        assertEquals(4, recovered.list("students").size());
        assertEquals(6, recovered.list("resources").size());
        assertEquals(2, recovered.list("bookings").size());

        CampusStore restarted = new CampusStore(databasePath);
        assertEquals(4, restarted.list("students").size());
        assertEquals(6, restarted.list("resources").size());
        assertEquals(2, restarted.list("bookings").size());
    }

    @Test
    void rejectsOverlappingBookingsAndAllowsAdjacentBookings() throws Exception {
        LocalDate date = LocalDate.now().plusDays(2);
        store.create("bookings", booking("first", date, "09:00", "10:00"));

        assertThrows(BookingConflictException.class,
                () -> store.create("bookings", booking("overlap", date, "09:59", "10:30")));

        store.create("bookings", booking("adjacent", date, "10:00", "11:00"));
        assertEquals(4, store.list("bookings").size());
    }

    @Test
    void rejectsPastAndZeroLengthBookings() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> store.create("bookings", booking("past", LocalDate.now().minusDays(1), "09:00", "10:00")));
        assertThrows(IllegalArgumentException.class,
                () -> store.create("bookings", booking("zero-length", LocalDate.now().plusDays(1), "10:00", "10:00")));
    }

    @Test
    void allowsOnlyOneConcurrentBookingForTheSameSlot() throws Exception {
        LocalDate date = LocalDate.now().plusDays(3);
        var executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Boolean>> attempts = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                String id = "parallel-" + index;
                attempts.add(() -> {
                    try {
                        store.create("bookings", booking(id, date, "13:00", "14:00"));
                        return true;
                    } catch (BookingConflictException exception) {
                        return false;
                    }
                });
            }

            long accepted = executor.invokeAll(attempts).stream()
                    .filter(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new AssertionError("A concurrent booking request failed unexpectedly.", exception);
                        }
                    })
                    .count();

            assertEquals(1, accepted);
            assertEquals(1, store.list("bookings").stream()
                    .filter(item -> date.toString().equals(item.get("date")))
                    .count());
        } finally {
            executor.shutdownNow();
        }
    }

    private static Map<String, Object> booking(String id, LocalDate date, String start, String end) {
        Map<String, Object> booking = new LinkedHashMap<>();
        booking.put("id", id);
        booking.put("name", "Test booking " + id);
        booking.put("organizer", "CampusPulse test");
        booking.put("resourceId", "r-301");
        booking.put("date", date.toString());
        booking.put("startTime", start);
        booking.put("endTime", end);
        booking.put("purpose", "Automated integration test");
        booking.put("status", "Confirmed");
        return booking;
    }
}
