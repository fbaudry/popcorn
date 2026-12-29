# Trier et rechercher sur Android TV

## Catalogue Films et Séries

**Tout voir** ouvre quatre titres par rangée sur trois rangées. Une sélection de découverte conserve les titres du rail dans leur ordre d’origine. Si elle mélange films et séries, **Format** permet de les séparer. Les catalogues complets conservent leurs catégories, langues, listes et rubriques.

La grille et le bandeau utilisent la police et la densité de l’application. Le contour argenté apparaît dès la prise de focus. Seule l’image peut s’agrandir dans le cadre de l’affiche. Les commandes de tri et le choix des versions gardent leurs dimensions.

- ↑ depuis la première rangée ou ← depuis la première colonne rejoint le bandeau. ← et → parcourent ses commandes. ↑ revient au rail d’origine, ↓ rejoint la grille.
- OK ouvre les choix de tri ou de filtre. ← et → prévisualisent le résultat. Les effectifs tiennent compte des autres filtres et comptent une seule fois les éditions regroupées. OK valide et garde le bandeau actif, ↓ valide et rejoint les titres. ↑ ou **Retour** annule et restaure la position précédente.
- **Titre A–Z** active **Aller à** pour rejoindre la première affiche d’une lettre. **Sorties récentes** place les titres sans date à la fin. **Effacer** rétablit l’ordre initial et enlève les filtres et la langue, en gardant la catégorie active.
- OK sur une affiche ouvre sa fiche ou ses versions. **Retour** retrouve la même affiche. Depuis **À reprendre** ouvert par le bandeau, **Retour** rejoint la grille précédente.

**Temps dispo** ne propose que les plafonds qui changent la sélection parmi 20, 25, 30, 40, 45, 50, 60, 75, 80, 85, 90, 105, 120, 135 et 150 minutes. Les durées inconnues sont exclues par ce filtre et placées en fin de liste par **Les plus courts**. L’heure de fin suppose un départ immédiat depuis le début du film ou de l’épisode, selon l’horloge de l’appareil. La durée d’une série concerne l’épisode à reprendre ou le premier épisode renseigné par la fiche.

**Non vus** apparaît quand l’historique permet de distinguer des titres vus et non vus. Il écarte les lectures en cours, les séries avec un épisode marqué vu et les films dont la fin a été observée pendant la session du profil. La bibliothèque supprime la reprise d’un film terminé. Après redémarrage, cet historique des fins de films ne peut donc pas être reconstitué.

## Recherche

La loupe et **↑ maintenu** ouvrent la recherche. Un appui bref sur **↑** conserve la navigation habituelle. Depuis l’Accueil, **Partout** couvre le Direct, les films et les séries. Depuis un catalogue, **Rubrique** recherche dans sa catégorie ou liste active. **Filtrés** apparaît si des filtres supplémentaires réduisent la portée, ou si une sélection du Direct est active. Les compteurs correspondent à la requête saisie. Si un catalogue est indisponible, **Partout** conserve les autres résultats et propose **Réessayer**. Le compteur de l’onglet revient après récupération. Passe à **Rubrique** ou **Partout** sans ressaisir le texte. Retour depuis une fiche de résultat rétablit la recherche et le résultat sélectionné.

Le Direct recherche les chaînes et les noms d’émissions en cours ou à suivre dans les fenêtres de guide déjà disponibles. La recherche d’une émission à suivre indique son horaire. Son action **Guide TV** ouvre le guide sur la chaîne et le créneau de cette émission.

## Données locales

Le catalogue Films utilise son lecteur paginé dans l’ordre courant. La grille réutilise les affiches chargées avec chaque page. Seules les trois rangées visibles et, pendant le défilement, la rangée qui sort de l’écran sont composées. L’entrée dans le bandeau prépare les métadonnées locales en arrière-plan. Pour le tri, la grille réutilise les titres normalisés et les éditions déjà indexés dans la même révision Room. Le compteur de la grille regroupe les éditions comme les affiches. Si les index sont indisponibles, le lecteur de titres reprend la main. Les filtres réutilisent les durées des reprises et des fiches connues sans demander toutes les fiches au fournisseur.

Les clés des sélections mixtes associent le type et l’identifiant du fournisseur. Deux titres de types différents peuvent donc avoir le même numéro. Les filtres n’ajoutent aucune migration aux versions Room existantes, 5 pour le catalogue et 4 pour la bibliothèque. Pour revenir au comportement antérieur, rétablir le code des filtres avec ses raccordements à la navigation en conservant ces schémas.

## Vérification

Sur un appareil de développement, vérifie avec la télécommande uniquement.

1. Ouvre une catégorie de plus de douze titres, puis combine genre, décennie et tri A–Z. Utilise **Aller à**, ouvre la fiche et reviens sur l’affiche. Efface les filtres et contrôle le compteur et la catégorie active.
2. Sur un catalogue synthétique contenant des films à reprendre avec des durées connues, active **Temps dispo** et contrôle l’heure de fin affichée. Dans Séries, marque un épisode vu, reviens au catalogue et contrôle **Non vus** dans deux profils.
3. Depuis une grille, utilise ↑ brièvement, puis maintiens ↑. Vérifie que le second geste ouvre la recherche sans déplacement préalable. Recherche un titre présent en dehors de la catégorie, élargis la portée et ouvre une fiche. Vérifie la conservation de la requête et du résultat au retour.
4. Depuis l’Accueil, cherche un titre ou une chaîne en **Partout**. Depuis le guide, vérifie la portée active et cherche une émission dont la fenêtre est déjà chargée.
5. Depuis un rail mixte, prévisualise **Format** puis annule. Valide ensuite **Séries**, ouvre la recherche et contrôle le périmètre **Filtrés**. Efface le filtre et vérifie le retour au rail via ↑ depuis le bandeau.
6. Maintiens ↓, inverse le sens puis ouvre une fiche. Vérifie le titre au retour, avec et sans animations système. Vérifie que le contour suit immédiatement la télécommande, sans déplacer le texte. À 1 280 × 720, les tuiles non sélectionnées mesurent environ 127 px de haut avec un pas de 143 à 144 px.
