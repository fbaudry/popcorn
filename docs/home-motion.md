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

La fenêtre vidéo reste fixe. Dès la descente dans les rangées, la mosaïque la masque et la tuile emporte l’image du programme ou le logo de la chaîne. Un aperçu prêt peut rester attaché pendant 900 ms. Revenir d’une collection aux rangées masquées derrière elle ne redémarre pas de décodeur.

Au retour, la mosaïque redemande immédiatement le même cadrage pour réutiliser l’aperçu ou le préparer. Le masque reste fermé jusqu’à l’arrivée de la tuile, même en cas d’inversion rapide. Une fois la tuile en place et la vidéo prête, le visuel de substitution disparaît en 115 ms. Sans animations, la tuile et le masque basculent ensemble, sans fondu.

Le gabarit suit la largeur de l’écran, avec 1 280 × 720 comme référence. Le focus est lu localement. Quand l’accueil reste au repos sur le direct après le démarrage, il prépare successivement les aperçus et les deux premières rangées de « Ciné & séries » et « À découvrir ». Chaque étape laisse du temps aux commandes de la télécommande. Une ouverture anticipée affiche les deux rangées sans attendre la fin de la préparation. Les panneaux masqués ne dessinent rien et ne prennent pas le focus. Les déplacements de la mosaïque, de l’aperçu et des rangées utilisent des couches distinctes et un temps commun réversible de 555 ms. Le profil de rendu jusqu’à Android 10 réduit les couches imbriquées en conservant le zoom externe et le contour. Le flou matériel du billet exige Android 12. Les versions antérieures utilisent le zoom et un fondu. Le réglage système qui désactive les animations désactive également la pulsation du direct.

Depuis la racine du dépôt, exécuter les tests de l’accueil.

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest --tests 'com.popcorn.live.ui.home.*'
```

Le parcours Robolectric couvre les API 28 et 35, le billet, les deux choix d’envie, les retours, la mémorisation des rangées et l’absence de lecture réseau au focus. Il utilise un faux accès aux durées. Sur appareil, contrôler aussi le cadrage du flux, les changements rapides de sens, le coût des animations, les titres longs, les différentes tailles de texte et le retour depuis une fiche ou une collection.

## Focus des rangées

Les cartes gardent une clé de colonne dans leur rangée pendant le défilement. Seule la rangée sélectionnée accepte le focus. Une restauration automatique du focus lors du retrait d’une carte hors champ ne doit jamais activer la rangée voisine.

Depuis la première carte d’une rangée de huit titres, aller jusqu’à « Tout voir » et revenir avec les seules flèches horizontales. Vérifier le contour à chaque décalage. Puis descendre et remonter pour contrôler que les deux rangées restent accessibles et conservent leur colonne.

```bash
./gradlew :app:testDebugUnitTest --tests '*ShelfFocusTest'
```

## Premier passage

Une rangée ne compose que les affiches visibles et leurs voisines immédiates. La translation tient compte de l’arrondi de chaque emplacement supprimé. La colonne sélectionnée, le point de départ de « Tout voir » et les durées des animations restent identiques. Sur les appareils jusqu’à Android 10, une tuile initialise son animation de zoom à sa première prise de focus.

Pour comparer les passages sur une installation de test déjà configurée, redémarrer uniquement le processus de test, en conservant les caches sur disque. Partir de la tuile du direct. À délai constant après le démarrage, mesurer séparément les quatre étapes avec `adb shell dumpsys gfxinfo PAQUET reset` avant chacune et `adb shell dumpsys gfxinfo PAQUET framestats` après.

1. Appuyer sur Droite puis Haut pour atteindre le titre « Ciné & séries ».
2. Appuyer sur OK et laisser finir la transition.
3. Sur une rangée pleine, faire six pas vers la droite puis six vers la gauche.
4. Descendre deux fois puis remonter deux fois.

Revenir au direct par Retour, Gauche, Bas et répéter sans redémarrage. Comparer les images en retard et le 95ᵉ percentile par étape. Refaire le parcours côté « À découvrir » en inversant les directions entre les espaces. Vérifier aussi une ouverture immédiate et le retour depuis « Tout voir ». Séparer les captures vidéo des mesures de temps de rendu.
