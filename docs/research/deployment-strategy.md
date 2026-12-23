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
- We always run two backend copies, so the site stays up if one restarts. Caddy checks
  `/actuator/health` on both and skips one that is down. This also covers the S04 demo, where
  we stop one copy.
- Containers find each other by service name on Docker's private network. Databases and
  Redis publish no ports at all.

**VPS:** 1 CPU, 2 GB RAM, 20 GB disk, Ubuntu 24.04 LTS, SSH on port 24700.

- **Provider** (the company we rent from): iNET.
- **Go-live date:** 22 Dec 2026 (first successful deploy from GitHub Actions).
- **Live now (23 Dec):** one backend copy, and Caddy sends everything through the frontend's
  Nginx. The two-copy setup in this doc is the target (follow-up 1).

**Is it big enough for two backend copies?**

- Measured locally (17 Dec) with one backend copy, the stack uses about 715 MB: backend about
  576 MB, the three Postgres about 112 MB, everything else under 30 MB.
- Estimate with two copies: 715 + 576 = about 1.3 GB. Ubuntu and Docker add 200–300 MB, so
  about 1.5–1.6 GB in total. It fits in 2 GB, but only 400–500 MB is left for new features.
- Measured on the VPS (23 Dec) with one copy: 972 MB still available, the backend using 392 MB,
  and 222 MB of swap in use. A second copy should leave about 400-580 MB.
- Add 2 GB of swap as a safety net, and cap Java's memory on each copy
  (`JAVA_TOOL_OPTIONS=-Xmx384m`). The cap covers only Java's heap, so each copy can use more.
- **To check:** run both copies on the VPS and look at `docker stats` while using the site. If
  less than about 300 MB is free, move to a 4 GB plan rather than dropping a copy.
- 1 CPU is enough for a team-only project, but the backend starts slowly on it. We update one
  copy at a time (section 5) so the other keeps serving. Still, don't deploy right before the demo.
- Images are built on GitHub Actions, never on the VPS. A Maven build needs more RAM than we have.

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
  It holds the database and Redis passwords, our secret key, CP's public key, and the R2 keys.
  Use long random passwords (`openssl rand -base64 32`), never the ones from `.env.example`.
- **Signed passes with CP (D21):** there is no shared API key. CP signs each request with its
  own secret key, and we check it with CP's public key. Our calls to CP work the other way
  round: we sign with our secret key, and CP checks with our public key. Secret keys are never
  sent to the other team.
- **In GitHub** (repo Settings → Secrets → Actions): `VPS_HOST`, `VPS_PORT`, `VPS_USER`, `VPS_SSH_KEY`,
  `VPS_KNOWN_HOSTS`. Only the deploy workflow uses them.
- **Separate password per database** (from the #127 review): today all three databases share
  `POSTGRES_PASSWORD`, and the backend's `application-local.yaml` reads that one value for all
  three. Giving each its own password needs a code change, so it is a follow-up ticket.

## 5. How a merged pull request gets deployed

A new workflow, `.github/workflows/deploy.yml`, runs after `Scaffold checks` passes on `main`:

1. Build the backend and frontend images and push them to GitHub Container Registry, tagged
   with the commit id and `latest`.
2. SSH into the VPS. GitHub first confirms it is really our server, by comparing the server's
   SSH host key with the one saved in `VPS_KNOWN_HOSTS`. If they differ, the deploy stops.
   Never turn this off with `StrictHostKeyChecking=no`.
3. On the VPS, update one backend copy at a time so the other keeps serving:

   ```sh
   docker compose -f compose.prod.yaml pull
   docker compose -f compose.prod.yaml up -d --wait backend-1
   docker compose -f compose.prod.yaml up -d --wait backend-2
   docker compose -f compose.prod.yaml up -d --wait
   ```

4. If a health check fails, the job stops there and shows the logs.

**Downloading our images:** GitHub may keep our app images private by default, so the VPS signs
in to download them: `docker login ghcr.io` as the `deploy` user, with a GitHub token that can
only read packages (`read:packages`). Done, and the VPS downloads both images. When the token
expires, deploys fail at `pull`: create a new token and sign in again.

If CI fails, nothing is deployed. To roll back, set the image tag in `.env` to the last good
commit id and run step 3 again.

## 6. The address CP calls, and HTTPS

- The domain's DNS `A` record points to the VPS IP. PP lives at `https://pp.<our-domain>`
  (domain **to check**).
- Caddy gets and renews the HTTPS certificate by itself. Ports 80 and 443 must be open.
- CP calls `https://pp.<our-domain>/partner/v1/...`. Caddy only lets CP's server IP reach
  `/partner/*`, and the backend still checks CP's signed pass with CP's public key (#130).
  That is two locks. CP's server IP: **to check** with CP.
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
| Not enough RAM | Check `docker stats` after the first deploy. Move to a 4 GB plan if two backend copies are too tight (section 1). |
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

Test it from your laptop after setup. This must fail for 5432, 6379 and 8080:

- Windows (PowerShell): `Test-NetConnection <vps-ip> -Port 5432`
- Mac: `nc -zv <vps-ip> 5432`

### SSH

- Log in with SSH keys only: `PasswordAuthentication no` in `/etc/ssh/sshd_config`.
- No root login: `PermitRootLogin no`. Work as the `deploy` user, with sudo.
- `fail2ban` blocks IPs that keep failing to log in. Set its port to 24700.
- Only team members' keys and the GitHub deploy key are in `authorized_keys`. Remove a key
  when someone no longer needs access.

### App level

- HTTPS only. Caddy sends every HTTP request to HTTPS.
- `/partner/*` only accepts CP's server IP (Caddy), and the backend still checks CP's
  signed pass (#130).
- The backend already blocks every route except health and the country list until login is
  built. Actuator shows only `/actuator/health`, with no details.
- Databases and Redis have long random passwords, even though nothing outside can reach them.

### Keeping it patched

- Turn on `unattended-upgrades` for Ubuntu security updates.
- Image versions are pinned (`postgres:16-alpine`, `redis:7-alpine`, `caddy:2`).
  Run `docker compose pull` once a month to get security fixes.
- Turn on two-step login for the VPS provider account. Anyone who gets into that account can
  open the console and reset the root password, without needing SSH.

## 10. Setup checklist (Lam and Duc Anh)

We do this together. Started 22 Dec 2026. Tick each item once we have both checked it.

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
- [ ] Create `.env` with new random passwords, our secret key and CP's public key (section 4),
      then `chmod 600 .env`.
- [ ] Check the VPS can download our images. If not, sign in to GitHub first (section 5).
- [ ] `docker compose -f compose.prod.yaml up -d --wait`
- [ ] Both backend copies are healthy, and `docker stats` shows enough free memory (section 1).
- [ ] Stop one backend copy: the site still works. Start it again.
- [ ] Open `https://pp.<our-domain>`: the website loads with a valid lock icon.
- [ ] `https://pp.<our-domain>/actuator/health` shows `{"status":"UP"}`.
- [ ] From a laptop, ports 5432, 6379 and 8080 on the VPS IP are closed (section 9).

**Auto-deploy**

- [ ] Create an SSH key only for GitHub. Put the public key on the VPS and the private key in
      the `VPS_SSH_KEY` secret. Also add `VPS_HOST`, `VPS_PORT` (24700) and `VPS_USER`.
- [ ] Run `ssh-keyscan -p 24700 <vps-ip>` and save the output in the `VPS_KNOWN_HOSTS` secret.
      First compare its fingerprint with the one shown in the VPS panel's console
      (`ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`). Use the same address in `VPS_HOST`.
- [ ] Merge a small change to `main` and check the site updates by itself.

**After setup**

- [ ] Backup cron job (section 7), and one test restore.
- [ ] Uptime check on `/actuator/health`.
- [ ] Send CP our address and our public key. Get their server IP for the Caddyfile and their
      public key for `.env`.

## Follow-up tickets (code, outside this research ticket)

1. Bring the live setup in line with this doc. `compose.prod.yaml`, `deploy/Caddyfile` and
   `deploy.yml` are on `main`, but still need: two backend copies updated one at a time, the
   Java memory cap, Caddy sending `/api/*` and `/partner/*` straight to the backends, the CP IP
   rule, and the server check with `VPS_KNOWN_HOSTS`.
2. A separate password for each database (#127 review).
3. The local Nginx stale-address issue (#127 review), for development only. Caddy avoids it in
   production. The fix is `resolver 127.0.0.11 valid=10s;` plus a variable in `proxy_pass`.
4. Backup script and cron job.
