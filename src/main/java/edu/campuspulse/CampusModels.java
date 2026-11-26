package edu.campuspulse;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

interface CampusRecord {
    Map<String, Object> toMap();
}

abstract class CampusPerson implements CampusRecord {
    private final String id;
    private final String name;
    private final String email;
    private final String department;

    CampusPerson(String id, String name, String email, String department) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.department = department;
    }

    protected Map<String, Object> commonFields() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", id);
        fields.put("name", name);
        fields.put("email", email);
        fields.put("department", department);
        return fields;
    }
}

final class Student extends CampusPerson {
    private final String program;
    private final int year;

    Student(String id, String name, String email, String department, String program, int year) {
        super(id, name, email, department);
        this.program = program;
        this.year = year;
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> fields = commonFields();
        fields.put("program", program);
        fields.put("year", year);
        fields.put("status", "Active");
        return fields;
    }
}

final class Faculty extends CampusPerson {
    private final String role;
    private final String office;

    Faculty(String id, String name, String email, String department, String role, String office) {
        super(id, name, email, department);
        this.role = role;
        this.office = office;
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> fields = commonFields();
        fields.put("role", role);
        fields.put("office", office);
        return fields;
    }
}

@FunctionalInterface
interface Reservable {
    boolean isAvailable();
}

record CampusResource(String id, String name, String type, String location, int capacity,
                      int quietRating, String status, String note) implements CampusRecord, Reservable {
    @Override
    public boolean isAvailable() {
        return "Available".equalsIgnoreCase(status);
    }

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", id);
        fields.put("name", name);
        fields.put("type", type);
        fields.put("location", location);
        fields.put("capacity", capacity);
        fields.put("quietRating", quietRating);
        fields.put("status", status);
        fields.put("note", note);
        return fields;
    }
}

record CampusEvent(String id, String name, String category, String date, String time,
                   String location, String note, int attendees) implements CampusRecord {
    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", id);
        fields.put("name", name);
        fields.put("category", category);
        fields.put("date", date);
        fields.put("time", time);
        fields.put("location", location);
        fields.put("note", note);
        fields.put("attendees", attendees);
        return fields;
    }
}

record Course(String id, String name, String code, String instructor,
              int enrolled, int capacity) implements CampusRecord {
    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", id);
        fields.put("name", name);
        fields.put("code", code);
        fields.put("instructor", instructor);
        fields.put("enrolled", enrolled);
        fields.put("capacity", capacity);
        return fields;
    }
}

record BookingSlot(String resourceId, LocalDate date, LocalTime start, LocalTime end) {
    BookingSlot {
        if (resourceId == null || resourceId.isBlank() || date == null || start == null || end == null
                || !start.isBefore(end)
                || date.isBefore(LocalDate.now())
                || (date.isEqual(LocalDate.now()) && !start.isAfter(LocalTime.now()))) {
            throw new IllegalArgumentException("Choose a resource and a valid time range.");
        }
    }

}
