# Guide TV et lecteur Android TV

## À la télécommande

Choisir **Guide TV** ou descendre sous les quatre chaînes de l’accueil ouvre le guide. Les quatre lignes affichent la chaîne, le programme en cours et la suite. Les titres et les horaires viennent du guide du fournisseur. Une absence de données laisse la chaîne accessible.

Le pays du profil apparaît après les favoris lorsqu’un bouquet est identifié sans ambiguïté. Plusieurs bouquets d’un même pays peuvent partager un filtre récapitulatif. Les originaux et leurs variantes restent disponibles. « Toutes les chaînes » conserve l’ordre du catalogue. Changer de pays conserve la chaîne sélectionnée.

- **↑** depuis la première chaîne rejoint les catégories. Dans le guide ouvert depuis la mosaïque, **↑** depuis les filtres revient directement à la tuile ou au titre de départ. **←** et **→** parcourent les filtres. **↓** rejoint les programmes. Un appui maintenu sur **↑** ouvre la recherche de la catégorie.
- Sur le programme courant, **←** rejoint l’étoile de la chaîne. **OK** ajoute ou retire le favori. Maintenir **OK** sur la ligne offre le même raccourci. **→** depuis l’étoile revient au programme.
- **OK** sur le programme courant lance le direct. **→** sélectionne le prochain programme disponible et **OK** affiche ses détails. **←** revient au direct. Un programme futur choisi dans les résultats de recherche ouvre le guide sur sa chaîne.
- **Retour** ferme d’abord les détails, puis revient à l’écran qui a ouvert le guide.

Le guide ouvert depuis la mosaïque et les rangées utilisent le même mouvement vertical de 555 ms. La tuile d’origine reprend le focus dès le retour. Le guide reste visible pendant sa sortie, sans afficher la grille des chaînes. Un changement de sens ne parcourt que le chemin déjà effectué. Le guide interne au catalogue du direct conserve son retour à la grille.

## Lecteur

L’aide en haut de l’écran s’efface au bout de trois secondes ou dès l’ouverture des commandes. Elle indique les actions disponibles. En direct, **↑** et **↓** changent de chaîne si la file en contient plusieurs. **←** ou **→** ouvre les commandes. **↓** y rejoint les chaînes favorites du profil, par groupes visibles de cinq. En l’absence de favoris, un message explique comment les ajouter. Le menu garde les sources, les pistes et la recherche.

Pour un film ou un épisode, **OK** commande la lecture ou la pause et les flèches horizontales ouvrent les commandes. Le menu conserve le saut de dix secondes.

## Vérification

Sur un appareil de développement, essayer une catégorie vide, une chaîne sans horaire, un favori et un programme à venir. Vérifier aussi un passage rapide du direct au guide, puis à la recherche et au lecteur. Les tests de navigation utilisent des données synthétiques.

```bash
./gradlew :app:testDebugUnitTest --tests '*LiveRemoteTest' --tests '*LiveGuide*Test' --tests '*PlayerRemoteInputTest' --tests '*CatalogPagesTest'
```
