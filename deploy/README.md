# Production and staging runbook

Production (`bouleplan.davisoares.com.br`) and staging (`homolog.bouleplan.davisoares.com.br`) run on one Oracle Cloud (OCI) Ampere A1 VM in `sa-saopaulo-1`. Everything on the server is Docker: a shared Caddy proxy (`edge`), and one compose project per environment (`bouleplan-prod`, `bouleplan-staging`), each with its own database volume and network. GitHub Actions builds the images and deploys over SSH.

This page is the list of things only you can do (accounts, DNS, GitHub settings). Follow it top to bottom once; the later sections are for when something changes or breaks.

## How it fits together

```
push to main ─ CI green ─▶ Deploy workflow
   publish (amd64 + arm64, native runners) ─▶ ghcr.io/davisfs21/bouleplan-{api,web}:sha-<sha>
   staging    ─ writes .env, uploads compose + deploy/, deploy.sh, smoke check
   production ─ waits for your approval, pre-deploy dump, deploy.sh, smoke check

server: /srv/bouleplan/
   edge/      Caddy (80, 443); config/Caddyfile, and config/sites/<env>.caddy written by each deploy
   prod/      .env (600), release/ (compose + scripts of the deployed commit), predeploy/ (newest 5 dumps)
   staging/   .env (600), release/
   backup/    config.env, rclone.conf (600): used by the nightly backup and the restore drill
```

- Images are public on GHCR, so the server holds no registry credentials.
- The `deploy` user is in the `docker` group, which is **root-equivalent**. Whoever holds the deploy SSH key (GitHub environment secrets) controls the server. The same key sits in the `staging` and `restore-drill` environments, so those are exactly as powerful as `production`: the reviewer rule only gates the production job, not the key. Restrict the deployment branches (section 5) and never reuse the key elsewhere.
- Migrations are forward-only and run when the API starts. The pre-deploy dump is the way back for data.
- Memory limits (production: db 512m, api 768m, web 384m; staging: 256m, 768m, 256m; Caddy 128m) add up to about 3.0 GB of the 12 GB.

## 1. Oracle Cloud

1. Sign up and upgrade the account to **Pay As You Go** (the Always Free A1 capacity is hard to get on a pure free account). Stay inside the Always Free allowance and the bill stays at zero.
2. Create a **budget alert** (Billing, Budgets) at R$ 1 (or the nearest amount in the account's currency) that emails you.
3. Create a **VCN with internet connectivity** (the wizard creates the VCN, a public subnet, an internet gateway and routes). In the subnet's security list, allow ingress from `0.0.0.0/0` on TCP 22, TCP 80, TCP 443 and **UDP 443** (HTTP/3).
4. Create the **VM**: shape `VM.Standard.A1.Flex` with 2 OCPU and 12 GB, image **Ubuntu 24.04 (aarch64)**, 100 GB boot volume, your own SSH public key (this is the admin login, user `ubuntu`). If São Paulo has no A1 capacity, retry later or see section 9.
5. Create a **reserved public IP** and attach it to the VM's primary VNIC, so the address survives a rebuild. Note it down: `<VM_IP>`.
6. Create one private **Object Storage bucket** in the same region, for example `bouleplan-backups`. The second copy goes to Cloudflare R2, which has its own bucket (section 4).
7. Create a **Customer Secret Key** for your OCI user (Profile, My profile, Customer secret keys). Copy the secret immediately: it is shown once. Note the access key, the secret, and your Object Storage **namespace** (Tenancy details).

## 2. Prepare the server

Generate the deploy key on your machine. GitHub Actions uses it, and so can you for the `deploy@` logins below (the `ubuntu` login stays your admin login, the only one with `sudo`):

```bash
ssh-keygen -t ed25519 -f bouleplan-deploy -C bouleplan-deploy -N ""
```

Log in as `ubuntu`, fetch the repository (it is public) and run the bootstrap with the **public** key:

```bash
ssh -i <your ubuntu key> ubuntu@<VM_IP>
sudo apt-get update && sudo apt-get install -y git
git clone https://github.com/DaviSFS21/bouleplan.git
sudo bouleplan/deploy/server/bootstrap.sh "ssh-ed25519 AAAA... bouleplan-deploy"
```

The script is idempotent: rerun it to repair the host, or after `git pull` to update the edge proxy and the units. It:

- installs Docker, unattended security upgrades, `age` and `rclone`;
- creates the `deploy` user, and allows SSH by key only, with no root login;
- opens only ports 22, 80 and 443 on the host, with its own iptables chain placed ahead of Oracle's preinstalled `REJECT` rules and applied again at every boot;
- adds rules to Docker's `DOCKER-USER` chain, because ports published by containers bypass the host chain: new connections from the public interface (found from the default route) reach only 80/tcp, 443/tcp and 443/udp. They are applied again after boot and whenever Docker restarts;
- configures Docker log rotation (10 MB x 5) and adds a 2 GB swap file;
- creates `/srv/bouleplan` and starts Caddy, whose configuration is the `/srv/bouleplan/edge/config` directory, mounted read-only, so a changed file is picked up on the next reload;
- enables the nightly backup timer.

Once, after the first bootstrap, check that the Docker rules come back after a Docker restart (as `ubuntu`): `sudo systemctl restart docker && sudo iptables -S DOCKER-USER` must list the jump to `BOULEPLAN-DOCKER`.

Open a **second** terminal and check that `ssh -i bouleplan-deploy deploy@<VM_IP>` works before closing the first one.

Pin the server's host key (this is what stops a man-in-the-middle during deploys). From your machine:

```bash
ssh-keyscan -t ed25519 <VM_IP> > known_hosts.txt
ssh-keygen -lf known_hosts.txt          # compare with the fingerprint printed on the server by:
# ssh -i <your ubuntu key> ubuntu@<VM_IP> ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
```

The contents of `known_hosts.txt` become the `SSH_KNOWN_HOSTS` secret.

## 3. DNS

At your DNS provider, for `davisoares.com.br`:

| Type | Name                 | Value   |
| ---- | -------------------- | ------- |
| A    | `bouleplan`          | `<VM_IP>` |
| A    | `homolog.bouleplan`  | `<VM_IP>` |

Add the Resend records from section 4 as well. Caddy gets the Let's Encrypt certificates by itself on the first request, so the A records must resolve before the first deploy's smoke check.

## 4. Accounts and keys

### Resend (sign-in emails)

1. Add the domain `bouleplan.davisoares.com.br` in Resend (region closest to you).
2. Add the DNS records Resend shows, exactly as shown. Typically: a `TXT` DKIM record at `resend._domainkey.bouleplan`, an `MX` and an SPF `TXT` record at `send.bouleplan`. Add DMARC yourself: `TXT` at `_dmarc.bouleplan` with `v=DMARC1; p=none; rua=mailto:<your address>`. Start with `p=none`, and tighten it after a few weeks of clean reports.
3. Wait until the domain shows as verified, then create an **API key** (sending access only).
4. SMTP settings for the GitHub variables: host `smtp.resend.com`, port `465` (implicit TLS), username `resend`, password = the API key. Sender: `Bouléplan <acesso@bouleplan.davisoares.com.br>`. Staging emails get the `[homolog] ` subject prefix automatically.

### Sentry

Create two projects, **Java** (API) and **Next.js** (web). Copy each DSN. Both apps send no personal data, and `environment` and `release` (the commit SHA) are set from the deploy.

### Backups

**Age key.** Generate it on your own machine, not on the server:

```bash
age-keygen -o bouleplan-backup.key
```

It prints the public key (`age1...`). Keep `bouleplan-backup.key` **offline** (password manager plus a printed or USB copy). Without it the backups cannot be read. The monthly restore drill needs the private key as well, so also paste the full file contents into the `restore-drill` GitHub environment secret `BACKUP_AGE_IDENTITY` (section 5). That is a deliberate second copy: anyone who can read that secret and the buckets can read your data.

**Server settings.** Fill in the bucket names (`OCI_BUCKET` is the Object Storage bucket, `R2_BUCKET` the R2 one) and the public key:

```bash
ssh -i bouleplan-deploy deploy@<VM_IP>
nano /srv/bouleplan/backup/config.env     # AGE_RECIPIENT, OCI_BUCKET, R2_BUCKET
```

**R2.** In Cloudflare, create a private R2 bucket (for example `bouleplan-backups`) and an **API token** with Object Read and Write on that bucket. Note the access key id, the secret and your account id.

**rclone remotes.** Create `/srv/bouleplan/backup/rclone.conf` (mode 600, owner `deploy`). The remote names `oci` and `r2` are fixed:

```ini
[oci]
type = s3
provider = Other
access_key_id = <OCI customer secret key: access key>
secret_access_key = <OCI customer secret key: secret>
endpoint = https://<namespace>.compat.objectstorage.sa-saopaulo-1.oraclecloud.com
region = sa-saopaulo-1
no_check_bucket = true

[r2]
type = s3
provider = Cloudflare
access_key_id = <R2 access key id>
secret_access_key = <R2 secret>
endpoint = https://<account id>.r2.cloudflarestorage.com
acl = private
no_check_bucket = true
```

Check both with the bucket names: `rclone --config /srv/bouleplan/backup/rclone.conf lsf oci:<bucket>` and `... lsf r2:<bucket>` must run without errors (an empty listing is fine). Do not use `lsd`: a bucket-scoped token may not be allowed to list buckets.

Retention is done by the backup script (7 daily, 4 weekly, 6 monthly), so no bucket lifecycle rules are needed.

### UptimeRobot

Create two HTTPS monitors, `https://bouleplan.davisoares.com.br/healthz` and `https://homolog.bouleplan.davisoares.com.br/healthz`, every 5 minutes, alerting your email. `/healthz` answers 200 only when the API is ready too.

## 5. GitHub

### Packages

The first Deploy run creates the two packages as private. After that run publishes, open each package (`bouleplan-api`, `bouleplan-web`) under your profile's Packages, then Package settings, and **change visibility to Public**. Then re-run the failed Deploy jobs.

### Environments

Settings, Environments. Create `staging`, `production` and `restore-drill`. On all three, set **Deployment branches and tags** to **Selected branches and tags** and add `main`, so no other branch can read the secrets. On `production`, turn on **Required reviewers** and add yourself. `staging` and `restore-drill` have no reviewer, but hold the same SSH key as `production`: whoever can run a workflow from `main` has that key, whatever the environment. The Deploy workflow reads the values from the environment of the job, so each environment holds its own.

| Name | Kind | `staging` | `production` | `restore-drill` | Value |
| --- | --- | :-: | :-: | :-: | --- |
| `SSH_PRIVATE_KEY` | secret | yes | yes | yes | Contents of `bouleplan-deploy` (the private key) |
| `SSH_KNOWN_HOSTS` | secret | yes | yes | yes | Contents of `known_hosts.txt` from section 2 |
| `SSH_HOST` | variable | yes | yes | yes | `<VM_IP>` (or a DNS name that the pinned host key line also names) |
| `APP_HOST` | variable | yes | yes | no | `homolog.bouleplan.davisoares.com.br` / `bouleplan.davisoares.com.br` |
| `DB_NAME` | variable | yes | yes | no | `bouleplan` |
| `DB_USERNAME` | variable | yes | yes | no | `bouleplan` |
| `DB_PASSWORD` | secret | yes | yes | no | A long random password, different per environment. PostgreSQL applies it only when the volume is first created |
| `BOULEPLAN_OWNER_EMAIL` | variable | yes | yes | no | Your email: owns the data that predates sign-in |
| `BOULEPLAN_SIGNUP` | variable | yes | yes | no | `invite` (or `open`) |
| `BOULEPLAN_INVITED_EMAILS` | variable | yes | yes | no | Comma-separated emails allowed to sign up |
| `SMTP_HOST` | variable | yes | yes | no | `smtp.resend.com` |
| `SMTP_PORT` | variable | yes | yes | no | `465` |
| `SMTP_USERNAME` | variable | yes | yes | no | `resend` |
| `SMTP_PASSWORD` | secret | yes | yes | no | The Resend API key |
| `SMTP_FROM` | variable | yes | yes | no | `Bouléplan <acesso@bouleplan.davisoares.com.br>` |
| `GOOGLE_CLIENT_ID` | variable | yes | yes | no | From section 6 (empty hides the Google button) |
| `GOOGLE_CLIENT_SECRET` | secret | yes | yes | no | From section 6 (may be empty) |
| `API_SENTRY_DSN` | secret | yes | yes | no | DSN of the Java project (empty turns Sentry off) |
| `WEB_SENTRY_DSN` | secret | yes | yes | no | DSN of the Next.js project (empty turns Sentry off) |
| `BACKUP_AGE_IDENTITY` | secret | no | no | yes | Full contents of `bouleplan-backup.key` |

Values with a single quote or a line break are rejected by the workflow (they cannot be written safely to `.env`). `APP_BASE_URL` is derived as `https://<APP_HOST>`. `SENTRY_ENVIRONMENT`, the staging subject prefix, memory limits and the proxy alias come from `deploy/app/defaults.<env>.env`.

## 6. Google sign-in

In Google Cloud, create an OAuth client (type Web application) on a consent screen of your project. Use one client for both hosts, with:

- Authorized JavaScript origins: `https://bouleplan.davisoares.com.br` and `https://homolog.bouleplan.davisoares.com.br`.
- Authorized redirect URIs: `https://bouleplan.davisoares.com.br/api/auth/google/callback` and `https://homolog.bouleplan.davisoares.com.br/api/auth/google/callback`.

Put the client id and secret in the GitHub environments (section 5).

## 7. Operations

### First deploy

1. Merge to `main` (or re-run the latest Deploy). The `Deploy` workflow runs after CI is green: it publishes both images, deploys staging, then waits for you to approve production.
2. Make the packages public (section 5), re-run failed jobs, and check `https://homolog.bouleplan.davisoares.com.br/entrar`.
3. Approve the production job (Actions, the run, Review deployments). The first production deploy has no database to dump yet, and says so. With several pending production approvals, approve only the newest and reject the older ones, so production never goes back to an older commit.
4. Check that the timer is scheduled and run one backup by hand. The `deploy` user has no `sudo`: log in as `ubuntu` (`ssh -i <your ubuntu key> ubuntu@<VM_IP>`) for these commands:

   ```bash
   systemctl list-timers bouleplan-backup.timer
   sudo systemctl start bouleplan-backup.service && journalctl -u bouleplan-backup.service -n 20 --no-pager
   ```

5. Run the **Restore drill** workflow (Actions, Run workflow). It must end green before you rely on the backups. It also runs monthly on day 1 at 12:17 UTC, hours after the 03:00 backup. GitHub switches off scheduled workflows in a public repository after 60 days without repository activity: if the drill stops arriving, open the workflow in Actions and re-enable it.

### Logs and status

```bash
cd /srv/bouleplan/prod/release     # or staging
docker compose -p bouleplan-prod -f compose.prod.yaml -f deploy/app/compose.server.yaml \
  --env-file deploy/app/defaults.production.env --env-file ../.env logs -f --tail 100 api
docker compose -f /srv/bouleplan/edge/compose.yaml logs --tail 100 caddy   # JSON access log
systemctl --failed          # as the ubuntu login
```

### Rollback

Actions, **Deploy**, Run workflow: choose the environment and the full commit SHA of an earlier commit that was published (the SHAs of past runs are in the Actions list). It skips the build and deploys the existing `sha-<sha>` images, with the same approval and smoke check rules (production first takes a dump). Use a SHA from step 14 or later: older commits have no `deploy/` directory.

If the bad release also ran a migration, the old images may not work with the new schema. Restore the pre-deploy dump first (it is the production database as it was just before the bad deploy), then roll back the images:

```bash
ssh -i bouleplan-deploy deploy@<VM_IP>
cd /srv/bouleplan/prod/release
c() { docker compose -p bouleplan-prod -f compose.prod.yaml -f deploy/app/compose.server.yaml \
  --env-file deploy/app/defaults.production.env --env-file ../.env "$@"; }
ls -t ../predeploy                        # <UTC timestamp>-<sha>.dump, taken just before deploying <sha>; the newest 5 are kept
c stop api web
c exec -T db sh -c 'dropdb -U "$POSTGRES_USER" "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'
c exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --exit-on-error' < ../predeploy/<timestamp>-<sha>.dump
```

Then run the rollback workflow. Data written between the bad deploy and the restore is lost.

A production deploy or rollback stops at the dump step when the database volume exists but `db` is not running (it never deploys without a dump). Start it with `c up -d db`, or fix whatever stopped it, then re-run the job.

### Manual restore from a backup

For a lost server or corrupted data. On any machine with `rclone` and `age` (the server has both) and the offline key:

```bash
rclone --config /srv/bouleplan/backup/rclone.conf lsf oci:<bucket>/daily | sort | tail -3   # or r2:<bucket>
rclone --config /srv/bouleplan/backup/rclone.conf copyto oci:<bucket>/daily/<name>.dump.age /tmp/restore.dump.age
age -d -i bouleplan-backup.key -o /tmp/restore.dump /tmp/restore.dump.age
```

Then stop the app and load it into the production database exactly as in the rollback commands above, with `< /tmp/restore.dump`, and start the app again with the **Deploy** rollback workflow (or `c up -d` after exporting `API_IMAGE` and `WEB_IMAGE`). Delete `/tmp/restore.dump*` afterwards. For a new, empty server: run sections 2 and 5, deploy once, then restore.

### Rotating keys

- **Backup age key.** Run `age-keygen` again, put the new public key in `config.env` and the new key file in `BACKUP_AGE_IDENTITY`, and store the new private key offline. **Keep the old private key** until the last dump encrypted with it has aged out (6 months), or restore them and re-encrypt.
- **Deploy SSH key.** Generate a new pair, append the new public key to `/home/deploy/.ssh/authorized_keys`, update `SSH_PRIVATE_KEY` in all three environments, deploy once, then remove the old line.
- **Database password.** Run `ALTER USER` inside the database container, then update `DB_PASSWORD` and deploy (changing only the secret does nothing to an existing volume).
- **Resend, OCI, R2 and Sentry keys.** Create the new key, update the GitHub secret or `rclone.conf`, deploy or run a backup, then revoke the old key.

### Updating Caddy

Dependabot proposes new Caddy images for `deploy/edge/compose.yaml` (after the 14-day cooldown). After merging one, run on the server as `ubuntu`: `cd bouleplan && git pull && sudo deploy/server/bootstrap.sh "<deploy public key>"`.

## 8. What the pipeline checks

CI's `deploy-config` job runs `actionlint`, `shellcheck`, `caddy validate` (with a generated site file for each environment) and `docker compose config` for both environments, so a broken workflow, script or proxy config fails the pull request. The `arm64` job starts the production images on an arm64 runner and expects 200 from `/healthz` and `/entrar`.

## 9. Moving to another host (Contabo or any x86 or arm64 VPS)

The images are multi-arch and nothing depends on OCI except the object storage bucket, which stays valid from anywhere.

1. Create the VPS with Ubuntu 24.04, open ports 22, 80 and 443 (and UDP 443) in its provider firewall, and run section 2 on it.
2. Copy `/srv/bouleplan/backup/config.env` and `rclone.conf` to the new server (or recreate them), mode 600 and owned by `deploy`.
3. Point both A records at the new IP. Lower the TTL a day earlier to make the switch quick.
4. Update `SSH_HOST` and `SSH_KNOWN_HOSTS` in the three GitHub environments.
5. Restore the latest backup on the new server (manual restore above), then run **Deploy** for the current SHA to staging and production. Caddy issues new certificates on the first request.
6. Check `/healthz`, run the restore drill, and delete the old VM.
