# Journal des versions

[English](CHANGELOG.md) | **Français**

Chaque version de Mura, la plus récente en premier. Le format suit [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) et les numéros suivent le [versionnage sémantique](https://semver.org/lang/fr/) : une nouvelle fonctionnalité fait monter le chiffre du milieu, une correction le dernier.

## [1.5.0]

### Ajouté

- Un onglet **Notes** dans chaque projet. Une note a un titre, du texte et des fichiers : les images s'affichent en vignettes, les autres fichiers (PDF, Word, Excel, PowerPoint, OpenDocument, texte, CSV, ZIP) sont listés pour être téléchargés. On dépose les fichiers sur la note ou on les choisit, plusieurs à la fois ; sur téléphone, le sélecteur propose aussi l'appareil photo. Chaque membre du projet lit, écrit et supprime les notes, comme pour les tâches.
- Un fichier pèse au plus 10 Mo, et l'ensemble des fichiers d'un projet au plus 500 Mo, ce que `MURA_PROJECT_STORAGE_MB` permet de changer. Les fichiers SVG et HTML sont refusés, et chaque fichier est téléchargé plutôt qu'ouvert dans le navigateur.
- L'export des données d'un compte contient maintenant les notes que la personne a écrites.

### Mise à jour

- Les fichiers sont rangés dans un nouveau volume Docker, `uploads_data`, créé par `docker compose up -d`. **Sauvegarde-le avec la base** : [docs/fr/backup.md](docs/fr/backup.md) donne les commandes, et la ligne `cron` quotidienne y a été mise à jour.
- nginx accepte maintenant des requêtes jusqu'à 11 Mo sur `/api` : reconstruis l'image du frontend (`docker compose up -d --build`, ou récupère les nouvelles images sur Azure).

## [1.4.0]

### Modifié

Mura s'utilise maintenant sur téléphone et sur tablette. Chaque page a été vérifiée à 320, 375 et 768 pixels de large, et aucune ne dépasse plus de l'écran.

- L'en-tête d'un projet place ses boutons sous son nom au lieu de les pousser hors de l'écran.
- Sur téléphone et tablette, le tableau des tâches montre une colonne à la fois, qu'on fait défiler sur le côté, l'archive en dernier, au lieu d'empiler les colonnes sur une page interminable. Les quatre colonnes côte à côte s'affichent à partir de 1024 pixels.
- Le diagramme de Gantt défile sur le côté sur un écran étroit, les noms des tâches restant visibles, au lieu d'écraser les barres sur quelques pixels.
- La navigation par mois et la légende du planning passent sur deux lignes quand il le faut.
- La fenêtre d'une tâche et les formulaires de projet occupent tout l'écran d'un téléphone.
- Les petits boutons des cartes de tâche sont plus grands au toucher, et les champs de saisie ne font plus zoomer l'iPhone.

## [1.3.0]

### Ajouté

- Un bouton « Exporter (.xlsx) » dans l'onglet Tâches d'un projet télécharge toutes ses tâches, actives et archivées, dans un fichier Excel, qui s'ouvre aussi dans Google Sheets et LibreOffice. Une première feuille liste chaque tâche avec son statut, sa priorité, ses dates, ses responsables, ses sous-tâches faites, et ses dates de création, de démarrage et de fin ; une seconde feuille liste les sous-tâches. Les titres et les valeurs sont dans la langue de la personne qui télécharge, avec un filtre sur chaque colonne.

## [1.2.0]

### Ajouté

- Une tâche peut avoir plusieurs responsables, jusqu'à 20, tous membres du projet. Le sélecteur coche et décoche les personnes sans se fermer, pour en choisir plusieurs d'un coup ; les cartes montrent jusqu'à trois avatars et tous les noms.

### Modifié

- Quand quelqu'un quitte un projet ou que son compte est supprimé, les tâches dont il était responsable restent à leurs autres responsables, s'il y en a. Les fenêtres de confirmation le disent.

## [1.1.0]

### Ajouté

- Une priorité sur chaque tâche : Basse, Normale, Haute ou Urgente, Normale par défaut. On la choisit à la création et on la change depuis la fenêtre de la tâche ; chaque colonne du tableau montre d'abord les tâches les plus pressantes, et les cartes affichent toute priorité autre que Normale.
- Le nom et la description d'une tâche se modifient après sa création, depuis sa fenêtre, avec son statut, sa priorité, ses dates et son responsable, le tout enregistré d'un coup.
- Les sous-tâches se renomment (un clic dessus) et se réordonnent (en les faisant glisser par leur poignée, ou Espace puis les flèches au clavier).

### Modifié

- Une tâche peut passer de n'importe quel statut à n'importe quel autre, retour en arrière compris : une tâche terminée par erreur se rouvre. Chaque changement, en avant ou en arrière, figure dans l'historique de la tâche avec sa date et son heure. Une tâche ne peut toujours pas être terminée tant qu'une de ses sous-tâches reste ouverte.
- Ajouter une sous-tâche à une tâche terminée, ou décocher l'une de ses sous-tâches, la fait repasser En cours, puisqu'elle n'est plus finie.
- Le bouton de suppression d'une sous-tâche est toujours visible, pour être accessible sur un écran tactile.

## [1.0.1]

La version en service avant l'ouverture de ce journal. Mura proposait alors :

- des projets avec leurs informations, leur équipe, leurs invitations et leur statut, archivés ou supprimés par leur propriétaire ;
- des tâches avec une date de début et de fin, un responsable, des sous-tâches et l'historique de leur statut, sur un tableau et dans un planning (diagramme de Gantt et calendrier du mois) ;
- des groupes de personnes, le carnet, les notifications ;
- l'administration des comptes, des groupes, des types de projet et des invitations à s'inscrire ;
- l'interface en français et en anglais, un thème clair et un thème sombre.
