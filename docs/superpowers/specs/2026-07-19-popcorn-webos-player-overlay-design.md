# Popcorn webOS — Overlay automatique du lecteur

Date : 19 juillet 2026

## Objectif

Afficher le nom de la chaîne, l’état de lecture et le bouton « Retour » lorsque
le lecteur s’ouvre, puis masquer cet overlay après trois secondes d’inactivité.
Toute nouvelle activité de la télécommande le fait réapparaître sans provoquer
d’action accidentelle.

## Cycle d’affichage

### Chargement

- L’overlay est visible dès l’ouverture du lecteur.
- Le nom de la chaîne, « Chargement… » et le bouton « Retour » restent visibles
  tant que la vidéo n’a pas commencé à jouer.
- Aucun timer de masquage ne s’exécute pendant le chargement.

### Lecture

- L’événement `playing` démarre un délai d’inactivité de 3 000 ms.
- À l’expiration du délai, l’overlay passe à l’état caché avec un fondu court.
- Le flux vidéo continue sans interruption.
- Le bouton « Retour » n’est plus focalisable ni exposé comme visible lorsque
  l’overlay est caché.

### Réveil

- Une touche directionnelle ou OK reçue lorsque l’overlay est caché le rend
  visible et restaure le focus sur « Retour ».
- Cette première touche est consommée : OK ne ferme pas le lecteur et une flèche
  ne déclenche pas une autre navigation.
- Une nouvelle période de 3 000 ms commence après le réveil.
- Lorsque l’overlay est déjà visible, une touche directionnelle ou OK réinitialise
  le délai puis conserve son comportement normal.
- Un mouvement, survol ou clic du Magic Remote rend aussi l’overlay visible et
  réinitialise le délai.

### Retour

- La touche Retour conserve la priorité du routeur applicatif.
- Elle ferme immédiatement le lecteur, que l’overlay soit visible ou caché.
- Elle ne sert pas uniquement à réveiller l’overlay.

### Erreur

- Une erreur vidéo annule le délai.
- L’overlay reste visible afin d’afficher le message d’erreur et le bouton
  « Retour ».
- Les activités suivantes ne redémarrent pas le masquage tant que le lecteur est
  en erreur.

## Architecture

`playerScreen.js` contient un petit contrôleur d’overlay indépendant du DOM. Il
gère trois informations : lecture commencée, erreur active et visibilité. Il
reçoit des fonctions de planification injectables pour rendre les délais
déterministes dans les tests.

Le contrôleur expose les opérations suivantes :

- démarrer la période d’inactivité lorsque la lecture commence ;
- signaler une activité ;
- signaler une erreur ;
- indiquer si l’overlay est visible ;
- détruire le contrôleur et annuler tout timer.

L’écran Player expose `handleKey`. Le routeur applicatif lui donne déjà la
priorité pour les touches autres que Retour :

- overlay caché : `handleKey` le réveille et retourne `true` ;
- overlay visible : `handleKey` réinitialise le délai et retourne `false` pour
  laisser le gestionnaire de focus traiter la touche.

Le bouton « Retour » reste dans le DOM. Lors du masquage, l’écran lui applique
`aria-hidden="true"` afin que le gestionnaire de focus ne puisse pas le
réutiliser. Lors du réveil, l’attribut repasse à `false` et le focus est restauré.

## Présentation

L’état caché utilise une classe CSS dédiée sur `.player-overlay` :

- opacité à zéro ;
- absence d’interaction pointeur ;
- transition d’opacité courte ;
- aucune modification de taille ou de position du lecteur vidéo.

Les états de chargement et d’erreur restent prioritaires sur le masquage.

## Nettoyage

À la destruction du Player :

- tout timer d’inactivité est annulé ;
- les écouteurs vidéo et Magic Remote ajoutés par l’écran sont supprimés ;
- la vidéo est mise en pause ;
- la source contenant les identifiants est retirée, comme aujourd’hui.

Aucun callback ne doit modifier le DOM après destruction.

## Validation

Les tests automatisés vérifient :

1. aucun masquage pendant le chargement ;
2. masquage exactement après 3 000 ms de lecture ;
3. activité avant expiration qui redémarre le délai ;
4. première touche cachée qui réveille et est consommée ;
5. touche visible qui redémarre le délai et reste déléguée ;
6. Magic Remote qui réveille l’overlay ;
7. erreur qui maintient l’overlay visible ;
8. bouton « Retour » exclu du focus lorsque l’overlay est caché ;
9. destruction qui annule le timer et les écouteurs ;
10. nettoyage de la source vidéo toujours effectif.

Après installation sans reset, la TV LG valide le fondu réel, le délai, le
réveil par D-pad et Magic Remote, Retour visible/caché, l’erreur si elle peut être
provoquée sans modifier les identifiants, puis le retour final au catalogue.
