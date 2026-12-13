# Local scaffold baseline

Status: implemented in the local scaffold branch.
Decision: use Java 21, Spring Boot 3.5.16, Spring Modulith 1.4.14, and Node 24.21.0.

The generated project used Spring Boot 4.2.0 and a Modulith milestone release. The agreed
scaffold follows the Spring Boot 3 / Java 21 baseline recorded in Milestone 1. Modulith
1.4 is compatible with Boot 3.5. Boot manages its supported dependency versions; the
Modulith BOM manages Modulith dependencies. Boot 4 starters and split observability
artifacts were replaced with their Boot 3.5 / Modulith 1.4 equivalents.

Frontend remains JavaScript/JSX with React and Vite from the merged project. Node is
pinned in .nvmrc, package engines and the frontend Dockerfile. No TypeScript conversion
is included.

The backend is one deployable, with nine business modules and a platform module for
database, Redis and security wiring. Platform contains no business rules. Every module
has an explicit dependency allow-list. Modulith checks internal visibility and cycles;
a separate ArchUnit rule checks controller-to-service layering.

The local stack uses three PostgreSQL instances and two Redis instances, matching M1.
The main database owns the working country reference-data example. Both booking
databases run the same migration stream independently. Only their empty booking schema
is initialized here; routing, booking tables and business features belong to subsequent
slice work.

Only GET /actuator/health and GET /api/v1/reference/countries are public. All other API
and partner paths stay closed until the owning slices implement real authentication.
There is no mock login, shared production password, implemented payment, or CP integration.

References:
- docs/design-report-rewrite.md, sections 3.2 and 4.1-4.3.
- https://docs.spring.io/spring-modulith/reference/1.4/appendix.html
- https://docs.spring.io/spring-boot/3.5/reference/using/build-systems.html
