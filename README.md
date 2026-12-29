# ServiceDesk

Use the PrimeNG filters for status and technician. The calendar sets a service date. Available hours use Eastern time.

[Try ServiceDesk · Probar la demo](https://carlosrcardoza.uk/labs/servicedesk/) · [Portfolio](https://carlosrcardoza.uk/#projects)

A bilingual field service application built with Angular 21, TypeScript, Java 21, Spring Boot 4 and JDBC. Each browser session gets two fictional offices. Switch between English and Spanish without losing your entries.

## Dispatch a service call

1. Add a customer, create an order, choose a technician and reserve an available hour.
2. Start the work, complete it, issue an invoice and record a simulated payment. Print the receipt and inspect the activity log.
3. Switch offices to check data isolation. Try the auditor role to see the read-only view.

Use fictional information only. The role selector simulates access levels for demonstration. It does not authenticate employees. No money moves and no real appointments are booked. Temporary data expires.

## Run locally

Use JDK 21, Maven 3.9 and Node.js 22.12+ on the 22.x line. Build the front end first so Maven packages the browser files with the API.

```sh
cd frontend
npm ci
npm run build
cd ../backend
mvn clean verify
java -jar target/servicedesk.jar
```

Open [localhost](http://127.0.0.1:18413/). H2 runs in memory by default. To use a dedicated PostgreSQL 16 database set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` in the process environment. Schema initialization runs on startup.

## Architecture and checks

- `GET /api/board` returns the active workspace. JSON commands under `/api/` switch roles or offices, register people, schedule jobs and apply transitions.
- The server validates commands, checks permissions and records changes in a transaction. A unique reservation prevents simultaneous bookings. Cancellation releases the slot.
- Maven tests cover invalid values, repeated requests, concurrent reservations, tenant boundaries, permissions and expiry. GitHub Actions also exercises the packaged app in Chrome against PostgreSQL.
- To run the browser test at the repository root, start the JAR, set `CHROME` to your Chrome executable, then run `npm install --no-save playwright-core@1.60.0` and `node test.cjs`.

## En español

Registra un cliente, reserva una hora y sigue la orden hasta emitir la factura de prueba. Cambia de oficina para comprobar que los datos se mantienen separados. El perfil de auditor permite consultar la información sin modificarla. Usa únicamente datos ficticios.
