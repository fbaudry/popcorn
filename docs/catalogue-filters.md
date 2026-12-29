# Trier et rechercher sur Android TV

## Catalogue Films et Séries

Depuis **Tout voir**, la grille affiche quatre titres par rangée, sur trois rangées. Appuie sur ↑ depuis la première rangée ou sur ← depuis la première colonne pour rejoindre le bandeau. Utilise ← et → pour choisir **Trier**, **Filtres**, **Catégories**, **Langue**, **Ma liste**, **À reprendre** ou l’autre catalogue quand ces commandes sont disponibles. **Rubriques** donne accès à l’accueil et au direct. Depuis le bandeau, ↑ rejoint la recherche, les réglages et le profil, ↓ revient au titre sélectionné.

**Retour** ferme d’abord le panneau ouvert sans appliquer l’option en surbrillance. Depuis le bandeau, il redonne la main à la grille. Depuis une fiche, il retrouve le titre ouvert. Depuis les reprises ouvertes via le bandeau, il revient à la grille précédente.

Le tri peut être combiné avec les filtres disponibles dans le catalogue. **Titre A–Z** permet de rejoindre la première affiche d’une lettre avec **Aller à…**. **Sorties récentes** se fonde sur les dates de sortie renseignées. Les titres sans date s’affichent ensuite.

Le genre et la décennie viennent des données du fournisseur. **Non vus** apparaît dans Séries et conserve les titres sans épisode marqué vu ou associé à une reprise. La bibliothèque conserve la progression des films à reprendre et efface cette entrée après leur fin. Il n’existe donc pas de filtre fiable des films non vus pour cet historique.

**Temps dispo** et **Les plus courts** apparaissent dans Films lorsque la durée d’au moins un titre est connue grâce à une reprise ou à une fiche déjà consultée. Le temps disponible exclut les durées inconnues et propose la limite de 80 minutes lorsqu’elle inclut des films supplémentaires. Dans chaque vignette filtrée, la durée et l’heure de fin estimée supposent une lecture immédiate du film entier, selon l’horloge de l’appareil. Les séries n’ont pas de durée unique de lecture.

**Effacer les filtres et le tri** rétablit l’ordre du catalogue et efface les filtres, y compris la langue. La catégorie active reste sélectionnée. OK ouvre la fiche du titre, avec choix de la version si besoin. La lecture se lance depuis la fiche.

## Recherche

La loupe et **↑ maintenu** ouvrent la recherche. Un appui bref sur **↑** conserve la navigation habituelle. Depuis l’Accueil, **Partout** couvre le Direct, les films et les séries. Depuis un catalogue, **Rubrique** recherche dans sa catégorie ou liste active. **Filtrés** apparaît si des filtres supplémentaires réduisent la portée, ou si une sélection du Direct est active. Les compteurs correspondent à la requête saisie. Si un catalogue est indisponible, **Partout** conserve les autres résultats et propose **Réessayer**. Le compteur de l’onglet revient après récupération. Passe à **Rubrique** ou **Partout** sans ressaisir le texte. Retour depuis une fiche de résultat rétablit la recherche et le résultat sélectionné.

Le Direct recherche les chaînes et les noms d’émissions en cours ou à suivre dans les fenêtres de guide déjà disponibles. La recherche d’une émission à suivre indique son horaire. Son action **Voir la chaîne en direct** ouvre la chaîne actuelle.

## Données locales

Le catalogue Films garde son lecteur paginé pour l’ordre courant. Les métadonnées compactes sont préparées à l’ouverture de **Trier** ou **Filtres** et restent disponibles pendant un tri ou un filtre actif. Les genres sont projetés par lots avec une limite de taille. Les affiches et les détails suivent leur chargement à la demande. Les séries vues sont déduites des épisodes déjà marqués vus dans le profil actif. Room passe de la version 4 à 5 pour le catalogue et de 3 à 4 pour la bibliothèque. Ces migrations conservent les tables, les index et les données de chaque profil.

Pour revenir au comportement précédent après la première ouverture, rétablir le code des fonctionnalités en conservant les nouvelles versions Room et leurs migrations. L’ancien APK ne sait pas rétrograder ces bases.

## Vérification

Sur un appareil de développement, vérifie avec la télécommande uniquement.

1. Ouvre une catégorie de plus de douze titres, puis combine genre, décennie et tri A–Z. Utilise **Aller à…**, ouvre la fiche et reviens sur l’affiche. Efface les filtres et contrôle le compteur et la catégorie active.
2. Sur un catalogue synthétique contenant des films à reprendre avec des durées connues, active **Temps dispo** et contrôle l’heure de fin affichée. Dans Séries, marque un épisode vu, reviens au catalogue et contrôle **Non vus** dans deux profils.
3. Depuis une grille, utilise ↑ brièvement, puis maintiens ↑. Vérifie que le second geste ouvre la recherche sans déplacement préalable. Recherche un titre présent en dehors de la catégorie, élargis la portée et ouvre une fiche. Vérifie la conservation de la requête et du résultat au retour.
4. Depuis l’Accueil, cherche un titre ou une chaîne en **Partout**. Depuis le guide, vérifie la portée active et cherche une émission dont la fenêtre est déjà chargée.
