# CampusPulse

CampusPulse is a Java-powered campus management website based on the Smart Campus Integrated Management System brief. It brings students, faculty, courses, spaces, events, and room reservations into one responsive portal.

## What makes it different

- **Quiet-path recommendations** rank spaces using each room's quiet character and next-hour booking overlaps, rather than asking everyone to browse the same static room list.
- **Conflict-aware reservations** check overlapping time slots on the server and serialize booking writes so two requests cannot claim the same room and time.
- **A live campus pulse** gives a quick view of open spaces, upcoming events, community size, and today's reservations.
- **Complete campus CRUD** lets authenticated administrators add, search, update, and remove students, faculty, courses, resources, events, and bookings.
- **Administrator sign-in** protects the campus APIs with salted password hashing, expiring HttpOnly sessions, same-origin checks, and rate-limited login attempts.
- **Preview mode** lets the interface run with browser storage before the Java service is started; the page clearly indicates when it is not connected to the shared database.

## Run on Windows

From the `CampusPulse` folder, run:

```powershell
.\start.ps1
```

The first run downloads a portable Java 17 JDK from Eclipse Adoptium and Maven from Apache into `.tools` inside this project, verifies each download's checksum, and builds the application. Maven stores application dependencies in `.m2` inside this project. Subsequent runs reuse the installed tools. When `CAMPUS_ADMIN_USERNAME` and `CAMPUS_ADMIN_PASSWORD` are not already set, the script prompts for an administrator username and a masked password (16–256 characters). Set those variables privately in the hosting provider for a deployment. The local site then runs at [http://127.0.0.1:8080](http://127.0.0.1:8080). Keep the PowerShell window open while you use the site; press Ctrl+C to stop it.

For another available port, run `.\start.ps1 -Port 8081`. The website is running on your own computer, not published to the public internet. To host it publicly you will need an internet-accessible hosting provider, a domain, and deployment configuration. By default, the SQLite database is created inside this project at `data/campuspulse.db`. To choose another database location, set `CAMPUS_DB` before launching:

```powershell
$env:CAMPUS_DB = "$PWD\data\custom-campus.db"
.\start.ps1
```

The database is created and seeded automatically on its first start at `data/campuspulse.db`.

The password is hashed using PBKDF2-HMAC-SHA256 with a random salt. Sessions expire after eight hours. Five incorrect logins from the same client within 15 minutes trigger a temporary lockout. There is no public registration or default password.

## Run with an existing Java and Maven

If Java 17+ and Maven are already installed, you can instead run:

```powershell
mvn "-Dmaven.repo.local=$PWD\.m2\repository" package
java -jar target/campuspulse-1.0.0.jar
```

## Java concepts in the implementation

- `CampusPerson` inheritance with `Student` and `Faculty` specializations.
- `CampusRecord` and `Reservable` interfaces, plus record-based campus entities.
- SQLite persistence through JDBC prepared statements and CRUD methods.
- Collections and Streams for lists, searches, and campus recommendations.
- A fixed HTTP worker pool for concurrent requests and synchronized booking writes with overlap validation.
- Typed booking slots, checked request parsing, and explicit validation/conflict/not-found responses.

## API

Set `CAMPUS_ADMIN_USERNAME` and `CAMPUS_ADMIN_PASSWORD` as private environment variables on a hosting provider; never put the password in source code or commit it to Git. For a container, set `HOST=0.0.0.0` and let the server read the provider's `PORT`. Mount persistent storage and set `CAMPUS_DB` to its path. Keep the deployment to one instance because sessions are held in memory. Configure HTTPS at the host; the server sets the `Secure` cookie flag when the trusted proxy sends `X-Forwarded-Proto: https`.

The Java server exposes unauthenticated `POST /api/auth/login` and `GET /api/health`; all campus data endpoints require a valid session. `GET /api/auth/session` checks the current login, and `POST /api/auth/logout` ends it. Campus CRUD endpoints are under `/api/{students|faculty|courses|resources|events|bookings}`. Booking conflicts return HTTP `409`; invalid input returns HTTP `400`; unauthenticated requests return HTTP `401`.

The sign-in protects the current single-administrator prototype; it is not a student/faculty account system. Add individual accounts and role-based permissions before using it as a production campus system.

## Tests

Run the automated Java and SQLite tests with:

```powershell
$env:JAVA_HOME = "$PWD\.tools\jdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
& "$PWD\.tools\apache-maven-3.9.9\bin\mvn.cmd" "-Dmaven.repo.local=$PWD\.m2\repository" test
```

The tests use a temporary SQLite database and cover interrupted-seed recovery, CRUD persistence, overlapping and back-to-back bookings, simultaneous reservation attempts, password verification, session revocation, unauthenticated API rejection, logout, and cross-origin write rejection.
