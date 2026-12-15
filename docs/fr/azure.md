# Héberger Mura sur Azure

[English](../en/azure.md) | **Français**

Ce guide installe Mura sur une petite machine virtuelle Azure, avec HTTPS, et la met à jour depuis GitHub Actions. Il est pensé pour un abonnement **Azure for Students** (100 $ de crédit, sans carte bancaire), mais marche avec n'importe quel abonnement.

## Pourquoi une machine virtuelle

Mura, c'est trois programmes : un backend Spring Boot (Java 21), une base PostgreSQL et un frontend React servi par nginx, qui transmet `/api` au backend. Le backend a besoin d'un serveur d'e-mails SMTP.

| Option | Coût mensuel estimé | Verdict |
|---|---|---|
| **Une VM Linux B1s ou B2ats v2** avec le `docker compose` du dépôt | **0 $ pendant 12 mois** (offre gratuite 750 h/mois), puis ~10-15 $ | Retenue : même configuration que partout ailleurs, Caddy fait le HTTPS, coût nul la première année. |
| App Service F1 (gratuit) | 0 $ | Inutilisable : 60 minutes de CPU par jour et l'application s'endort ; un backend Java ne tient pas dans ces limites. |
| App Service B1 + PostgreSQL Flexible Server | ~13 $ + 0 $ la 1ʳᵉ année (B1ms gratuit 750 h), puis ~15 $ | Plus « managé », mais le crédit est consommé dès le premier mois et il faut tout reconfigurer (pas de compose). |
| Container Apps + PostgreSQL Flexible Server | 0 à ~25 $ selon le réglage | En « scale to zero », chaque première visite attend 15 à 30 s le démarrage de Java ; avec une instance toujours allumée, le quota gratuit est dépassé. |
| Static Web Apps (gratuit) pour le frontend | 0 $ | Ne règle que la moitié facile : il faut quand même héberger le backend et la base. |

Les montants sont des estimations à la date d'écriture : vérifie-les dans la [calculatrice de prix](https://azure.microsoft.com/fr-fr/pricing/calculator/).

## Ce qu'il faut savoir avant de commencer

- **1 Gio de mémoire, c'est juste.** Les tailles gratuites (B1s, B2ats v2) ont 1 Gio. [`docker-compose.azure.yml`](../../docker-compose.azure.yml) limite Java à 384 Mio et PostgreSQL à 64 Mio de cache, et la machine reçoit 2 Gio de swap. C'est suffisant pour quelques dizaines de personnes, pas pour une grosse instance. Pour la même raison, les images ne sont **pas** construites sur la VM (Maven et npm y manqueraient de mémoire) mais par GitHub Actions.
- **Pas de facture surprise, mais un arrêt brutal.** Azure for Students n'a pas de carte bancaire : quand le crédit est épuisé ou expire (le 30/11/2027 pour toi), les ressources sont arrêtées. Mura devient alors injoignable jusqu'à ce que tu renouvelles l'offre ou passes à un abonnement payant.
- **Le gratuit dure 12 mois, pas 100 $.** Les 750 h/mois de VM, les deux disques P6 de 64 Gio et l'adresse IP publique sont gratuits pendant 12 mois. Tout ce qui dépasse (une deuxième VM, un disque plus gros, une autre taille) est payé sur le crédit. Vérifie dans **Education > Services gratuits** quelles tailles de VM y figurent avant de choisir.
- **Les sauvegardes sont à ta charge.** La base vit sur le disque de la VM. Si la VM est supprimée, tout est perdu : suis [backup.md](backup.md) et copie les sauvegardes hors de la VM.
- **Le port 25 est bloqué** en sortie par Azure. Utilise ton fournisseur SMTP sur le port 587 ou 465 ([smtp.md](smtp.md)).

## 1. Créer la machine virtuelle

Dans le [portail Azure](https://portal.azure.com), **Machines virtuelles > Créer > Machine virtuelle Azure**.

**Onglet Informations de base**

1. **Abonnement** : Azure for Students. **Groupe de ressources** : *Créer nouveau*, `mura`. Tout ce que tu crées ira dedans, ce qui permet de tout supprimer d'un coup.
2. **Nom** : `mura`. **Région** : *France Central* ou *West Europe*. Si Azure refuse la région (« RequestDisallowedByAzure »), l'abonnement étudiant n'autorise que certaines régions : choisis-en une autre de la liste.
3. **Image** : *Ubuntu Server 24.04 LTS - x64 Gen2*.
4. **Taille** : *Voir toutes les tailles*, puis une taille marquée **éligible au service gratuit** : `Standard_B2ats_v2` si elle est proposée, sinon `Standard_B1s`. N'en prends pas une autre : elle serait payante.
5. **Type d'authentification** : *Clé publique SSH*. **Nom d'utilisateur** : `mura`. **Source de clé** : *Générer une nouvelle paire de clés*, nom `mura-key`.
6. **Ports d'entrée publics** : *Autoriser les ports sélectionnés*, puis **SSH (22)**, **HTTP (80)** et **HTTPS (443)**.

**Onglet Disques**

7. **Taille du disque du système d'exploitation** : *64 Gio (P6)*, type *SSD Premium*. C'est la taille comprise dans l'offre gratuite.

**Onglet Avancé**

8. **Données personnalisées** : colle tout le contenu de [`scripts/azure/cloud-init.yml`](../../scripts/azure/cloud-init.yml). Au premier démarrage, la VM installe Docker, crée le swap, active les mises à jour de sécurité et clone Mura dans `/srv/mura`.

**Vérifier + créer**, puis **Créer**. Azure propose de **télécharger la clé privée** (`mura-key.pem`) : fais-le, elle n'est proposée qu'une fois. Garde-la à l'abri, elle donne accès à la VM.

## 2. Donner un nom à la VM

Let's Encrypt a besoin d'un nom de domaine. Azure en donne un gratuitement :

1. Ouvre la VM, puis clique sur son **adresse IP publique**.
2. **Configuration > Étiquette du nom DNS** : par exemple `mura-mateo`. Enregistre.
3. Le nom complet s'affiche, par exemple `mura-mateo.francecentral.cloudapp.azure.com`. C'est l'adresse de ton instance.

Si tu as ton propre domaine, crée plutôt chez ton registraire un enregistrement `A` vers l'adresse IP de la VM.

## 3. Configurer Mura sur la VM

Attends 5 minutes que la VM finisse de s'installer, puis connecte-toi depuis ton ordinateur :

```bash
chmod 600 mura-key.pem          # sous macOS et Linux
ssh -i mura-key.pem mura@mura-mateo.francecentral.cloudapp.azure.com
```

Vérifie que l'installation est finie (`status: done`) et que Docker et le swap sont là :

```bash
cloud-init status --wait
docker --version
swapon --show
```

Si `docker` répond « permission denied », déconnecte-toi et reconnecte-toi (l'ajout au groupe `docker` prend effet à la connexion suivante).

Crée ensuite le fichier `.env` avec l'assistant :

```bash
cd /srv/mura
python3 scripts/configurer_env.py
```

À la question de l'adresse, donne `https://` suivi du nom de l'étape 2. Puis ajoute les trois lignes propres à Azure :

```bash
cat >> .env <<'FIN'
COMPOSE_FILE=docker-compose.yml:docker-compose.https.yml:docker-compose.azure.yml
MURA_IMAGE_OWNER=mdeguil
MURA_IMAGE_TAG=latest
FIN
```

`MURA_IMAGE_OWNER` est le compte GitHub qui construit les images (en minuscules).

## 4. Brancher GitHub Actions

Dans le dépôt GitHub, **Settings > Secrets and variables > Actions > New repository secret**, crée trois secrets :

| Secret | Valeur |
|---|---|
| `AZURE_VM_HOST` | le nom de l'étape 2, sans `https://` |
| `AZURE_VM_USER` | `mura` |
| `AZURE_VM_SSH_KEY` | tout le contenu de `mura-key.pem`, lignes `-----BEGIN` et `-----END` comprises |

Facultatif, onglet **Variables** : les variables `VITE_LEGAL_*` de [`.env.example`](../../.env.example) pour les pages légales. Elles sont intégrées au frontend au moment où GitHub le construit, pas lues depuis le `.env` de la VM. Pour l'hébergeur : `VITE_LEGAL_HOST_NAME` = `Microsoft Ireland Operations Limited`, `VITE_LEGAL_HOST_ADDRESS` = `One Microsoft Place, South County Business Park, Leopardstown, Dublin 18, Irlande`.

## 5. Déployer

**Actions > Deploy - Azure > Run workflow**. Le workflow ([`deploy-azure.yml`](../../.github/workflows/deploy-azure.yml)) :

1. construit les images du backend et du frontend et les publie sur le GitHub Container Registry (`ghcr.io`) ;
2. se connecte à la VM en SSH et sauvegarde la base et les fichiers des notes dans `/srv/mura/sauvegardes/avant-deploiement-*`. Il garde les 5 dernières sauvegardes et s'arrête sans rien changer si la sauvegarde échoue. Pour restaurer l'une d'elles, suis [backup.md](backup.md#restaurer-une-sauvegarde) ;
3. met `/srv/mura` à la version déployée, télécharge les images et relance Mura.

Le premier lancement prend 5 à 10 minutes. Ensuite, ouvre `https://mura-mateo.francecentral.cloudapp.azure.com` : Caddy obtient le certificat à la première visite. Inscris-toi avec l'adresse mise dans `MURA_ADMIN_EMAIL` pour devenir administrateur.

Le déploiement est manuel : il ne part pas à chaque `push`, pour ne pas mettre en ligne du code dont les tests n'ont pas tourné. Le commentaire en tête du workflow explique comment le rendre automatique.

## Au quotidien

- **Inscription sur invitation** : dans `/srv/mura/.env`, `MURA_REGISTRATION=invitation`, puis `docker compose up -d backend`. Les invitations s'envoient depuis *Administration > Invitations* ([setup.md](setup.md#inscription-sur-invitation)).
- **Logs** : `cd /srv/mura && docker compose logs -f backend` (ou `caddy`, `db`).
- **Mémoire** : `free -h` et `docker stats --no-stream`. Si le swap est très utilisé et que Mura ralentit, la VM est trop petite.
- **Revenir à une version précédente** : dans `.env`, remplace `MURA_IMAGE_TAG=latest` par l'identifiant du commit voulu, puis `docker compose up -d`.
- **Crédit** : page **Education** du portail. Rien d'autre que la VM, son disque et son adresse IP ne devrait apparaître dans **Gestion des coûts > Analyse des coûts**.
- **Couper la VM** sans la supprimer : **Arrêter** dans le portail (l'état doit être « Arrêtée (désallouée) », sinon elle reste facturée). L'adresse IP et le disque restent.
- **Tout supprimer** : supprimer le groupe de ressources `mura`. Irréversible, base comprise.
