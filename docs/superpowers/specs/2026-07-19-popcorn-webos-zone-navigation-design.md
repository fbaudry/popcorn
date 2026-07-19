# Popcorn webOS — Navigation D-pad par zones

Date : 19 juillet 2026

## Objectif

Rendre les passages entre les trois zones du catalogue prévisibles à la
télécommande LG :

1. catégories à gauche ;
2. recherche dans l’en-tête ;
3. grille des chaînes.

La navigation géométrique actuelle reste responsable des déplacements ordinaires.
L’écran Catalogue intercepte les passages de frontière décrits ci-dessous ainsi
que **Haut** dans la grille, afin que ce déplacement ne puisse jamais sélectionner
un élément d’une autre zone.

## Comportement

### Catégories vers chaînes

- Depuis n’importe quel bouton de catégorie, **Droite** place le focus sur la
  première chaîne actuellement affichée.
- La grille reste celle de la catégorie déjà sélectionnée ; Droite ne sélectionne
  pas automatiquement la catégorie qui porte seulement le focus.
- Si la grille ne contient aucune chaîne, le focus reste sur la catégorie.

### Chaînes vers recherche

- Depuis une chaîne de la première ligne logique de la grille filtrée, **Haut**
  place le focus sur le champ de recherche.
- Depuis toute autre ligne, **Haut** reste dans la zone des chaînes et place le
  focus sur la chaîne géométriquement la plus proche au-dessus. La distance
  verticale est prioritaire, puis la distance horizontale départage les chaînes
  d’une même ligne.
- **Haut** est toujours consommé depuis une chaîne. Si aucune cible interne
  n’existe, le focus ne bouge pas.
- Le défilement de la page ne transforme pas une ligne intermédiaire en première
  ligne : la frontière correspond au début réel de la grille filtrée.

### Recherche vers catégories

- Depuis le champ de recherche, **Gauche** place le focus sur la catégorie
  sélectionnée.
- Si aucune catégorie sélectionnée n’est retrouvée, le focus revient sur
  « Toutes ».

### Autres déplacements

- Les autres touches et les autres contrôles de l’en-tête conservent leur
  fonctionnement actuel.
- La sélection par OK, le pointeur Magic Remote, la restauration du focus après
  lecture et le bouton Retour ne changent pas.

## Architecture

Les éléments du catalogue déclarent leur zone avec un attribut sémantique
`data-focus-zone`. L’écran Catalogue expose un gestionnaire de touche pour les
trois transitions spéciales et pour le déplacement **Haut** interne à la grille.

Le routeur clavier de l’application appelle d’abord ce gestionnaire lorsqu’il
existe. S’il ne traite pas la touche, il délègue au gestionnaire spatial générique
existant. **Haut** depuis une chaîne est toujours traité par l’écran Catalogue et
n’est donc jamais délégué. Cette séparation évite d’ajouter des règles propres au
catalogue dans le moteur de focus partagé avec les autres écrans.

La détection de la première ligne compare la position verticale de la chaîne
courante avec la position minimale des cartes de chaîne rendues, avec une petite
tolérance pour les différences d’arrondi du moteur webOS. Pour les autres lignes,
la cible est choisie uniquement parmi les cartes de chaîne rendues, par distance
verticale puis horizontale.

## États limites

- Catalogue vide : Droite depuis les catégories ne déplace pas le focus.
- Recherche sans résultat : même comportement qu’un catalogue vide.
- Bouton « Afficher plus » : il reste géré par la navigation spatiale et n’est pas
  considéré comme une chaîne de première ligne.
- Re-rendu après filtre ou changement de catégorie : les règles utilisent
  uniquement les éléments présents dans le DOM courant.

## Validation

Les tests automatisés vérifient :

1. Catégorie + Droite vers la première chaîne.
2. Catégorie + Droite sans chaîne, sans déplacement.
3. Première ligne + Haut vers la recherche.
4. Ligne suivante + Haut vers la chaîne la plus proche au-dessus, sans quitter
   la grille.
5. Recherche + Gauche vers la catégorie sélectionnée.
6. Recherche + Gauche vers « Toutes » si la sélection est absente.
7. Les déplacements génériques et l’activation par OK continuent de fonctionner.

Après packaging et installation sans reset, ces transitions sont vérifiées sur
la TV LG avec le catalogue IPTV réel. Les identifiants locaux ne sont ni affichés
ni ajoutés au paquet.
