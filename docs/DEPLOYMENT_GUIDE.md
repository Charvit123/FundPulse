# FundPulse: Deployment Guide

How to put FundPulse on a server, run it, and recover it. Written on 2026-12-26. **Nothing has been deployed, bought or registered.** The whole setup was rehearsed on one Linux machine with a test certificate authority and stand-ins for outside services, see [What was rehearsed](#what-was-rehearsed).

Before anything goes public, [LAUNCH_CHECKLIST.md](LAUNCH_CHECKLIST.md) must be done. Paying for a service, opening the site and connecting a data source each need Charvit's explicit approval.

## The setup

```mermaid
flowchart LR
    V["Visitors"] -->|"443"| W
    O["Operators<br/>allowed addresses"] -->|"443 /admin"| W
    subgraph S["One Linux server in India"]
        W["web: Nginx<br/>pages, HTTPS, limits"] --> A["app: Spring Boot"]
        A --> D[("db: PostgreSQL 17")]
        M["cron: monitoring, backup"]
    end
    M -->|"encrypted"| B["Storage elsewhere"]
    M --> H["Alert and heartbeat services"]
```

| Part | Choice | Why |
|---|---|---|
| Pages | Built into the Nginx image | The admin cookie works only when pages and API share one address. A separate page host would add a second system without a need |
| Backend | One container on Java 21 | One instance is enough (D-1, TA-7). A release interrupts the site for some seconds |
| Database | PostgreSQL 17 in a container, or a managed service | The container is cheaper. A managed service brings point-in-time recovery. Both work with the same files, see [Managed PostgreSQL](#managed-postgresql) |
| Redis | Not used | Costly answers are shared in the memory of the one application, and in Nginx for 10 seconds. Needed only with several instances |
| Certificates | Nginx gets and renews them from Let's Encrypt by itself | No second tool |

Everything is in `deploy/`:

| File | Purpose |
|---|---|
| `compose.yaml`, `.env.example` | The containers and all settings |
| `nginx/` | Web server: headers, limits, allow-list |
| `release.sh` | Releases a version, and goes back |
| `smoke-test.sh` | Checks a site from outside. Only reads |
| `backup.sh`, `restore.sh` | Encrypted backups |
| `monitor.sh`, `fundpulse.cron`, `journald.conf` | Alerts, schedule, logs |
| `admin-account.sh`, `compose.sh` | Accounts, and any other Docker Compose command |

## Costs

List prices read on 2026-12-26, before tax, at [93 rupees for a dollar](https://www.theweek.in/wire-updates/business/2026/12/24/rupee-falls-22-paise-to-close-at-93-01-against-us-dollar.html). Check them again before buying. No provider is chosen.

| Per month | A: all on one server | B: managed database |
|---|---|---|
| Server, 4 GB, 2 processors, 80 GB. [Lightsail](https://aws.amazon.com/lightsail/pricing) (Mumbai) and [DigitalOcean](https://www.digitalocean.com/pricing/droplets) both ask $24 | ₹2,230 | ₹2,230 |
| Managed PostgreSQL: [$15 for 1 GB](https://docs.digitalocean.com/products/databases/postgresql/details/pricing/), $30 for 2 GB at Lightsail | | ₹1,400 to ₹2,790 |
| Storage for backups, Lightsail $1 to $3 | ₹90 to ₹280 | ₹90 to ₹280 |
| Heartbeat service, for example [Healthchecks.io](https://healthchecks.io/pricing), free for 20 checks | ₹0 | ₹0 |
| `.in` domain, for example [₹899 a year](https://www.hostinger.com/in/tld/in-domain) on renewal | ₹75 | ₹75 |
| **Together** | **about ₹2,400 to ₹2,600** | **about ₹3,800 to ₹5,400** |

- **Recommended: A to start**, with 4 GB. Move to 8 GB ($44 to $48) when real prices arrive, because prices and estimates grow by an estimated 9.5 GB a year.
- In Mumbai, Lightsail includes half of the traffic it lists.
- **The data costs far more than the server.** NSE's delayed prices have a list price of ₹1,20,000 a year, and the price of AMFI's and the fund houses' permissions, corporate actions, index data and legal review is not known. See [PRODUCT_REQUIREMENTS.md](PRODUCT_REQUIREMENTS.md#9-launch-gates).

## First setup

Needs Ubuntu 24.04 or later, with a fixed IPv4 address, in an Indian region.

1. **Firewall of the provider:** open 80 and 443 to everyone, and 22 only to your own address. Docker opens its ports past `ufw`, so `ufw` alone is not enough.
2. **Domain:** an `A` record to the server. **No `AAAA` record**: with IPv6, Docker can hide the visitor's address, and then the limits and the allow-list would not work.
3. **Server.** Install Docker as [its guide](https://docs.docker.com/engine/install/ubuntu/) says, then as root:

   ```
   apt-get install -y git age rclone jq curl openssl cron unattended-upgrades
   # A 4 GB server needs swap for building
   fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
   echo '/swapfile none swap sw 0 0' >> /etc/fstab
   git clone https://github.com/Charvit123/FundPulse.git /opt/fundpulse
   cd /opt/fundpulse
   mkdir -p /etc/systemd/journald.conf.d
   cp deploy/journald.conf /etc/systemd/journald.conf.d/fundpulse.conf && systemctl restart systemd-journald
   timedatectl
   ```

   Sign in only with an SSH key. The clock must be synchronised, because one-time codes and price times depend on it. For the time source the CERT-In directions want, see [REGULATORY_AND_COMPLIANCE.md](REGULATORY_AND_COMPLIANCE.md).
4. **Key for backups, on your own computer and not on the server:** `age-keygen -o fundpulse-backup.key`. Keep the file in a password manager and in one more place. **Without it, no backup can be read.**
5. **Storage for backups:** a private bucket at another provider or in another account. Give the server a key that can only add files, and let the bucket delete them after 90 days. Then run `rclone config`.
6. **Settings:** `cp deploy/.env.example deploy/.env && chmod 600 deploy/.env`, and replace every placeholder. Keep a copy in the password manager, because backups do not contain it.
7. **First release:** `deploy/release.sh`. The first certificate can take a minute or more.
8. **First account:** `deploy/admin-account.sh save NAME OPERATOR`. The secret of the codes comes from `openssl rand 20 | base32` and goes into the authenticator app by hand.
9. **Schedule:** `cp deploy/fundpulse.cron /etc/cron.d/fundpulse`. In the heartbeat service, set a period of 5 minutes and a grace time of 10.
10. **Prove it:** `deploy/backup.sh`, then the [restore test](#backups), then stop the application for 6 minutes with `deploy/compose.sh stop app` and see that a message arrives. `deploy/compose.sh start app` starts it again.

Do the same on a second small server or for some days on the same one with `FUNDPULSE_ENVIRONMENT=staging` first. Staging always has simulated prices and is hidden from search engines. Use a fresh database for production.

## Settings and secrets

`deploy/.env` is the only place. It is readable for root only, never in Git, and not in backups. All names with their meaning are in `deploy/.env.example`.

| Secret | If it leaks or is lost |
|---|---|
| `FUNDPULSE_DB_PASSWORD` | Change it in the database first: `deploy/compose.sh exec db psql -U fundpulse -c '\password'`. Then in `.env`, then `deploy/compose.sh up -d app` |
| `FUNDPULSE_ADMIN_CODE_KEY`, `FUNDPULSE_ADMIN_TOKEN` | See [OPERATIONS.md](OPERATIONS.md#recovery), then `deploy/compose.sh up -d app` |
| Private key of the backups | Lost: old backups are useless. Make a new key and a backup at once. Leaked: also remove the old backups |
| Key of the backup storage, alert address | Replace it at the service and here |
| Key of the price source, in `deploy/secrets` | Tell the provider. Set `can_display = FALSE` only if the contract requires it |

Everyone in the `docker` group of the server can read all of them. Give that access to nobody who may not know them. A secret manager of a cloud provider is worth its effort only with several servers.

After changing a public value such as the operator's name, run `deploy/release.sh`, because it is built into the pages. Other values need `deploy/compose.sh up -d`.

## Releases, database migrations and going back

`deploy/release.sh` takes the newest `main`, or a branch, tag or commit:

1. Builds both images with updated base images. The site stays online.
2. Makes a backup.
3. Starts the new version. Flyway changes the schema before it accepts requests. This interrupts the site for about 10 to 30 seconds.
4. Runs the smoke test from outside.
5. **If anything fails, starts the version before again** and tests that too.

Run the tests first ([TESTING_STRATEGY.md](TESTING_STRATEGY.md)). Release outside market hours. `deploy/release.sh --back` returns to the version before, one step.

**Migrations only go forward.** Going back changes the application, not the schema. So each migration must work with the version before it: add first, and remove or rename only one release later. The versions of Modules 17 and 18 were started on the schema of today and worked. A migration that breaks this rule needs a restore to go back, which loses what was stored since.

Old images stay on the disk. `docker image ls` shows them. Keep the current and the previous one, and remove others with `docker image rm`.

## Backups

- **When:** daily at 03:00 IST, and before each release. At most 24 hours of data can be lost (NF-5). With a managed database, its point-in-time recovery makes that minutes.
- **Where:** 7 days on the server and as long as the bucket keeps them. They are encrypted before they reach the disk, and the server cannot read them.
- **Not included:** `deploy/.env`, `deploy/secrets` and the certificate, which Nginx gets again by itself.

**Test every month,** and before the launch. It uses a second database and removes it again:

```
# From your computer, so that the private key is never stored on the server
ssh root@SERVER /opt/fundpulse/deploy/restore.sh test /var/backups/fundpulse/FILE.dump.age - < fundpulse-backup.key
```

Compare the numbers it prints with the admin overview. Once a quarter, use a file from the storage instead of the server.

## Recovery

| What happened | What to do |
|---|---|
| New version is faulty | `deploy/release.sh --back` |
| Data was damaged or deleted | `deploy/restore.sh replace FILE KEY_FILE`. The database in use is kept under another name. Then read [accounts after a restore](OPERATIONS.md#recovery) |
| Server is lost | New server, [First setup](#first-setup) with the saved `.env`, change the `A` record, `rclone copy` of the newest backup, then `restore.sh replace`. The target is 8 hours. It was not measured |
| Certificate was not renewed | `deploy/compose.sh logs web`. Ports 80 and 443 must be open and the `A` record right. Then `deploy/compose.sh restart web` |
| Disk is full | `df -h`, `journalctl --disk-usage`, `docker system df`. Remove old images first, never volumes |
| The server may be broken into | Take it off the network at the provider's firewall, keep it for the investigation, and set up a new one with new secrets. **Report duties start at once**, see [REGULATORY_AND_COMPLIANCE.md](REGULATORY_AND_COMPLIANCE.md) |

After a loss, the missing NAVs and prices can be fetched only as far back as the sources allow. Estimates of past days cannot be made up for.

## Outage of a data source

The application handles this itself, and never shows old data as new ([OPERATIONS.md](OPERATIONS.md#when-something-fails)). The site stays "healthy", because a missing source is no reason to restart it.

| Situation | Visitors see | Operator |
|---|---|---|
| Prices stop | The last estimate, marked as stale, then none | Alert `PRICES_STALE`. Look at `/admin/jobs`, ask the provider, later fetch the missed files |
| NAV file is late, or its format changed | The last NAV with its date | Alert `LAST_RUN_FAILED`. A changed format needs a new version of the reader |
| A permission ends or is disputed | Nothing from that source, within 90 seconds | `can_display` off under Data sources. Do this first and ask later |
| Wrong data was shown | | Pause the job and take `can_display` away. Correct it, then write down what was shown and when |

## Health checks and alerts

| What | Who looks | How often |
|---|---|---|
| Application and database | Docker, at `/actuator/health/readiness` | 10 seconds. It marks a container as unhealthy, and restarts one only when its process ends |
| Site from the server, certificate, disk, age of the backup, failed requests, everything under "needs attention" in the admin area | `monitor.sh` | 5 minutes. One message when the list changes, one when all is solved |
| Whether the server is alive at all | The heartbeat service, outside the server | Alarm after 15 minutes without a call |

- Until sources are connected, the messages say `NO_PROVIDER` and `NO_SOURCES`. That is right.
- Low coverage of estimates and response times have no alert of their own. Coverage is on the admin overview.
- The monitoring sees the site from the same server. A free check of `https://DOMAIN/api/v1/market-data/status` by an outside service closes that gap.

## Logs

`journalctl CONTAINER_NAME=fundpulse-web-1` or `fundpulse-app-1`, both as JSON. A request has the same `requestId` in both.

- **Kept for one year,** at most 15 GB. The CERT-In directions ask for 180 days, and the DPDP Rules for one year from May 2027. On a full disk journald deletes earlier, so check after some weeks.
- **Visitors' IP addresses are only in the log of `web`,** with the addresses they opened, which include search words. The Privacy page says so. Change both together.
- They hold no passwords, codes, tokens or cookies.
- The log is on the server it describes. Someone who takes over the server can delete it. A copy elsewhere is an [open point](LAUNCH_CHECKLIST.md#known-limitations).

## Web server rules

| Rule | Value |
|---|---|
| Requests of one address to the API | 10 a second, 60 at once |
| Search, comparison, overlap, performance, risk and sectors of many funds | 2 a second, 20 at once. Answers are shared for 10 seconds |
| Open API requests of one address | 30 |
| Sign-ins of one address | 10 a minute, 5 at once |
| Admin area | Only `FUNDPULSE_ADMIN_ALLOW`. Empty means nobody |
| Longest request body | 16 KB, for operators 11 MB |

Above a limit the answer is 429 with `Retry-After`. The limits are first values. Many phones of one mobile operator can share an address, so look for `"status":429` in the log in the first weeks.

The Content Security Policy allows scripts, styles, fonts and requests only from the site itself. A new outside service would need a change in `deploy/nginx/page-headers.conf`, and on the Privacy page.

Operators without a fixed address should use a VPN on this or another server, such as WireGuard, and allow its network. Do not allow the whole range of a mobile operator.

## Managed PostgreSQL

Choose version 17 in the same region, open only to the server. Its user must own the database and be allowed to create databases, which `restore.sh` needs. Then in `deploy/.env`:

```
COMPOSE_PROFILES=
FUNDPULSE_DB_HOST=HOST
FUNDPULSE_DB_PORT=PORT
FUNDPULSE_DB_USERNAME=USER
FUNDPULSE_DB_PASSWORD=...
FUNDPULSE_DB_SSLMODE=require
```

`require` encrypts but does not check who answers. The own backups stay useful, because they are in another place.

## Smoke test

`deploy/smoke-test.sh https://DOMAIN prod` runs from any computer with bash and curl. It checks HTTPS, headers, every page, the main API addresses, that there is no invented data, and that the admin area and internal addresses are closed. `release.sh` runs it each time. After a launch, also look by hand at:

1. The dashboard on a phone and a computer, in both themes.
2. One fund: official NAV with date and source, compared with the fund house's site.
3. The estimate, if released: disclaimer, price time, portfolio date and coverage beside it.
4. Disclaimer and Privacy: name and address of the operator.
5. `/admin`: works from an allowed address, and is refused on a phone without VPN.

## What was rehearsed

On 2026-12-26, on Linux with Docker 29, with the files in `deploy/`. The certificate authority was [Pebble](https://github.com/letsencrypt/pebble), the test server of Let's Encrypt. Storage and alert addresses were stand-ins.

| Rehearsed | Result |
|---|---|
| First start on an empty machine | Certificate after about 40 seconds, kept over a restart |
| Release, faulty release, going back | The faulty version was replaced by the one before, by itself. `--back` worked |
| Versions of Modules 17 and 18 on the newest schema | Start and answer |
| Backup, test, damage, replace | 3,600 NAVs identical after the restore. A wrong key changes nothing |
| Managed database with encryption | Release, backup and both restores worked |
| Smoke test | Staging 40 of 40, production settings 46 of 46 |
| Database stopped, application stopped | 503 in the usual format, pages still open, messages sent, recovery by itself |
| Limits and allow-list, from two addresses | 429 above the limits, other visitors not affected. The admin area opened only from the allowed address |
| Pages with the real security headers | 241 browser tests without a violation, including all charts. The admin pages also passed |
| Simulated prices with production settings | Refused |
| Secrets in the logs | None |
| Memory without load | Application 363 MB, database 77 MB, web 13 MB |

**Not rehearsed:** a real cloud server, domain and Let's Encrypt, real storage and alerts, the schedule in cron, journald, a renewal of the certificate, load on a small server, and moving to a new server.
