# Architecture

[English](../en/architecture.md) | **Français**

## Vue d'ensemble

Mura suit une architecture client/serveur classique, avec un frontend et un backend découplés.

```
┌─────────────────┐        ┌──────────────────────┐        ┌────────────┐
│  React (Vite)   │──HTTP──│  Spring Boot REST API │──JPA───│ PostgreSQL │
│  + Tailwind CSS │        │  + Spring Security    │        │            │
│  + Zustand      │        │  + Flyway             │        │            │
└─────────────────┘        └──────────────────────┘        └────────────┘
```

## Backend (Spring Boot)

Les paquets sont organisés **par fonctionnalité**, pas par couche :

- `auth/` — connexion, inscription, réglages du compte, export des données (RGPD)
- `signup/` — invitations à créer un compte
- `admin/` — comptes et groupes vus par un administrateur
- `member/` — profils des utilisateurs, annuaire et carnet
- `group/` — groupes de personnes, ajoutés d'un coup à un projet
- `project/` — projets, membres, rôles et invitations, types de projet
- `task/` — tâches, sous-tâches, responsables, priorités, export `.xlsx`
- `note/` — notes d'un projet et fichiers joints
- `notification/` — la cloche
- `mail/` — e-mails, envoyés une fois la transaction validée
- `common/` — configuration JWT, sécurité, gestion des exceptions, messages (fr/en)

Chaque fonctionnalité contient : `Entity`, `Repository`, `Service`, `Controller`, `DTO`.

## Frontend (React)

- **Routage** : React Router v6
- **État** : Zustand (léger, sans code superflu)
- **Appels d'API** : Axios avec un intercepteur JWT
- **Glisser-déposer** : @hello-pangea/dnd (fork maintenu de react-beautiful-dnd)
- **Style** : Tailwind CSS

## Authentification

Authentification par JWT :
1. L'utilisateur se connecte → le backend renvoie un JWT signé
2. Le frontend garde le JWT dans le localStorage via Zustand persist
3. L'intercepteur Axios ajoute automatiquement `Authorization: Bearer <token>` à toutes les requêtes
4. Une réponse 401 déclenche la déconnexion automatique et la redirection vers `/login`

## Fichiers joints aux notes

Les octets ne sont pas dans la base. `note/AttachmentStorage` les écrit sous `mura.uploads.dir` (`/data/uploads` dans Docker, volume `uploads_data`), un dossier par projet, chaque fichier nommé par une clé aléatoire : le nom d'origine n'est gardé que comme texte, jamais utilisé comme chemin. Le disque est tenu en phase avec la transaction à la main : un fichier écrit pour une transaction annulée est effacé, et un fichier ou le dossier d'un projet n'est effacé qu'une fois la suppression validée.

Seules certaines extensions sont acceptées (images, PDF, Office et OpenDocument, texte, CSV, ZIP ; jamais SVG ni HTML), 10 Mo par fichier, `MURA_PROJECT_STORAGE_MB` par projet. Les téléchargements partent toujours en pièce jointe avec `X-Content-Type-Options: nosniff`, en `application/octet-stream` sauf pour les images ; la page affiche les images depuis des adresses `blob:`, que la CSP autorise.

## Migrations de la base

Tout changement de schéma passe par des migrations **Flyway** dans `backend/src/main/resources/db/migration/`.  
Convention de nommage : `V{version}__{description}.sql` (par exemple `V2__add_card_attachments.sql`)
