# Recherche et fiches sur TV

## Recherche

Maintenir **↑** ouvre le champ. Une pression courte conserve la navigation habituelle. Depuis une fiche, **←** sur la première commande rejoint aussi la loupe. Un clavier physique permet de saisir ou d’effacer des caractères.

- **↓** rejoint les six colonnes du clavier. **OK** saisit la touche choisie. La dernière rangée contient **Espace**, **Effacer** et **Vider**. La saisie est limitée à 50 caractères.
- **→** depuis le champ ou le bord droit du clavier rejoint les résultats. **↑** et **↓** parcourent les titres dans une fenêtre de cinq lignes. **←** revient à la dernière touche utilisée. **OK** ouvre la fiche ou le direct. **Retour** depuis une fiche de résultat rétablit la recherche et la sélection.
- **↑** depuis le champ ou le premier résultat rejoint les périmètres lorsqu’il y en a plusieurs. Choisir avec **←** ou **→** puis valider avec **OK**. La saisie reste intacte. Si la sélection est vide et qu’un autre périmètre contient des résultats, **OK** depuis le champ permet d’élargir la recherche.
- **Filtrés** correspond à la sélection courante, **Rubrique** à sa source et **Partout** aux chaînes, programmes disponibles, films et séries. Depuis une fiche, le premier périmètre peut être **Films** ou **Séries**. Les compteurs passent de **…** au nombre de correspondances. En cas d’échec partiel, les titres disponibles restent accessibles et **↓** après le dernier permet de réessayer.

La recherche utilise les catalogues locaux et les fenêtres de programme déjà chargées. À vide, les suggestions proviennent des titres et chaînes disponibles à l’écran. Aucun aperçu de fiche n’est demandé au déplacement du curseur. Les affiches manquantes sont recherchées dans le cache local pour les lignes affichées. Dans une rubrique mixte, le type et l’identifiant distinguent un film d’une série du même numéro.

## Fiches

- **←** et **→** parcourent les commandes de lecture, de reprise, de liste et de détails. Les films peuvent aussi proposer **Versions** et **Réessayer**. Dans **Détails**, **↑** et **↓** font défiler les informations fournies. **OK** ou **Retour** referme le panneau et replace la sélection sur **Détails**.
- Sur un film, **↓** rejoint les propositions disponibles. **OK** ouvre la fiche choisie. **Retour** rétablit la fiche précédente et la vignette choisie. La pile conserve jusqu’à douze fiches. Le retour depuis la première fiche retrouve le catalogue ou la recherche d’origine.
- Sur une série, **↓** rejoint les saisons puis les épisodes. **←** et **→** changent la sélection. **OK** lance l’épisode ciblé. **↓** permet de le marquer vu ou non vu. Marquer un épisode vu efface son éventuelle reprise. **↑** remonte vers les saisons et les commandes.

Les propositions utilisent une page locale de 40 films au plus dans la catégorie du fournisseur ou, en l’absence d’index, un aperçu local borné. Les autres éditions du film et les titres en double sont exclus. **Dans le même genre** présente jusqu’à dix titres qui partagent un genre normalisé. Sans correspondance, **Dans cette rubrique** reste limité à la même catégorie. Sans candidat, la rangée disparaît. Ni la durée ni le résumé d’un épisode ne sont inventés.

## Vérification

Depuis la racine du dépôt, exécuter les contrôles de télécommande, de recherche et de restauration des fiches avec les données synthétiques des tests.

```sh
./gradlew :app:testDebugUnitTest --tests '*MovieRemoteTest' --tests '*CatalogSearch*Test' --tests '*MovieDetailsViewModelTest' --tests '*SeriesViewingStateTest'
```

Sur TV, vérifier un film avec panorama, un autre avec affiche seule, une série à plusieurs saisons, les longues distributions et les retours après lecture. Tester aussi le maintien d’une flèche et les animations désactivées. Les durées configurées sont de 1 450 ms pour le zoom du fond, 415 ms pour chaque groupe décalé de 55 ms, 290 ms pour le défilement horizontal et 235 ms pour l’apparition des épisodes après un changement de saison. Les tests de navigation ne mesurent pas la cadence de rendu de l’appareil.

Les sources principales sont [la recherche](../app/src/main/java/com/popcorn/live/ui/components/CatalogSearchHost.kt), [la sélection locale](../app/src/main/java/com/popcorn/live/ui/media/MovieDetailsViewModel.kt), [la fiche film](../app/src/main/java/com/popcorn/live/ui/media/MovieDetailsScreen.kt) et [la fiche série](../app/src/main/java/com/popcorn/live/ui/media/SeriesDetailsScreen.kt).
