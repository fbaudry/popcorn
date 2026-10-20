# Series Viewing Implementation Plan

**Goal:** rendre la consultation et le suivi d’une série utilisables à la télécommande.

**Architecture:** conserver MediaViewModel pour le catalogue, extraire la présentation de fiche et le calcul du suivi dans des fichiers dédiés. Ajouter les épisodes vus au store utilisateur avec transactions Room et migration 1 → 2. Fournir au lecteur une file d’épisodes et lier ses événements à une lecture précise.

**Tech Stack:** Kotlin, Compose, Room, coroutines, Media3, JUnit, AndroidJUnit.

Exécution dans la session actuelle, dans le checkout contenant le chantier 1, conformément à la demande de mise en œuvre.

- [x] Persistance : ajouter WatchedEpisodeEntity et les transactions de UserLibraryDao ; exposer observation/marquage dans UserLibraryRepository ; enregistrer la migration dans PopcornUserDatabase et exporter le schéma. Vérifier préservation des données et fin de lecture dans les tests Android.
- [x] Suivi : créer SeriesViewingState pour trier les épisodes, choisir la reprise puis le premier non vu, filtrer une saison et nettoyer les libellés. Couvrir reprises multiples, épisodes absents, saison spéciale et série terminée avec des données fictives.
- [x] ViewModel : exposer saison et suivi ; annuler les chargements de fiche précédents ; permettre réessai, marquage et retour au contexte de catalogue. Vérifier le comportement avec un dispatcher de test.
- [x] Fiche : créer SeriesDetailsScreen plein écran, actions de reprise/favori/résumé et saisons, liste avec progression et marquage réversible. Intégrer un retour conservant le contexte de recherche.
- [x] Lecteur : transmettre la file triée, gérer épisode suivant et fin de série, afficher un enchaînement après dix secondes avec retour possible. Tester le passage entre saisons et les événements d’une ancienne lecture.
- [x] Intégration : relier MainActivity, documenter la migration et les scénarios manuels, exécuter `./gradlew :app:testDebugUnitTest`, `POPCORN_FULL_CHECK=1 ./scripts/check.sh` et les tests Room sur appareil. Installer par `adb install -r`, vérifier la navigation et prendre une capture de la fiche.


Vérifications effectuées : 74 tests unitaires sans échec, lint sans erreur et APK
compilé avec `POPCORN_FULL_CHECK=1 ./scripts/check.sh`. Les six tests Room de
migration et de bibliothèque ont réussi sur le Fire Stick via instrumentation.
Le parcours réel couvre ouverture, résumé complet, sélection de saison,
marquage réversible conservé à la réouverture, reprise à la position enregistrée,
passage manuel au suivant, fin de lecture avec marquage automatique,
enchaînement après dix secondes et annulation avec OK. Le rendu du compte à
rebours a été contrôlé sur appareil après regroupement dans une couche de
composition. Les marqueurs et reprises créés pour ces essais ont été retirés.
