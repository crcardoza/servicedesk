# ServiceDesk

Schedule technicians and invoice jobs in separate workspaces.

[Live demo](https://carlosrcardoza.uk/labs/servicedesk/) · [Portfolio](https://carlosrcardoza.uk/#labs) · English / Español

## Try it

Schedule Sam in North. Switch to South, then return to North and complete the visit to update invoiced revenue.

Two isolated temporary workspaces per browser tab. Company switching is a demo, not enterprise authorization. Conflicts are checked in the UI. No tax documents or actual billing.

The Java service keeps temporary data in memory for up to 30 minutes from the first write or until restart. Access is based on a random room token. Use fictional data only.

## En español

Asigna técnicos y factura servicios en espacios separados. Programa dos visitas con Sam a la misma hora en North. La segunda se rechaza. En South ese horario está disponible.

## Run locally

Requires JDK 21. Run from the repository root.

```sh
javac --release 21 -encoding UTF-8 Labs.java
java Labs 8090
```

Open [127.0.0.1:8090](http://127.0.0.1:8090/). The server binds to loopback. The UI uses native browser JavaScript, HTML and CSS.

## Browser test

Keep the server running. In a second terminal with Node.js 20+ run

```sh
npm install --no-save playwright-core@1.60.0
npx playwright-core install chromium
node test.cjs
```

The test exercises the primary workflow and checks English, Spanish, persistence of the language preference and mobile layout. Set `CHROME` to use an installed Chromium executable.
