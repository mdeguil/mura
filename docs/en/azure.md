# Hosting Mura on Azure

**English** | [Français](../fr/azure.md)

This guide installs Mura on a small Azure virtual machine, with HTTPS, and updates it from GitHub Actions. It is written for an **Azure for Students** subscription ($100 of credit, no credit card), but works with any subscription.

## Why a virtual machine

Mura is three programs: a Spring Boot backend (Java 21), a PostgreSQL database and a React frontend served by nginx, which forwards `/api` to the backend. The backend needs an SMTP mail server.

| Option | Estimated monthly cost | Verdict |
|---|---|---|
| **One B1s or B2ats v2 Linux VM** running the repository's `docker compose` | **$0 for 12 months** (750 free hours a month), then about $10-15 | Chosen: the same setup as anywhere else, Caddy handles HTTPS, nothing to pay the first year. |
| App Service F1 (free) | $0 | Unusable: 60 CPU minutes a day and the app goes to sleep; a Java backend does not fit. |
| App Service B1 + PostgreSQL Flexible Server | about $13 + $0 the first year (B1ms free 750 h), then about $15 | More managed, but it eats the credit from the first month and needs everything reconfigured (no compose). |
| Container Apps + PostgreSQL Flexible Server | $0 to about $25 depending on settings | Scaled to zero, every first visit waits 15 to 30 s for Java to start; with one replica always on, the free grant is exceeded. |
| Static Web Apps (free) for the frontend | $0 | Only solves the easy half: the backend and the database still need a home. |

The amounts are estimates at the time of writing: check them in the [pricing calculator](https://azure.microsoft.com/pricing/calculator/).

## Before you start

- **1 GiB of memory is tight.** The free sizes (B1s, B2ats v2) have 1 GiB. [`docker-compose.azure.yml`](../../docker-compose.azure.yml) caps Java at 384 MiB and PostgreSQL's cache at 64 MiB, and the machine gets 2 GiB of swap. That is enough for a few dozen people, not for a large instance. For the same reason the images are **not** built on the VM (Maven and npm would run out of memory) but by GitHub Actions.
- **No surprise bill, but a hard stop.** Azure for Students has no credit card: when the credit runs out or expires, the resources are stopped and Mura goes offline until the offer is renewed or the subscription upgraded.
- **Free lasts 12 months, not $100.** The 750 VM hours a month, two 64 GiB P6 disks and the public IP address are free for 12 months. Anything beyond (a second VM, a bigger disk, another size) is paid from the credit. Check **Education > Free services** for the VM sizes listed there before choosing one.
- **Backups are yours to make.** The database lives on the VM's disk. If the VM is deleted, everything is lost: follow [backup.md](backup.md) and copy the backups off the VM.
- **Port 25 is blocked** outbound by Azure. Use your SMTP provider on port 587 or 465 ([smtp.md](smtp.md)).

## 1. Create the virtual machine

In the [Azure portal](https://portal.azure.com), **Virtual machines > Create > Azure virtual machine**.

**Basics tab**

1. **Subscription**: Azure for Students. **Resource group**: *Create new*, `mura`. Everything you create goes in it, so it can all be deleted at once.
2. **Name**: `mura`. **Region**: *France Central* or *West Europe*. If Azure refuses the region ("RequestDisallowedByAzure"), the student subscription only allows some regions: pick another from the list.
3. **Image**: *Ubuntu Server 24.04 LTS - x64 Gen2*.
4. **Size**: *See all sizes*, then one marked **free services eligible**: `Standard_B2ats_v2` if offered, otherwise `Standard_B1s`. Do not pick another one: it would be paid.
5. **Authentication type**: *SSH public key*. **Username**: `mura`. **Key source**: *Generate new key pair*, named `mura-key`.
6. **Public inbound ports**: *Allow selected ports*, then **SSH (22)**, **HTTP (80)** and **HTTPS (443)**.

**Disks tab**

7. **OS disk size**: *64 GiB (P6)*, type *Premium SSD*. That is the size the free offer covers.

**Advanced tab**

8. **Custom data**: paste the whole of [`scripts/azure/cloud-init.yml`](../../scripts/azure/cloud-init.yml). On first boot the VM installs Docker, creates the swap, turns on security updates and clones Mura into `/srv/mura`.

**Review + create**, then **Create**. Azure offers to **download the private key** (`mura-key.pem`): do it, it is only offered once. Keep it safe, it opens the VM.

## 2. Give the VM a name

Let's Encrypt needs a domain name. Azure gives one for free:

1. Open the VM, then click its **public IP address**.
2. **Configuration > DNS name label**: for example `mura-mateo`. Save.
3. The full name appears, for example `mura-mateo.francecentral.cloudapp.azure.com`. That is your instance's address.

With a domain of your own, create an `A` record to the VM's IP address at your registrar instead.

## 3. Configure Mura on the VM

Wait 5 minutes for the VM to finish setting up, then connect from your computer:

```bash
chmod 600 mura-key.pem          # on macOS and Linux
ssh -i mura-key.pem mura@mura-mateo.francecentral.cloudapp.azure.com
```

Check the setup is finished (`status: done`) and that Docker and the swap are there:

```bash
cloud-init status --wait
docker --version
swapon --show
```

If `docker` answers "permission denied", sign out and back in (joining the `docker` group takes effect at the next sign-in).

Then create the `.env` file with the assistant:

```bash
cd /srv/mura
python3 scripts/configure_env.py
```

When it asks for the address, give `https://` followed by the name from step 2. Then add the three Azure lines:

```bash
cat >> .env <<'END'
COMPOSE_FILE=docker-compose.yml:docker-compose.https.yml:docker-compose.azure.yml
MURA_IMAGE_OWNER=mdeguil
MURA_IMAGE_TAG=latest
END
```

`MURA_IMAGE_OWNER` is the GitHub account that builds the images (in lowercase).

## 4. Connect GitHub Actions

In the GitHub repository, **Settings > Secrets and variables > Actions > New repository secret**, create three secrets:

| Secret | Value |
|---|---|
| `AZURE_VM_HOST` | the name from step 2, without `https://` |
| `AZURE_VM_USER` | `mura` |
| `AZURE_VM_SSH_KEY` | the whole of `mura-key.pem`, including the `-----BEGIN` and `-----END` lines |

Optional, **Variables** tab: the `VITE_LEGAL_*` variables of [`.env.example`](../../.env.example) for the legal pages. They are baked into the frontend when GitHub builds it, not read from the VM's `.env`. For the host: `VITE_LEGAL_HOST_NAME` = `Microsoft Ireland Operations Limited`, `VITE_LEGAL_HOST_ADDRESS` = `One Microsoft Place, South County Business Park, Leopardstown, Dublin 18, Ireland`.

## 5. Deploy

**Actions > Deploy - Azure > Run workflow**. The workflow ([`deploy-azure.yml`](../../.github/workflows/deploy-azure.yml)):

1. builds the backend and frontend images and publishes them to the GitHub Container Registry (`ghcr.io`);
2. connects to the VM over SSH and backs up the database and the note files to `/srv/mura/sauvegardes/avant-deploiement-*`. It keeps the last 5 and stops without changing anything if the backup fails. To restore one, follow [backup.md](backup.md#restoring-a-backup);
3. moves `/srv/mura` to the deployed version, pulls the images and restarts Mura.

The first run takes 5 to 10 minutes. Then open `https://mura-mateo.francecentral.cloudapp.azure.com`: Caddy obtains the certificate on the first visit. Sign up with the address set in `MURA_ADMIN_EMAIL` to become the administrator.

Deploying is manual: it does not run on every `push`, so code whose tests have not run does not go live. The comment at the top of the workflow shows how to make it automatic.

## Day to day

- **Sign-up by invitation**: in `/srv/mura/.env`, `MURA_REGISTRATION=invitation`, then `docker compose up -d backend`. Invitations are sent from *Administration > Invitations* ([setup.md](setup.md#sign-up-by-invitation)).
- **Logs**: `cd /srv/mura && docker compose logs -f backend` (or `caddy`, `db`).
- **Memory**: `free -h` and `docker stats --no-stream`. If swap is heavily used and Mura slows down, the VM is too small.
- **Go back to an earlier version**: in `.env`, replace `MURA_IMAGE_TAG=latest` with the commit id you want, then `docker compose up -d`.
- **Credit**: the portal's **Education** page. Nothing but the VM, its disk and its IP address should show in **Cost Management > Cost analysis**.
- **Turn the VM off** without deleting it: **Stop** in the portal (the state must read "Stopped (deallocated)", otherwise it is still billed). The IP address and the disk stay.
- **Delete everything**: delete the `mura` resource group. Irreversible, database included.
