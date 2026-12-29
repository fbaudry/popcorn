# Première séance

Après la connexion et le démarrage, chaque profil peut personnaliser son accueil. Le parcours garde la télécommande active même si des images manquent. Le choix de profil et l’attribution d’une bibliothèque existante restent prioritaires. Sur un compte neuf sans historique, le profil provisoire « Invité » permet d’entrer directement dans la personnalisation.

## Parcours

1. Choisir un prénom et un décor. Régler le pays, la langue, les pistes et la qualité.
2. Choisir ses univers. Seules les étapes utiles apparaissent ensuite. Un profil cinéma peut ignorer les sports. Le choix d’un sport donne accès aux équipes et compétitions.
3. Un appui sur un genre le marque, deux le renforcent, trois annulent le choix. « Masquer des genres » les écarte des suggestions. Les recherches et les catalogues complets restent accessibles.
4. Épingler jusqu’à quatre chaînes. La première passe en tête de la mosaïque à l’arrivée. Ensuite la dernière chaîne regardée est prioritaire. Le casting présente douze titres au maximum. Une autre série d’affiches est disponible si l’échantillon le permet.
5. Choisir son rythme, régler la part de découverte et décider si les consultations influencent les suggestions.
6. Vérifier le billet, modifier une réponse ou lancer le générique. OK permet de le passer. L’arrivée se fait sur la [mosaïque](home-mosaic.md) avec son guide, ses fiches et ses rangées.

« Plus tard » demande confirmation et conserve les réponses déjà saisies. Dans **Paramètres → Mon univers**, revoir le début réutilise ces réponses. Le billet donne un accès direct à chaque étape. Sur le billet mystère de l’accueil, OK révèle le titre, puis ouvre la fiche. Maintenir OK propose une explication et des avis modifiables.

## Données et limites

- Le brouillon appartient à la session du profil. La validation écrit une préférence JSON versionnée dans le stockage local des profils, isolée par compte et bibliothèque. Une préférence illisible rouvre le parcours. Aucune migration Room.
- Le casting et le billet utilisent au plus les 80 films et 80 séries de l’aperçu existant. Les [rubriques](home-mosaic.md#rubriques-du-catalogue) ont leur propre échantillon. L’échantillon ne couvre pas forcément toutes les catégories. La clé d’une catégorie associe son type et son identifiant opaque dans le catalogue actif. Un genre explicite prime sur le nom de rubrique. Les indices de langue ne certifient aucune piste.
- Les avis portent sur le type et l’identifiant du titre. Le profil garde les 120 derniers avis et au plus 12 consultations distinctes. Désactiver l’apprentissage vide ces consultations et conserve les avis explicites. Le classement reste local. L’affichage des images utilise le chargeur habituel du catalogue.
- Le choix des chaînes parcourt la liste déjà chargée hors du fil principal et ne conserve que les meilleures candidates. Le parcours peut être annulé. Le déplacement du focus ne relance pas le classement.
- La langue et la qualité sont appliquées aux pistes disponibles lors de l’ouverture du lecteur. Une piste principale ne garantit pas la version originale. Les réglages manuels du lecteur restent disponibles.

## Vérification et retour arrière

Depuis la racine du dépôt, sur un environnement Android déjà configuré, exécuter les contrôles suivants.

```bash
./gradlew :app:testDebugUnitTest --tests 'com.popcorn.live.ui.onboarding.*'
./scripts/check.sh
```

Tester un profil neuf, un profil déjà configuré, le passage par « Plus tard », le retour depuis un dialogue et le changement de profil. Vérifier un catalogue vide puis deux rubriques homonymes de types différents. Tester la télécommande avec et sans animations, l’accès aux trois espaces et la reprise après redémarrage. Comparer à froid et à chaud sur la même cible.

Pour revenir à l’interface précédente, révoquer le commit de la fonctionnalité, reconstruire avec la même signature et installer sans effacer les données. Les préférences supplémentaires seront ignorées. Les profils et bibliothèques conservent leur format.
