# Recherche et fiches sur TV

Depuis l’accueil ou un catalogue, maintenir ↑ ouvre la recherche. Une pression courte conserve la navigation habituelle. Le clavier s’ouvre sur **A**. Pour saisir du texte, utiliser les flèches puis **OK**, ou un clavier physique.

- Depuis la première rangée, ↑ rejoint le périmètre actif. Sélectionner **Filtrés**, **Rubrique** ou **Partout** selon le contexte. Chaque compteur affiche **…** pendant le calcul, puis le nombre de correspondances, y compris zéro. Un échec de lecture peut laisser un compteur absent.
- Depuis le bord droit du clavier, → rejoint les résultats. Utiliser ← et → pour les parcourir. Depuis le premier résultat, ← revient à la dernière touche utilisée. ↓ permet d’élargir la recherche ou de réessayer si l’action est disponible.
- **OK** ouvre la fiche d’un film ou d’une série. Sur une chaîne ou un programme, **OK** ouvre le direct. **Retour** depuis la fiche retrouve le résultat sélectionné et la requête.
- Sur la fiche film, ↓ depuis la lecture rejoint les versions disponibles ou **Ma liste**. L’action **Synopsis et équipe** ouvre le texte complet. ↑ et ↓ le font défiler. **Retour** revient à l’action d’origine.
- Sur une série, ↓ rejoint les saisons puis les épisodes. ← et → parcourent la rangée. **OK** lance l’épisode ciblé. ↓ permet de modifier le statut vu. Marquer un épisode vu efface son éventuelle reprise.

## Vérification

Avec un catalogue de test, comparer un titre avec image panoramique, un titre avec affiche seule et un titre sans image. Vérifier les retours après une sélection, une lecture et une modification de favori. Pour simuler la télécommande et les arrivées différées des compteurs sous Robolectric, exécuter depuis la racine du dépôt

```sh
./gradlew :app:testDebugUnitTest --tests '*MovieRemoteTest' --tests '*CatalogSearch*Test'
```
