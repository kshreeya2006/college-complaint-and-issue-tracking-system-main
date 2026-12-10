# college-complaint-tracking-system

## Requirements

- Java 21
- MySQL 8 or compatible
- The included Maven Wrapper (`mvnw.cmd` on Windows or `./mvnw` on macOS/Linux)

## Local setup

Create the database with a MySQL account that has permission to create databases:

```powershell
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS college_complaint_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

Set the connection values in the PowerShell session used to run the application. Replace the example values with your local MySQL credentials; do not commit them:

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:mysql://localhost:3306/college_complaint_db"
$env:SPRING_DATASOURCE_USERNAME = "your_mysql_username"
$env:SPRING_DATASOURCE_PASSWORD = "your_mysql_password"
```

On first startup, Hibernate updates the schema. Department setup checks for each mapped department name without regard to case and reuses an existing match; it inserts only names that are missing.

To provision an initial administrator, set all three variables before starting the application. Leave all three unset to skip automatic administrator creation:

```powershell
$env:APP_INITIAL_ADMIN_NAME = "Local Administrator"
$env:APP_INITIAL_ADMIN_EMAIL = "admin@example.edu"
$env:APP_INITIAL_ADMIN_PASSWORD = "choose-a-local-password"
```

Run the test suite and start the application:

```powershell
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

Open `http://localhost:8080`. Student registration and login remain available; use the configured initial administrator account to review complaints.

## Phase 4 classification

On complaint submission, a rule-based classifier analyzes the title and description and fills `suggestedCategory`, `suggestedUrgency`, and `suggestedDepartment`. The student's selected category remains `finalCategory`; automatic classification does not set or replace `finalUrgency` or `assignedDepartment`.

The category mapping is Academic Affairs, Maintenance, Hostel Administration, Accounts, IT Support, and General Administration for ACADEMIC, FACILITIES, HOSTEL, FINANCE, IT, and OTHER respectively. High urgency safety and critical-infrastructure rules take priority over medium signals; unmatched urgency defaults to LOW and unmatched category defaults to OTHER.

Admins can review and edit the three suggestions on the complaint detail page. Saving that form does not change final decisions, department assignment, or status history. The `ComplaintClassifier` interface keeps the rule-based implementation replaceable by a later model-backed implementation.