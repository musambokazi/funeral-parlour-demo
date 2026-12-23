# Funeral Parlour Demo

**Live demo:** _add your Render link here after hosting_

Java 21 (Javalin, JDBC), HTML/CSS/JavaScript, H2 locally, PostgreSQL online.

## What it does
- Parlour staff: register clients, add plans and beneficiaries, take cash, print receipts.
- Clients: view plans, beneficiaries and receipts, add a plan, pay online (**simulated**).
- A receipt is created for every payment, so no bank reference is typed. A plan month cannot be paid twice.
- Maximum 3 plans per client. Set `ALLOW_MULTIPLE=false` to allow only 1.

## Run it
Needs JDK 21 and Maven.

    mvn package
    java -jar target/app.jar

Open http://localhost:7000. Staff: `staff` / `demo-staff`. Client: `0000000000` / `1234`.

## Host it free (Neon + Render)
1. Push this folder to a GitHub repository.
2. At neon.com, create a project in the Frankfurt region. Copy the host, database, user and password.
3. At render.com, choose New, then Web Service, connect the repository, choose Docker, region Frankfurt, Free.
4. Add environment variables:
   - `DATABASE_URL` = `jdbc:postgresql://HOST/DB?user=USER&password=PASSWORD&sslmode=require`
   - `STAFF_PASSWORD` = a long password of your own
5. Deploy, open the link, and paste it at the top of this file.

Free services sleep when idle, so the first visit is slow. Do not use Render's free database: it expires after 30 days.

## POPIA checklist before real clients
Hosting choice alone does not make a system compliant. This is not legal advice.
- Register your Information Officer with the Information Regulator, and publish a privacy notice.
- Collect only what you need. Record consent or another lawful reason. Take extra care with children's details.
- Data hosted outside South Africa must meet section 72. Record your ground and sign operator agreements with hosts. For local hosting, look at AWS Cape Town or Azure South Africa North (paid).
- Secure the data (section 19) and report breaches to the Regulator and affected people (section 22).
- Set how long records are kept, and let clients see and correct theirs.

## Still needed for production
Individual staff accounts and an audit log, client PIN reset, stored sessions, backups, payment reversals, a real payment gateway with server-side confirmation, editing and cancelling plans, and tests.

## Business checks
Confirm the parlour is authorised to sell funeral cover or has an underwriter (ask an FSCA compliance adviser).

## Backend language
Keep Java (Spring Boot for the real site). Database and network delays usually matter far more than language speed. Go is an option if you need very low memory use.
