# Accueil et rangées sur Android TV

## Télécommande

- Au démarrage, OK ouvre la chaîne centrale. Une flèche latérale change de colonne. Haut rejoint le titre de la colonne. Depuis ce titre, OK ouvre la rubrique et Haut rejoint la recherche.
- Dans « À découvrir », OK révèle le billet, puis ouvre la fiche. « Mon envie » remplace le billet par quatre illustrations et « Surprends-moi ». Retour revient au bouton. Dans « À deux », chacun choisit une envie. Retour à la deuxième étape permet de modifier la première. La première suggestion reçoit ensuite le focus.
- Bas au bord de la colonne ouvre les rangées. Chaque colonne conserve sa rubrique, chaque rangée sa carte et son décalage. La dernière rubrique garde la précédente visible. Haut sur la première ou Retour revient à la mosaïque. Un appui long sur Haut recherche dans la rubrique.
- « Tout voir » conserve les identifiants, les types et l’ordre de la sélection, indépendamment de ses huit premières affiches et du bouton « Choisir ensemble ». Les raccourcis des deux catalogues complets restent paginés. Leur tuile reprend les miniatures des positions 1, 2, 5 et 6 de la rangée quand elles existent. Elle indique le type de catalogue car son nombre total ne se déduit pas de l’aperçu. Le guide de la [mosaïque](home-mosaic.md) décrit les sources de données.

## Durées

Seules les durées des reprises disponibles et des billets révélés sont connues de l’accueil. Le premier OK sur un billet sans durée peut lire sa fiche auprès du fournisseur. Aucun déplacement de focus ne déclenche cette requête. Le cache de 24 résultats reste en mémoire pour le profil et les aperçus courants. Une erreur laisse la fiche accessible sans inventer d’heure de fin.

Une série utilise la durée de la saison 1, épisode 1. Une reprise conserve l’épisode réellement regardé et calcule l’heure de fin à partir du temps restant. Le classement en 30 ou 90 minutes porte sur la durée totale. Les rangées sans titre admissible sont masquées. « 30 min max » signale l’absence de durée connue et distingue trois tranches jusqu’à 25, 28 et 30 minutes.

## Rendu et contrôles

La mosaïque transmet la position de la fenêtre vidéo. En descendant dans les rangées, un aperçu déjà prêt peut rester attaché pendant 900 ms pour finir le mouvement. Revenir d’une collection aux rangées masquées derrière elle ne redémarre pas de décodeur. La remontée vers la mosaïque réactive la fenêtre.

La [charte TV](../DESIGN.md) s’applique à la mosaïque, au billet et aux rangées. L’accueil utilise la densité de l’application à 85 % et la taille de texte système. Chaque colonne garde sa place. Les titres de rubrique sont en Geist 30 sp, le texte courant en 15 sp. Une affiche réserve au plus deux lignes à son titre. Les logos sont cadrés sur fond charbon, avec un bandeau opaque pour le nom de la chaîne.

Le contour argent apparaît dès le changement de focus. Les commandes et les libellés restent fixes. Seule l’image peut grandir de 2 % en 120 ms. Les panneaux se fondent en 115 ms. Les durées et la courbe proviennent de `PopcornMotion`. Les animations sont désactivées quand le réglage système est à zéro.

Le guide et l’aperçu de la dernière colonne latérale restent prêts. Un passage rapide ne déclenche pas la préparation des rangées complètes. La télécommande reste utilisable pendant les transitions.

Depuis la racine du dépôt, exécuter les tests de l’accueil.

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest --tests 'com.popcorn.live.ui.home.*'
```

Les tests de géométrie vérifient les marges et le cadrage de la vidéo en 960 × 540, 1 280 × 720 et 1 920 × 1 080. Un test de focus vérifie que le bouton et son voisin gardent leurs dimensions. Le parcours Robolectric couvre les API 28 et 35, le billet, les deux choix d’envie, les retours, la mémorisation des rangées et l’absence de lecture réseau au focus. Il utilise un faux accès aux durées. Sur appareil, contrôler aussi le cadrage du flux, les changements rapides de sens, le coût des animations, les titres longs, les différentes tailles de texte et le retour depuis une fiche ou une collection.
