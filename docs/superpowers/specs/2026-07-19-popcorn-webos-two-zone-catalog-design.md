# Popcorn webOS — Catalogue à deux zones

Date : 19 juillet 2026

## Objectif

Simplifier le catalogue Live TV pour ne conserver que deux zones interactives :

1. la liste des catégories à gauche ;
2. la grille des chaînes dans la zone principale.

Le champ de recherche et les boutons « Actualiser » et « Modifier le compte »
sont supprimés, ainsi que leur logique devenue inutile.

## Interface

La colonne de gauche conserve le logo et la liste des catégories. La zone
principale conserve le titre « Chaînes TV », le compteur ou message d’état, puis
la grille des chaînes.

Le titre, le compteur et les messages de chargement, de catalogue vide ou
d’erreur restent visibles, mais ne peuvent pas recevoir le focus.

Aucun champ de recherche, bouton d’actualisation ou bouton de configuration
n’est rendu dans le catalogue.

## Navigation D-pad

### Catégories vers chaînes

- Depuis une catégorie, **Droite** place le focus sur la première chaîne
  actuellement affichée.
- Si la catégorie ne contient aucune chaîne, Droite est consommée et le focus
  reste sur la catégorie.

### Chaînes vers catégories

- Depuis une chaîne de la première colonne logique, **Gauche** place le focus sur
  la catégorie sélectionnée.
- Si la catégorie sélectionnée n’est pas retrouvée, « Toutes » est utilisée.
- Depuis les autres colonnes, Gauche reste dans la grille et cible la chaîne la
  plus proche située à gauche sur la même ligne logique.

### Navigation verticale

- Depuis la première ligne logique, **Haut** est consommée et le focus reste sur
  la chaîne.
- Depuis les lignes suivantes, Haut cible la chaîne la plus proche de la ligne
  précédente sans quitter la grille.
- Depuis une chaîne qui possède une ligne suivante, **Bas** cible d’abord cette
  ligne, puis la chaîne dont le centre horizontal est le plus proche.
- Des écarts verticaux de 2 px ou moins entre deux cartes sont considérés comme
  appartenant à la même ligne logique ; la proximité horizontale départage
  alors les cartes indépendamment de leur ordre dans le DOM.
- Depuis la dernière ligne logique, Bas rejoint « Afficher plus » lorsque ce
  bouton est rendu sous la carte. Sans ce bouton, Bas est consommée et le focus
  reste sur la chaîne afin de ne jamais rejoindre la liste des catégories.
- Depuis « Afficher plus », Haut revient à la chaîne la plus proche de la ligne
  précédente.
- Les autres déplacements spatiaux continuent de fonctionner dans la grille.

### Activation et retour

- OK sur une catégorie applique le filtre et conserve le comportement actuel de
  passage à la première chaîne correspondante.
- OK sur une chaîne ouvre le lecteur.
- Retour depuis le lecteur restaure le catalogue et la chaîne précédemment
  ouverte.

## Données et actualisation

Le catalogue est lu depuis le cache puis actualisé automatiquement au lancement,
comme aujourd’hui. La suppression du bouton « Actualiser » ne supprime pas cette
actualisation automatique.

La recherche est retirée du modèle d’état Live : les chaînes sont filtrées
uniquement par catégorie. Les messages « Aucune chaîne trouvée » liés à une
requête disparaissent ; une catégorie vide affiche « Aucune chaîne dans cette
catégorie ».

La suppression de « Modifier le compte » rend l’écran de configuration
accessible uniquement lorsque l’application ne possède pas de configuration
valide. Pour changer de compte, l’utilisateur réinitialise l’application puis
saisit les nouveaux identifiants.

## Architecture

`liveScreen.js` ne crée plus les trois contrôles d’en-tête et ne conserve que le
chargement automatique interne. Son gestionnaire de zones prend en charge les
frontières Gauche, Droite, Haut et Bas qui doivent rester déterministes.
« Afficher plus » appartient à la zone logique des chaînes, mais les calculs
entre cartes utilisent uniquement les éléments `.channel-card`. Il reste ainsi
accessible verticalement sans pouvoir remplacer la première chaîne ciblée par
Catégorie + Droite.

`state.js` supprime la propriété et les fonctions de recherche. Le filtrage
visible dépend uniquement de la catégorie sélectionnée et de la limite
d’affichage.

`app.js` n’injecte plus de callback de modification du compte dans l’écran Live.
Le routeur clavier garde la priorité donnée au gestionnaire de l’écran actif.

Le moteur de focus partagé reste générique et n’intègre aucune règle propre au
catalogue.

## États limites

- Catalogue vide : aucune carte n’est focalisable ; Droite depuis une catégorie
  ne déplace pas le focus.
- Catégorie vide : même comportement.
- Première ligne : Haut ne peut pas rejoindre un élément d’en-tête supprimé.
- Dernière ligne : Bas rejoint « Afficher plus » s’il se trouve sous la carte ;
  sinon il reste sur la chaîne courante et ne rejoint pas une catégorie.
- Première colonne : Gauche rejoint toujours une catégorie et jamais le logo.
- Catégorie sélectionnée absente après un re-rendu : retour vers « Toutes ».
- Bouton « Afficher plus » : il reste dans la zone de grille, Haut revient vers
  une chaîne, mais il ne remplace pas la première chaîne comme cible de
  Catégorie + Droite.

## Validation

Les tests automatisés vérifient :

1. l’absence des trois contrôles supprimés ;
2. l’absence de recherche dans le modèle d’état Live ;
3. Catégorie + Droite vers la première chaîne ;
4. Catégorie + Droite consommée lorsque la grille est vide ;
5. Première colonne + Gauche vers la catégorie sélectionnée ;
6. Autre colonne + Gauche vers une chaîne de la même ligne ;
7. Première ligne + Haut consommée sans déplacement ;
8. Ligne suivante + Haut vers une chaîne de la ligne précédente ;
9. Bas vers la chaîne la plus proche de la ligne suivante, y compris lorsque
   cette ligne est incomplète ;
10. la tolérance de 2 px sur les lignes Haut et Bas, indépendamment de l’ordre
    des cartes ;
11. Dernière ligne + Bas vers « Afficher plus », puis « Afficher plus » + Haut
    vers la chaîne la plus proche ;
12. Dernière ligne + Bas consommée sans déplacement en l’absence de pagination ;
13. la restauration du focus après lecture ;
14. le chargement automatique du catalogue.

Après packaging et installation sans reset, les règles sont rejouées sur la TV
LG avec le catalogue réel. L’état final doit afficher le catalogue normal, sans
contrôle d’en-tête interactif, et conserver les identifiants locaux.
