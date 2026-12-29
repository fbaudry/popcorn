# Accueil Android TV

Le focus initial est sur le direct. Gauche et droite changent de colonne. Haut rejoint le titre cliquable, puis la recherche, les paramètres et le profil. Bas au bord de chaque colonne ouvre les rangées correspondantes ou le guide TV. Retour ferme le sélecteur d’envie ou les rangées avant de lancer la première chaîne disponible.

- **À découvrir** masque le titre et son affiche. OK le révèle, puis ouvre la fiche. Maintenir OK explique le choix et permet de donner un avis. « Mon envie » sélectionne un genre et « Autre idée » avance dans les suggestions. Dans « À deux », chacun choisit une envie. Le classement privilégie les titres correspondant aux deux envies, puis à l’une d’elles. Sans genre correspondant, les propositions restent accessibles.
- **Guide TV** affiche les chaînes épinglées dans [Première séance](premiere-seance.md), puis la dernière chaîne, les chaînes récentes et des propositions du catalogue. Jusqu’à quatre stations distinctes apparaissent. La prévisualisation muette réutilise le lecteur du direct quand les aperçus sont activés. Le décor local reste disponible en cas d’échec.
- **Ciné & séries** alterne une à quatre affiches, selon les titres disponibles. Les rangées réunissent reprises, sélections et favoris du profil, avec un accès aux deux catalogues même à vide. Une rangée propose au plus huit choix avant « Tout voir ». Le retour de fiche préserve la sélection.

Le zoom des boutons, des logos de chaînes et des affiches de la dernière rangée garde leur bord inférieur aligné. Une affiche seule grandit moins pour laisser le titre visible.

## Depuis « Tout voir »

La grille part des miniatures de « Tout voir ». Le déploiement dure 613 ms et le retour 467 ms à vitesse normale. La touche Retour et la remontée depuis les filtres retrouvent la carte d’origine. Une nouvelle pression pendant la transition inverse le mouvement depuis sa position courante. Le réglage système qui désactive les animations est respecté.

Les sélections éditoriales et les reprises conservent leurs identifiants, leur ordre et leurs types. Les deux catalogues complets restent paginés. Consulter [la découverte et les durées](home-motion.md), [les filtres](catalogue-filters.md) et [les fiches](cinema-navigation.md).

## Données et limites

L’accueil lit les aperçus Room de 80 films et 80 séries au maximum, sans modifier les filtres des catalogues. Les favoris sont lus séparément. Les suggestions locales dépendent des genres du fournisseur. Les durées et heures de fin ne sont pas déduites d’une fiche incomplète. Les chaînes récentes supplémentaires disparaissent au changement de session. Aucune migration ni donnée externe supplémentaire n’est requise.

## Validation

```bash
./gradlew :app:testDebugUnitTest --tests 'com.popcorn.live.ui.home.*' --max-workers=2
POPCORN_FULL_CHECK=1 ./scripts/check.sh
```

Sur Android TV, vérifier le chargement à froid, le billet et les deux envies, les retours de fiche et de recherche, le guide, puis le passage au direct avec et sans aperçu. Confirmer l’arrêt du son en quittant la lecture et l’isolation des reprises après changement de profil. Répéter sans programme, sans affiche et sans historique.
