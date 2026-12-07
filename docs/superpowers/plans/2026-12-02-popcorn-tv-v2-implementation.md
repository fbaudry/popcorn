# Plan d’implémentation · Popcorn TV v2

> **Exécution.** Traiter les tâches dans l’ordre des dépendances. Chaque PR indique le parcours livré, les vérifications faites et les essais sur appareil encore nécessaires.

**Objectif.** Porter les 41 états de la maquette sur Android TV et Fire TV avec les profils Chloé et Florian, l’Accueil personnalisé et une navigation fiable à la télécommande.

**Architecture.** Les catalogues, le guide et la connexion Xtream restent partagés par compte. La bibliothèque et la navigation personnelle appartiennent au profil actif. Une lecture capture son propriétaire et son origine, puis conserve ces références jusqu’à sa fermeture.

**Stack technique.** Kotlin, Compose TV, Room, Media3, coroutines, OkHttp et Coil dans le module `app` existant.

---

## Références et état de départ

- [Cadrage produit et critères d’usage](https://app.notion.com/p/41af03bbe28281f08103e0448482f31f). La [maquette finale](</Users/florianbaudry/.codex/visualizations/2026/12/01/01a23340-ad43-7b22-b920-75cf6994646d/Popcorn-maquettes-TV.html>) intègre les avatars cinéma validés le 2 décembre. Les exemples de chaînes, d’horaires et de reprises sont des données de démonstration.
- Le checkout du 2 décembre est `main` à `c046374`, avec 46 commits d’avance sur la référence locale `origin/main` et 108 entrées de travail préexistantes. Plusieurs classes utilisées par ce plan, notamment `CatalogSessionViewModel.kt`, `CatalogWarmup.kt`, `CatalogSearch.kt` et `LiveChannelPreview.kt`, sont présentes hors de HEAD. Vérifier la base réelle de chaque lot avant de travailler depuis une autre branche.
- `POPCORN_FULL_CHECK=1 ./scripts/check.sh` passe sur ce checkout. Le rejeu complet avec `./gradlew --rerun-tasks :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` passe aussi, avec 160 tests sans échec, lint réussi et APK debug assemblé. ADB ne liste aucun appareil connecté. La recette TV et les migrations instrumentées restent à exécuter sur le candidat.
- Le code actuel fournit déjà la mosaïque Direct et ses logos, les variantes de qualité, l’aperçu, les affiches sportives, le cache EPG borné, les grilles VOD et leur panneau de détail, les règles de reprise et de statut vu, le moteur de recherche et une restitution de focus Live. Le travail consiste à étendre ces points d’entrée au nouvel Accueil, au guide, aux résultats intégrés et aux profils.

## Candidat Android du 2 décembre

- Implémentation intégrée dans le checkout local. Les changements préexistants indispensables au socle sont toujours présents. La base Git de la stack reste à établir avant publication.
- `POPCORN_FULL_CHECK=1 ./scripts/check.sh` passe avec 171 tests unitaires, le lint et l’assemblage de l’APK debug. `:app:assembleDebugAndroidTest` assemble l’APK de tests instrumentés.
- ADB ne détecte aucun appareil. Les migrations Room sur Android, la recette D-pad et VoiceView, ainsi que les mesures de rendu restent à vérifier sur Fire Stick.

## Ordre des PR proposées

| PR | Branche | Livrable et dépendance |
| --- | --- | --- |
| 1 | `popcorn-tv/fondations` | Thème, Geist, composants, animations douces. Socle du checkout |
| 2 | `popcorn-tv/bibliotheques` | Room v3 et bibliothèque par propriétaire, avec accès historique compatible. PR 1 |
| 3 | `popcorn-tv/sessions-lecteur` | Sessions compte/profil, écritures du lecteur et premier rendu Live. PR 2 |
| 4 | `popcorn-tv/profils` | Sélecteur, panneau, attribution et mémorisation. PR 3 |
| 5 | `popcorn-tv/accueil-direct` | Accueil, En ce moment, Chaînes, aperçu, commandes et Zapper. PR 4 |
| 6 | `popcorn-tv/vod-reglages` | Films, Séries, épisodes, démarrage, connexion et réglages. PR 5 |
| 7 | `popcorn-tv/recherche` | Recherche directe dans chaque catalogue et restauration du focus. PR 6 |
| 8 | `popcorn-tv/guide` | Guide horaire avec les données et le cache existants. PR 7 |

Les indications de dépendance donnent l’ordre de la stack. Le cadrage du guide et ses fixtures peuvent avancer pendant les premiers lots. Les lots qui partagent `MainActivity.kt` et `CatalogChrome.kt` s’intègrent dans l’ordre du tableau.

Dans les listes de fichiers, les chemins `ui/`, `config/`, `user/`, `di/` et `catalog/` sont relatifs à `app/src/main/java/com/popcorn/live/`.

### Avant la PR 1 · fixer le socle

- [ ] Relever `git status --short`, `git diff --stat`, `git diff --cached --stat` et `git worktree list`. Identifier les changements locaux nécessaires au socle et leurs chemins. Garder les modifications indépendantes hors des futurs commits de version.
- [ ] Retenir une branche cible contenant le socle vérifié. Contrôler que les sources locales indispensables en font partie. Établir le même résultat de `POPCORN_FULL_CHECK=1 ./scripts/check.sh` depuis cette base avant le premier lot.
- [ ] Initialiser la stack à la phase d’implémentation. Enregistrer les PR dans l’ordre des dépendances et publier à l’étape de mise en review.

```bash
gh stack init --base "$POPCORN_TV_BASE" \
  popcorn-tv/fondations popcorn-tv/bibliotheques popcorn-tv/sessions-lecteur \
  popcorn-tv/profils popcorn-tv/accueil-direct popcorn-tv/vod-reglages \
  popcorn-tv/recherche popcorn-tv/guide
gh stack submit --auto
gh stack view
```

`POPCORN_TV_BASE` désigne la branche cible contenant le socle validé. Pour des PR déjà ouvertes, les rattacher avec `gh stack link` dans le même ordre.

### PR 1 · thème et composants TV

**Fichiers.** `app/src/main/java/com/popcorn/live/ui/theme/PopcornTheme.kt`, `ui/components/TvActionButton.kt`, `ui/components/CatalogChrome.kt`, `ui/components/ChannelLogo.kt`, `ui/navigation/SectionSelector.kt`, `app/src/main/res/values/strings.xml`. Créer `app/src/main/res/font/geist_regular.ttf`, `geist_medium.ttf`, `geist_semibold.ttf`, `geist_bold.ttf` et la notice OFL distribuée avec l’app.

- [ ] Embarquer les quatre graisses statiques de Geist et conserver le réglage de taille de texte système. Le minimum de l’app est API 23 et la recette historique vise notamment API 25. Android prend en charge les polices variables à partir d’API 26. L’empreinte du TTF variable de la maquette est `73894e0448cae90a92b6c2f8732b7bb9acb7b94c418bff559dad4a18e1de9659`. Prendre les graisses statiques de la distribution Geist ou les exporter de cette version et embarquer la licence. [Source Geist](https://github.com/vercel/geist-font) · [Polices Compose](https://developer.android.com/develop/ui/compose/text/fonts#use-variable-fonts)
- [ ] Définir les couleurs communes dans le thème. Fond `#0D0E11`, panneaux `#15181D`, tuiles `#1C2025`, surface élevée `#272D34`, texte `#F3F4F2`, texte secondaire `#AEB8C2`, contour argent `#D3DCE4`, séparateurs `#333A42`, Direct `#DC5364`. Rendre focus, sélection et indisponibilité distincts dans les composants partagés.
- [ ] Définir les constantes des animations douces dans le thème. Courbe `CubicBezierEasing(.2f, .75f, .25f, 1f)`. Contenu décoratif d’une tuile à 120 ms avec halo Direct ou zoom 1,02. Fondu du panneau contextuel à 115 ms. Fond et informations des commandes à 155 ms, avec un déplacement de référence de 6 unités maquette à ajuster en dp à la recette. Utiliser une couche décorative et conserver la taille, la sémantique et le contour des cibles. Respecter l’échelle de durée du système. [Animations Compose](https://developer.android.com/develop/ui/compose/animation/quick-guide)
- [ ] Vérifier noms de chaîne et logos via `ChannelLogo`, focus à la première pression, focus après appuis répétés, lisibilité à distance, 90 % centraux et texte système agrandi. Tester le mode mouvement réduit et une chaîne sans logo. Exécuter `./scripts/check.sh`.

### PR 2 · bibliothèques et migration Room

**Fichiers.** `app/src/main/java/com/popcorn/live/cache/{PopcornUserDatabase,UserLibraryEntities,UserLibraryDao,RoomUserLibraryStore}.kt`, `user/UserLibraryModels.kt`, `user/UserLibraryRepository.kt`, `di/AppContainer.kt`, `app/schemas/com.popcorn.live.cache.PopcornUserDatabase/3.json`, `app/src/androidTest/java/com/popcorn/live/cache/{RoomMigrationBaselineTest,UserLibraryDaoTest}.kt`.

- [ ] Définir deux identifiants stables, `ProfileId.Chloe` sérialisé en `chloe` et `ProfileId.Florian` en `florian`. Introduire `LibraryOwner.Legacy` et `LibraryOwner.Named(profileId)`. Instancier `UserLibraryRepository` avec un `RoomUserLibraryStore` lié à un propriétaire immuable. À ce stade, le parcours existant utilise encore le propriétaire historique.
- [ ] Ajouter `profileId TEXT NOT NULL` aux clés de `favorites`, `playback_progress`, `last_playback` et `watched_episodes`. Les clés deviennent respectivement `(profileId, kind, itemId)`, `(profileId, kind, itemId)`, `(profileId, kind)` et `(profileId, episodeId)`. Recréer chaque table dans `MIGRATION_2_3`, recopier les colonnes existantes explicitement sous `legacy`, préserver valeurs nulles et dates, puis remplacer la table. Conserver `MIGRATION_1_2`, qui crée la table des épisodes vus, et exporter le schéma par Gradle. [Migration Room](https://developer.android.com/training/data-storage/room/migrating-db-versions)
- [ ] Scoper toutes les lectures et écritures du DAO, y compris les transactions `setEpisodeWatched` et `savePlaybackProgress`. Une marque Vu retire uniquement la reprise de cet épisode du même profil. Les catalogues, leur cache et le suffixe des bases Xtream gardent leur fonctionnement actuel.
- [ ] Ajouter `hasPendingLegacy()` et `claimLegacy(profileId)`. Dans une transaction, distinguer trois issues testables. Attribution réussie, historique déjà absent, bibliothèque cible déjà remplie. Vérifier les quatre tables avant de déplacer les lignes. Reporter le choix conserve la bibliothèque historique et les profils nommés ne commencent à écrire qu’après attribution, ce qui évite une fusion implicite.
- [ ] Ajouter deux fixtures de migration. La v1 contient favoris, reprise et dernière chaîne. La v2 ajoute Vu et une reprise avec champs facultatifs nuls. Après migration et réouverture, comparer clés, valeurs et dates complètes sous `legacy`. Tester attribution des quatre tables, annulation et réouverture, collision bloquée, rollback, attribution en double et deux profils avec les mêmes identifiants de titres.

La copie de la position de reprise doit conserver tous les champs et leur nullabilité. Exemple SQL à utiliser une fois la nouvelle table créée au schéma v3.

```sql
INSERT INTO playback_progress_v3 (
    profileId, kind, itemId, parentId, title, imageUrl, containerExtension,
    positionMillis, durationMillis, updatedAtMillis
)
SELECT 'legacy', kind, itemId, parentId, title, imageUrl, containerExtension,
       positionMillis, durationMillis, updatedAtMillis
FROM playback_progress;
```

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.popcorn.live.cache.RoomMigrationBaselineTest,com.popcorn.live.cache.UserLibraryDaoTest
./scripts/check.sh
```

Le runner utilise les schémas exportés et les bases de test isolées. Attendu, lectures et écritures restent indépendantes par profil et la mise à jour conserve les lignes v1/v2.

### PR 3 · sessions, écriture et premier rendu Live

**Fichiers.** `app/src/main/java/com/popcorn/live/di/AppContainer.kt`, `ui/navigation/{CatalogSessionViewModel,CatalogWarmup}.kt`, `ui/player/{PlaybackViewModel,PlayerScreen}.kt`, `ui/live/LiveChannelPreview.kt`, `MainActivity.kt`, `app/src/test/java/com/popcorn/live/{di/AppContainerTest,ui/player/PlaybackViewModelTest,ui/live/LivePreviewPlaybackTest}.kt`.

- [ ] Identifier le store de ViewModels par `(accountKey, LibraryOwner)`, en réutilisant `XtreamConnectionConfig.accountKey()`. Garder les services réseau et dépôts de catalogue au niveau du compte. Passer la bibliothèque de la session au warmup des reprises. Le premier rendu d’un profil utilise uniquement ses propres flux d’état.
- [ ] À l’ouverture d’une lecture, capturer compte, propriétaire, identifiant de session et cible. À la fermeture, lire la dernière position valide, faire acquitter son écriture et seulement ensuite libérer l’ancien `ViewModelStore`. Écarter les callbacks postérieurs à la clôture. Un nouvel épisode ou une nouvelle ouverture du même contenu reçoit un identifiant distinct. Conserver la sauvegarde terminale d’un épisode lorsqu’on enchaîne le suivant.
- [ ] Écrire Dernière chaîne sur la première image du flux rendu en plein écran. Faire remonter `onRenderedFirstFrame` avec l’identité de lecture, puis traiter l’écriture dans la séquence de la bibliothèque du propriétaire d’origine. Un aperçu déjà rendu peut satisfaire le critère lors de sa promotion réussie. Une sélection échouée, un simple aperçu et une image tardive après Retour laissent la dernière chaîne valide en place.
- [ ] Dans `PlaybackViewModelTest`, remplacer l’attendu actuel « écrit au lancement » par « écrit à la première image ». Couvrir A rendu, B en erreur, C rendu, puis une notification tardive de A et une écriture retardée. Tester A → B → A sur le même épisode avec reprise récente, et un ancien événement ne pouvant ni écraser la position ni réinsérer une reprise supprimée par Vu ou fin d’épisode.

```bash
./gradlew :app:testDebugUnitTest --tests '*PlaybackViewModelTest' \
  --tests '*LivePreviewPlaybackTest' --tests '*AppContainerTest'
./scripts/check.sh
```

### PR 4 · profils Chloé et Florian

**Fichiers.** Créer `app/src/main/java/com/popcorn/live/config/ProfilePreferences.kt`, `ui/profile/ProfileSelector.kt` et les ressources `app/src/main/res/drawable-nodpi/profile_chloe_camera.webp` et `profile_florian_popcorn.webp`. Adapter `MainActivity.kt`, `ui/components/CatalogChrome.kt` et `app/src/main/res/values/strings.xml`.

- [ ] Enregistrer le dernier `ProfileId` par compte Xtream dans une préférence locale. Sans connexion, présenter la configuration. Sans profil actif sur une bibliothèque vide, afficher « Qui regarde ? ». Sinon ouvrir le dernier profil valide. Les identifiants Xtream et le réglage d’aperçu restent communs à la télé.
- [ ] Découper l’[atlas cinéma approuvé](</Users/florianbaudry/.codex/visualizations/2026/12/01/01a23340-ad43-7b22-b920-75cf6994646d/Popcorn-avatars-cinema.png>) en deux carrés de 887 × 887, caméra de Chloé à gauche et cornet de Florian à droite. Afficher prénom et avatar en grand au premier choix, puis les mêmes repères dans la barre et dans le panneau. Le prénom porte le nom accessible, l’image est décorative.
- [ ] Ouvrir le panneau à droite du catalogue avec focus sur le profil actif. Haut et bas naviguent entre les prénoms et Fermer. Retour, Fermer et OK sur le profil déjà actif referment et restaurent le bouton, le filtre et la position. OK sur l’autre ferme la session précédente, bascule le propriétaire et ouvre son Accueil dès que cette route est disponible. La PR peut revenir à la section initiale actuelle jusqu’à l’arrivée d’Accueil. Le catalogue sous le panneau est inactif pour le D-pad et VoiceView. [Focus Compose](https://developer.android.com/develop/ui/compose/touch-input/focus/change-focus-behavior)
- [ ] Avec des données historiques, demander qui conserve la bibliothèque et confirmer le prénom avant `claimLegacy`. Le focus de confirmation commence sur Annuler. Retour restaure la carte choisie. En cas de report, rester dans l’expérience historique et rendre l’attribution de nouveau accessible via le bouton Profil. Après réussite, enregistrer le profil actif et afficher uniquement sa bibliothèque.
- [ ] Vérifier installation vide, mise à niveau avec données, annulation suivie d’un redémarrage, chacun des deux propriétaires possibles et redémarrage après attribution. Tester bascule depuis Films et Direct, profils portant des favoris différents sur le même titre, reprises et dernière chaîne distinctes, statut Vu sans propagation. Exécuter `./scripts/check.sh` et les tests Room ciblés de la PR 2.

### PR 5 · Accueil, Direct et commandes

**Fichiers.** Créer `ui/home/HomeScreen.kt`. Adapter `MainActivity.kt`, `ui/navigation/AppSection.kt`, `ui/components/{CatalogChrome,CatalogSidebarFocus}.kt`, `ui/live/{LiveScreen,LiveViewModel,LiveUiState,LiveProgrammeUi,LiveChannelPreview}.kt`, `ui/player/{PlayerScreen,PlayerOverlays}.kt`. Utiliser `catalog/{LiveProgramme,LiveProgrammeRepository,ProgrammeMediaIndex}.kt`.

- [ ] Ajouter `AppSection.Home` et les sorties de configuration et de changement de profil vers Accueil. Lire les reprises du propriétaire actif et `LiveUiState.lastLiveChannel`, résolue dans le catalogue complet. Afficher « Regarder le Direct » si la référence manque ou si la chaîne a été retirée. Masquer les cartes de reprise orphelines et afficher l’état vide prévu. Réutiliser les données de `SportsPosters` et les logos du fournisseur.
- [ ] Capturer l’origine de la lecture avant de naviguer. Conserver la section, le filtre, l’identifiant stable de la tuile ou de l’action, et la position de liste. Distinguer une tuile regroupée de son `streamId` de qualité. Réutiliser `RestoreGridFocus` pour défiler jusqu’à l’origine, attendre sa composition puis demander le focus. Si l’élément disparaît, viser la prochaine tuile visible, puis la catégorie. Conserver l’origine pendant les zaps, les changements de qualité et les overlays.
- [ ] Créer la vue « En ce moment » avec maintenant, à suivre et progression calculés à partir de `LiveProgrammeGuide`. Garder la mosaïque dans « Chaînes ». Charger le petit groupe de favoris affichés puis les chaînes de la fenêtre visible, en dédupliquant les IDs et en réutilisant le dépôt et son cache de session. Garder le debounce existant du lecteur pour son usage propre. En cas d’EPG manquant ou en erreur, conserver nom, logo et lecture.
- [ ] Capturer une file de zapping stable à l’ouverture. Inclure la chaîne jouée, même hors du filtre, dès le lancement. Utiliser les vraies variantes `LiveChannelVariant` et le `ChannelQualitiesDialog`. Le panneau « Zapper » indique la chaîne réellement à l’écran, permet de parcourir la file et ne change de chaîne que sur OK. Précédente et Suivante utilisent la même file.
- [ ] À la première ouverture Live, démarrer avec les commandes masquées. Un OK les affiche et place le focus sur Pause, avec les répétitions et le relâchement consommés. Depuis les commandes, les zaps conservent leur surface. Retour Live quitte en un appui, y compris pendant l’entrée du bandeau, depuis Zapper et après une erreur. « Voir la fiche » reste accessible sans prendre le focus à l’apparition.
- [ ] Découpler le focus et la disponibilité des commandes de la fin de promotion de l’aperçu. Conserver le même lecteur et la même surface vidéo à la promotion. Préserver les modes Avec son, Sans son et Désactivé. À la perte de focus, lors de la navigation ou au changement de profil, arrêter l’aperçu et son audio. Appliquer les durées douces de la PR 1 aux tuiles et au bandeau.
- [ ] Tester zapping rapide, retour après une variante, affiche sportive, raccourci hors catégorie, flux indisponible et changement de programme pendant la lecture. Ajouter un scénario de fenêtres EPG successives où seules les chaînes visibles déclenchent un chargement. Vérifier que la file garde son ordre après écriture de Dernière chaîne.

```bash
./gradlew :app:testDebugUnitTest --tests '*LiveViewModelTest' \
  --tests '*LiveProgrammeRepositoryTest' --tests '*LivePreviewPlaybackTest' \
  --tests '*PlaybackViewModelTest' --tests '*PlaybackUrlFactoryTest'
./scripts/check.sh
```

### PR 6 · Films, Séries, démarrage et réglages

**Fichiers.** `ui/media/{MediaScreen,MediaFocusPanel,MediaViewModel,MovieDetailsScreen,SeriesDetailsScreen,SeriesViewingState}.kt`, `ui/player/{PlayerOverlays,EpisodePlaybackOverlay,PlayerTrackSelection}.kt`, `ui/config/{ConfigScreen,ConfigViewModel}.kt`, `ui/settings/SettingsScreen.kt`, `ui/startup/StartupSplash.kt`, `config/LivePreviewPreferences.kt`, `di/AppContainer.kt`, `xtream/XtreamApi.kt` et `app/src/main/res/values/strings.xml`.

- [ ] Décliner les deux mosaïques, le panneau au focus, les reprises, les filtres de langue, les fiches et le synopsis. Conserver les règles de titre, l’action Favori et le parcours Depuis le début. Afficher le titre courant dès le changement de focus et réserver l’enrichissement différé aux métadonnées manquantes. La fiche reste jouable quand les détails optionnels échouent.
- [ ] Donner la place principale aux épisodes. Utiliser `SeriesViewingState` pour l’ordre des saisons, la saison spéciale et le choix de l’épisode initial. Priorité à la reprise la plus récente, puis au premier non vu, puis au premier à revoir. OK sur la ligne lit. Droite rejoint « Marquer vu » pour l’épisode courant, gauche retrouve la ligne. Le panneau se met à jour immédiatement avec un fondu de 115 ms sur ses informations. Utiliser l’illustration de la série et afficher une progression quand la durée est connue.
- [ ] Mémoriser par série et saison l’`episode.id` avec index et décalage. Retour du lecteur, du synopsis et de l’action Vu retrouve le contrôle d’origine, y compris hors écran. Haut de la première ligne rejoint la saison active. Bas depuis les saisons reprend l’ancre ou l’épisode initial. Préserver l’enchaînement réel des épisodes et le compte à rebours existant. Au dernier épisode, proposer le retour à la fiche.
- [ ] Appliquer les états de startup, connexion initiale, édition, vérification, erreur et paramètres de la maquette. La vérification peut être annulée tant que la sauvegarde n’a pas commencé. Annuler la requête concernée, écarter toute réponse d’une tentative obsolète et publier `activeServices` après sauvegarde. Conserver la configuration précédente après un échec. Le secret reste masqué.
- [ ] Rendre distincts chargement sans données, catalogue conservé avec cache, catalogue indisponible et recherche vide. Exploiter les signaux `isInitialCatalogLoading`, `isMoviePreview`, `metadata` et `blockingError`. Pendant un chargement initial, conserver le focus et différer l’état « aucun résultat » jusqu’à ce que l’index soit prêt.
- [ ] Étendre `SeriesViewingStateTest` si l’ordre ou l’épisode de reprise change. Tester à la télécommande le retour à un épisode hors écran, le changement de saison et le passage Vu. Dans `ConfigViewModelTest` et `AppContainerTest`, lancer A, annuler, démarrer B, puis délivrer la réponse de A et vérifier que seule B persiste. Rejouer Home et veille pendant la lecture et le compte à rebours.

```bash
./gradlew :app:testDebugUnitTest --tests '*SeriesViewingStateTest' \
  --tests '*MediaViewModelTest' --tests '*MovieDetailsViewModelTest' \
  --tests '*ConfigViewModelTest' --tests '*AppContainerTest'
./scripts/check.sh
```

### PR 7 · recherche Direct, Films et Séries

**Fichiers.** `ui/components/CatalogSearch.kt`, `ui/live/{LiveScreen,LiveViewModel,LiveUiState}.kt`, `ui/media/{MediaScreen,MediaViewModel,MediaUiState}.kt`, `MainActivity.kt`. Réutiliser `catalog/{SearchableCatalog,CatalogSearchQuery}.kt` avec leurs tests existants.

- [ ] Transformer la loupe en entrée plein écran. Conserver le clavier commun à gauche et afficher les résultats typés à droite avec des clés stables. La loupe Accueil ouvre la recherche Direct. Rendre la catégorie et la langue actives visibles. Afficher année, genre et durée ou nombre de saisons seulement quand connus, sans requête par ligne. Le moteur actuel conserve la normalisation et le rang exact avant résultats proches.
- [ ] Initialiser le brouillon depuis la section et le profil courants. La frappe met à jour les résultats en gardant les critères. Élargir à « Toutes les chaînes », « Tous les films » ou « Toutes les séries » efface uniquement les filtres du brouillon, en gardant le texte et les réglages du catalogue d’origine. Un résultat tardif garde son rattachement à la requête active et ne déplace pas le focus.
- [ ] Placer le focus initial sur A. Droite depuis le bord du clavier rejoint les résultats ou l’action d’élargissement. Gauche retrouve la dernière touche. Haut et bas parcourent les résultats. Un résultat Direct lance le flux avec la file des résultats jouables. Un résultat VOD ouvre sa fiche. Retour retrouve le même résultat et sa position, puis ramène à la loupe du catalogue avec le filtre précédent.
- [ ] Tester une recherche exacte avec accents, une faute sur un mot long, l’absence de résultat dans un filtre et sa réapparition après élargissement. Couvrir résultat hors écran, bascule de profil sans brouillon hérité et requêtes successives livrées en ordre inverse. Rejouer la recherche dans les trois sections.

```bash
./gradlew :app:testDebugUnitTest --tests '*CatalogSearchQueryTest' \
  --tests '*SearchableCatalogTest' --tests '*LiveViewModelTest' --tests '*MediaViewModelTest'
./scripts/check.sh
```

### PR 8 · guide horaire

**Fichiers.** Créer `ui/live/LiveGuideScreen.kt` pour la nouvelle grille. Adapter `ui/live/{LiveScreen,LiveViewModel}.kt`, `catalog/{LiveProgrammeRepository,LiveProgramme}.kt` seulement si nécessaire à l’exposition de la fenêtre et `MainActivity.kt` pour l’origine guide.

- [ ] Mesurer sur le bouquet réel la part de chaînes avec maintenant et à suivre, ainsi que le temps de remplissage d’une fenêtre de guide à froid et à chaud. Réutiliser le dépôt EPG existant, ses bornes de concurrence et son cache. Lancer les demandes pour les lignes visibles et conserver un affichage utilisable si des horaires manquent.
- [ ] Construire une grille par chaîne avec axe horaire commun, cellules identifiées par `streamId` et bornes du programme. Navigation verticale à instant constant. Choisir la cellule qui couvre l’instant, puis la plus proche si la grille est partielle. Gauche et droite parcourent l’ordre horaire. Utiliser `startAtMillis <= instant < endAtMillis` au passage d’émission.
- [ ] Un programme en cours peut ouvrir le flux de sa chaîne. Un programme futur affiche ses informations. Une ligne sans EPG permet d’ouvrir la chaîne. Le bandeau fixe indique le titre complet, l’horaire et l’action disponible. Retour de lecture retrouve la cellule et l’instant d’origine.
- [ ] Tester programme futur, changement de créneau, trou EPG sous l’heure active, chaîne disparue et navigation verticale sur plusieurs lignes. Vérifier l’efficacité de la fenêtre de préchargement. Comparer les temps observés au socle pour repérer les régressions et mesurer avant de fixer un seuil matériel.

```bash
./gradlew :app:testDebugUnitTest --tests '*LiveProgrammeTest' \
  --tests '*LiveProgrammeRepositoryTest' --tests '*LiveViewModelTest'
./scripts/check.sh
```

## Correspondance avec les 41 états

| Portage | Identifiants dans la maquette |
| --- | --- |
| Profils et accueil personnalisé · PR 4–5 | `profiles`, `profiles-switch`, `profiles-import`, `home-chloe`, `home`, `home-first` |
| Direct, qualité et aperçu · PR 5 | `live`, `live-channels`, `preview`, `quality` |
| Guide · PR 8 | `live-guide` |
| Recherche · PR 7 | `search`, `search-movies`, `search-series` |
| Catalogue VOD et fiches · PR 6 | `movies`, `movie-detail`, `series`, `series-detail`, `synopsis`, `resume`, `languages` |
| Lecteur et états · PR 3, 5–6 | `live-player`, `live-controls`, `live-zap`, `live-offer`, `vod-player`, `tracks`, `episode-end`, `episode-end-last`, `player-loading`, `player-error` |
| Connexion, accueil système et paramètres · PR 4, 6 | `startup`, `config`, `settings`, `config-edit`, `config-checking`, `config-error` |
| États de catalogue et de recherche · PR 6–7 | `catalog-loading`, `catalog-offline`, `catalog-error`, `empty` |

La maquette s’appuie sur les capacités d’un fournisseur. La recherche de programmes, le replay, le retour au début du Direct et une recherche intercatalogues sont des évolutions distinctes.

## Recette de mise à jour et de livraison

- [ ] Mettre à jour `docs/architecture.md` pour la bibliothèque Room et les sessions, `docs/development.md` pour les nouveaux essais et `DESIGN.md` pour les tokens et les règles de focus. Remplacer la référence historique aux commandes disponibles après la fin de l’aperçu par leur disponibilité immédiate.
- [ ] Valider le candidat avec `POPCORN_FULL_CHECK=1 ./scripts/check.sh`. Sur appareil ou émulateur, lancer `./gradlew :app:connectedDebugAndroidTest`. Tester la migration v1 et v2 sur des bases isolées avant la mise à jour d’une installation utilisée.
- [ ] Sur Fire Stick, relever modèle, version système et résolution. Tester à distance au D-pad et avec VoiceView. Mesurer ouverture → écran utilisable, OK → première image et zap → première image, à froid et à chaud. Rejouer la matrice ci-dessous sur l’APK candidat, dont les animations avec la réduction de mouvement du système. [Outils Fire TV](https://developer.amazon.com/docs/fire-tv/developer-tools)
- [ ] Installer le candidat avec `adb -s "$POPCORN_FIRESTICK_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk` après vérification de la signature et de l’identifiant `com.popcorn.live`. Conserver les données de l’installation de recette. Après migration, prévoir une correction compatible Room v3 si un retour fonctionnel est nécessaire.

| Parcours Fire Stick | Résultat requis |
| --- | --- |
| Premiers démarrages | Configuration neuve puis choix. Installation existante puis Annuler, redémarrer, attribuer une fois. Le dernier profil choisi se rouvre |
| Chloé → Florian → Chloé | Favoris, dernière chaîne, reprise et Vu indépendants. Pendant la bascule, l’autre bibliothèque reste invisible |
| Direct, aperçu et Zapper | OK révèle les commandes sans Pause. Retour en un appui retrouve la tuile ou le raccourci, même après un zap, une variante ou une erreur |
| Séries et Films | Retour de la fiche vers le résultat et retour de lecture vers le bon épisode hors écran. Reprise à la position attendue et Vu sur le bon profil |
| Recherche à la télécommande | Filtre conservé, exact en premier, élargissement local, retour au résultat puis à la loupe sans réouvrir le clavier |
| Réseau et rendu | Cache utilisable hors réseau, erreurs actionnables, texte lisible, focus visible dès chaque appui, réduction du mouvement et audio d’aperçu conformes |

Archiver le résultat de recette avec le commit et l’identifiant de build testés. Les captures HTML valident le comportement du prototype au clavier. La recette appareil établit le rendu et la persistance de la version Android.
