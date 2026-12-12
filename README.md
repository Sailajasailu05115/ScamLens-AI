# ScamLens AI
Java 17 + Spring Boot job-offer screening prototype.

## Run
Install JDK 17+ and Maven, then run `mvn spring-boot:run` from this folder. Open http://localhost:8080.

## API
- `GET /api/health`
- `POST /api/analyze` with JSON fields: `jobTitle`, `companyName`, `companyWebsite`, `contactEmail`, `jobUrl`, `description`.

## Important
The current scanner uses transparent keyword and metadata rules. It is not a trained AI model, does not independently verify companies, and cannot guarantee whether a job is genuine. Database persistence, login, scan history, admin review and external verification are later development tasks.
