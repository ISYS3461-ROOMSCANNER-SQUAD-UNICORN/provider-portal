# How we deploy the Provider Portal (Milestone 2)

**Ticket:** #129 · **Decision:** D32 (#135) · **Requirements:** DEP-M01, DEP-M02, M2-D01

We no longer use Render. PP runs on **one VPS** with Docker Compose and Caddy in front.
Medium only asks for one machine per team (DEP-M01, Common Req p.13: "the frontend and
backend of RB are in one machine; the frontend and backend of RM are in another"), so
CP runs on their own machine and the two talk over the internet.

Anything marked **to check** still needs confirming.

## 1. What runs on the VPS

Everything is a Docker container from one Compose file (DEP-M02).

| Container | Image | Open to the internet? |
| --- | --- | --- |
| caddy | `caddy:2` | Yes, ports 80 and 443 only |
| frontend | our image (Nginx + built React app) | No, only through Caddy |
| backend-1, backend-2 | our image (Spring Boot) | No, only through Caddy |
| db-main, db-booking-us, db-booking-ca | `postgres:16-alpine` | No |
| redis-login, redis-cache | `redis:7-alpine` | No |

How a request flows:

```
Browser / CP  --HTTPS-->  Caddy  --/api/*, /partner/*-->  backend-1 or backend-2  -->  Postgres x3, Redis x2
                                 --everything else--->  frontend (static files)
```

- Caddy sends API calls straight to the backend, not through the frontend's Nginx. This also
  fixes the issue from the #127 review (backend restarts, website can't reach it until the
  website restarts too): Nginx looks up the backend's address once at startup, while Caddy
  looks it up again on each new connection.
- Two backend copies are only needed for the S04 stretch goal. Caddy checks
  `/actuator/health` on both and skips one that is down, so we can stop one copy in the demo.
  Without S04 we run one copy.
- Containers find each other by service name on Docker's private network. Databases and
  Redis publish no ports at all.

**VPS:** 1 CPU, 2 GB RAM, 20 GB disk, Ubuntu 24.04 LTS, SSH on port 24700.

- Measured locally (17 Dec), the current stack uses about 715 MB: backend about 576 MB, the
  three Postgres about 112 MB, everything else under 30 MB. Ubuntu and Docker add 200–300 MB.
  2 GB leaves room for the features still to come. The first plan had 1 GB, which was too tight.
- Add 2 GB of swap as a safety net, and cap Java's memory (`JAVA_TOOL_OPTIONS=-Xmx512m`).
- 1 CPU is enough for a team-only project. The backend takes longer to start, so a deploy
  means about a minute of downtime. Don't deploy right before the demo.
- Images are built on GitHub Actions, never on the VPS. A Maven build needs more RAM than we have.
- Two backend copies (S04) may not fit in 2 GB. Check `docker stats` before turning on the second copy.

## 2. Data survives a redeploy

Databases and login Redis keep their data in named Docker volumes on the VPS disk:
`main-data`, `booking-us-data`, `booking-ca-data`, `login-redis-data`.

A deploy replaces containers, not volumes, so data stays. Cache Redis has no volume on purpose:
it is disposable.

Never run `docker compose down --volumes` on the VPS. It deletes all the data.

## 3. Monthly cost

| Item | Cost |
| --- | --- |
| VPS | Already owned, paid by me. Free for the team |
| Domain | Bought once, a few dollars for the first year. Exact price and renewal price **to check** |
| Cloudflare R2 (backups, uploaded images) | Free tier is enough for our size (**to check** the limit) |
| HTTPS certificate | Free (Let's Encrypt, through Caddy) |
| GitHub Actions + GitHub Container Registry | Free for a public repo |
| **Total** | **0 per month for the team**, plus the domain |

## 4. Passwords and keys

None are in git. `.env` is already in `.gitignore`.

- **On the VPS:** `/opt/provider-portal/.env`, readable only by the deploy user (`chmod 600`).
  It holds the database and Redis passwords, CP's API key, and the R2 keys. Use long random
  values (`openssl rand -base64 32`), never the ones from `.env.example`.
- **In GitHub** (repo Settings → Secrets → Actions): `VPS_HOST`, `VPS_USER`, `VPS_SSH_KEY`.
  Only the deploy workflow uses them.
- **Separate password per database** (from the #127 review): today all three databases share
  `POSTGRES_PASSWORD`, and the backend's `application-local.yaml` reads that one value for all
  three. Giving each its own password needs a code change, so it is a follow-up ticket.

## 5. How a merged pull request gets deployed

A new workflow, `.github/workflows/deploy.yml`, runs after `Scaffold checks` passes on `main`:

1. Build the backend and frontend images and push them to GitHub Container Registry, tagged
   with the commit id and `latest`.
2. SSH into the VPS and run:
   `docker compose -f compose.prod.yaml pull && docker compose -f compose.prod.yaml up -d --wait`
3. If the health checks fail, the job fails and shows the logs.

If CI fails, nothing is deployed. To roll back, set the image tag in `.env` to the last good
commit id and run step 2 again.

## 6. The address CP calls, and HTTPS

- The domain's DNS `A` record points to the VPS IP. PP lives at `https://pp.<our-domain>`
  (domain **to check**).
- Caddy gets and renews the HTTPS certificate by itself. Ports 80 and 443 must be open.
- CP calls `https://pp.<our-domain>/partner/v1/...`. Caddy only lets CP's server IP reach
  `/partner/*`, and the backend still checks CP's API key (#130). That is two locks. CP's
  server IP: **to check** with CP.
- Caddy passes WebSocket connections through as they are, so CP's STOMP connection (D23)
  needs no extra setup.

## 7. Database backups

A cron job on the VPS runs every night at 03:00:

1. `pg_dump` each of the three databases (`docker compose exec db-main pg_dump ...`).
2. Compress them and upload to an R2 bucket with `rclone`.
3. Keep the last 7 nights on R2 and the last 2 on the VPS.

Try a restore into a fresh local database once before the demo. A backup we have never
restored doesn't count.

## 8. Risks

| Risk | What we do |
| --- | --- |
| VPS goes down, so all of PP goes down | Containers use `restart: unless-stopped` and Docker starts on boot. A free uptime check pings `/actuator/health` and emails us. |
| Only one person can reach the server | Add Duc Anh's SSH key too. The setup is all in this doc and in git. |
| A bad deploy breaks the site | Deploy only after CI passes. Roll back with the previous image tag (section 5). |
| Disk fills up (logs, old images, backups) | Cap Docker log size, run `docker image prune` after each deploy, keep only 2 local backups. |
| Not enough RAM | Check `docker stats` after the first deploy. Drop to one backend copy if needed. |
| CP's server IP changes | Update one line in the Caddyfile and reload Caddy. |
| Domain expires | It must stay valid until after the demo (13 Jan). |
| Passwords leak | Never in git. Change them in `.env` and restart if one leaks. |

## 9. Security and firewall rules

### Firewall (ufw on the VPS)

Default: block everything coming in, allow everything going out. Then open only:

| Port | From | Why |
| --- | --- | --- |
| 24700/tcp | Anywhere | SSH (our server uses 24700, not 22) |
| 80/tcp | Anywhere | Caddy: getting the HTTPS certificate, and sending HTTP to HTTPS |
| 443/tcp | Anywhere | Caddy: website, API and CP's calls |
| Everything else | Blocked | Postgres 5432, Redis 6379, backend 8080 are never reachable from outside |

```sh
ufw default deny incoming
ufw default allow outgoing
ufw allow 24700/tcp   # do this first, or you lock yourself out
ufw allow 80/tcp
ufw allow 443/tcp
ufw enable
ufw status verbose
```

If you do get locked out, use Console (VNC) in the VPS panel. If the provider's panel has its
own firewall (the Network tab), set the same rules there too (**to check**).

**Docker skips ufw.** A port published with `ports:` in Compose is open to the internet even
if ufw blocks it, because Docker writes its own network rules. So in `compose.prod.yaml`:

- Only Caddy has `ports:` (80 and 443).
- Postgres, Redis, the backend and the frontend have **no** `ports:` at all. They talk over
  Docker's private network.
- To look at a database from a laptop, use an SSH tunnel. Never open its port.

Test it from your laptop after setup: `Test-NetConnection <vps-ip> -Port 5432` must fail, and
so must 6379 and 8080.

### SSH

- Log in with SSH keys only: `PasswordAuthentication no` in `/etc/ssh/sshd_config`.
- No root login: `PermitRootLogin no`. Work as the `deploy` user, with sudo.
- `fail2ban` blocks IPs that keep failing to log in. Set its port to 24700.
- Only team members' keys and the GitHub deploy key are in `authorized_keys`. Remove a key
  when someone no longer needs access.

### App level

- HTTPS only. Caddy sends every HTTP request to HTTPS.
- `/partner/*` only accepts CP's server IP (Caddy), and the backend still checks CP's API
  key (#130).
- The backend already blocks every route except health and the country list until login is
  built. Actuator shows only `/actuator/health`, with no details.
- Databases and Redis have long random passwords, even though nothing outside can reach them.

### Keeping it patched

- Turn on `unattended-upgrades` for Ubuntu security updates.
- Image versions are pinned (`postgres:16-alpine`, `redis:7-alpine`, `caddy:2`).
  Run `docker compose pull` once a month to get security fixes.
- Turn on two-step login for the VPS provider account. Anyone who gets into that account can
  open the console and reset the root password, without needing SSH.

## 10. Setup checklist (Duc Anh, Thu 17 Dec)

**Server**

- [ ] Turn on two-step login for the VPS provider account.
- [ ] SSH in on port 24700. Create a `deploy` user with sudo and add our SSH keys.
- [ ] Log in as `deploy` with a key in a **second** window. Only then set
      `PasswordAuthentication no` and `PermitRootLogin no`, and restart SSH.
- [ ] Firewall: allow 24700, 80, 443 and nothing else (section 9).
- [ ] Install `fail2ban` (port 24700) and `unattended-upgrades`.
- [ ] Add 2 GB of swap.
- [ ] Install Docker and the Compose plugin (Docker's official guide for the server's OS).
- [ ] Limit Docker log size in `/etc/docker/daemon.json`.

**Domain**

- [ ] Buy the domain. Add an `A` record `pp` → VPS IP.
- [ ] Check it from your laptop: `nslookup pp.<our-domain>` shows the VPS IP.

**App**

- [ ] `mkdir /opt/provider-portal`. Copy `compose.prod.yaml` and `Caddyfile` there.
- [ ] Create `.env` with new random passwords (section 4), then `chmod 600 .env`.
- [ ] `docker compose -f compose.prod.yaml up -d --wait`
- [ ] Open `https://pp.<our-domain>`: the website loads with a valid lock icon.
- [ ] `https://pp.<our-domain>/actuator/health` shows `{"status":"UP"}`.
- [ ] From a laptop, ports 5432, 6379 and 8080 on the VPS IP are closed (section 9).

**Auto-deploy**

- [ ] Create an SSH key only for GitHub. Put the public key on the VPS and the private key in
      the `VPS_SSH_KEY` secret. Also add `VPS_HOST` and `VPS_USER`.
- [ ] Merge a small change to `main` and check the site updates by itself.

**After setup**

- [ ] Backup cron job (section 7), and one test restore.
- [ ] Uptime check on `/actuator/health`.
- [ ] Send CP our address, and get their server IP for the Caddyfile.

## Follow-up tickets (code, outside this research ticket)

1. `compose.prod.yaml`, `Caddyfile` and `deploy.yml`. Needed before the checklist above.
2. A separate password for each database (#127 review).
3. The local Nginx stale-address issue (#127 review), for development only. Caddy avoids it in
   production. The fix is `resolver 127.0.0.11 valid=10s;` plus a variable in `proxy_pass`.
4. Backup script and cron job.
5. Update D22 in `docs/decisions.md` and the hosting section of the design report: Render → VPS.
