# Windows demo package

The Windows package runs the built website and backend together. The target computer
does not need this source project, VS Code, Node.js, or Java. It does need a working
MySQL/MariaDB database; the package does not include XAMPP or database records.

## Build the package

On the Windows computer with the source project:

1. Install Node.js (including npm) and a full JDK 17 or 21.
2. Open a terminal in the project folder and run:

   ```cmd
   npm run package:windows
   ```

   The first build may download npm and Maven dependencies and needs an internet
   connection. The script runs the frontend build and backend tests before packaging.
3. When it finishes, copy the entire newly created
   `distribution\windows-<timestamp>` folder to a USB drive or zip it. Do not copy
   only `AlmedaOptical.exe`; the application image includes its runtime files.

The package is a Windows app image, not a one-file JAR or installer. Build it on
Windows for the same Windows architecture as the presentation computers.

## Prepare each demo computer

1. Install XAMPP and start **MySQL** in the XAMPP Control Panel. Apache is not
   required by this package.
2. Create or import the `almeda_optical` database. To bring over the same data,
   export the database from the original computer with phpMyAdmin, then import that
   SQL export on the demo computer. Export the complete database, including its
   schema, so the target database matches the backend. If setting up an empty
   database instead, use a complete current schema export and apply any required
   migrations before launching. The portable package itself does not contain a
   database export. The current schema must include
   `025_transaction_backjobs.sql` for persistent transaction backjobs. The
   Inventory History page and frame-discount restrictions use the existing
   schema and do not require additional migrations.
3. Open the copied package folder and double-click **Start Almeda Optical.cmd**.
   The first run creates `AlmedaOptical\.env` from the included template and opens
   it in Notepad. Set `ALMEDA_DB_USERNAME` and `ALMEDA_DB_PASSWORD` to the local
   MySQL account, and adjust `ALMEDA_DB_URL` if MySQL uses a different port or
   database name.
4. To enable supplier email, set `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`, and
   `GMAIL_REFRESH_TOKEN` in that same `.env` file. To enable SMS, set
   `IPROG_SMS_API_TOKEN`; set `IPROG_SMS_SENDER_NAME` only if IPROG has approved
   that sender name for your account. Use the actual backend credentials from a
   trusted private source. Do not distribute the populated `.env` or commit it.
   Gmail requires a valid OAuth refresh token with the Gmail API send permission;
   SMS requires an active IPROG account/token and network access.
5. Save and close Notepad, then press a key in the launcher window.
6. The launcher starts the backend without leaving a console window open and opens
   the website at `http://127.0.0.1:8080/`. Closing the browser or launcher does
   not stop the backend. To stop the backend, double-click **Stop Almeda Optical.cmd**.

The default template assumes XAMPP's local MySQL account is `root` with no password
and that the database is named `almeda_optical`. If that is not true, update the
`.env` file before starting the app. The packaged backend reads the `.env` beside
`AlmedaOptical.exe` when launched with the supplied command file. Email and SMS
are optional integrations and will not work until their credentials are configured.
Keep `.env` private; it contains database and service credentials. If startup fails,
confirm MySQL is running, the database schema is current, and the settings are correct.
The application log is at
`AlmedaOptical\logs\almeda-optical.log`.

## Testing on another computer

Test the copied package on a second Windows computer, not just from the source
folder. Install/start XAMPP there, import the prepared database, configure that
package's `.env`, and use its **Start Almeda Optical.cmd** and **Stop Almeda
Optical.cmd** launchers. The second computer needs no source checkout or developer
tools. Each computer's imported database is its own copy; export/import again to
transfer changes made during a demo.
