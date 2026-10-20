# Chantier 2 — fiche série et suivi de lecture

Le chantier validé couvre la fiche série, les saisons, les épisodes vus, la reprise et l’enchaînement.

La fiche occupe tout l’écran. Un bandeau réunit affiche, titre, métadonnées utiles, résumé et action principale. Les saisons filtrent une liste d’épisodes large, avec progression et commande « Marquer vu / non vu ». Le bouton principal reprend l’épisode commencé le plus récent, propose le premier non vu, ou permet de revoir une série terminée. Le résumé complet reste accessible. Retour conserve la recherche et le filtre du catalogue.

Les épisodes vus sont conservés dans une table dédiée de la bibliothèque utilisateur. Une migration explicite 1 → 2 préserve favoris, reprises et dernière chaîne. La fin de lecture marque l’épisode vu ; une progression dans les dernières 60 secondes, et après 90 % de la durée, fait de même. Revoir un épisode ne supprime pas son état vu. Un marquage manuel reste réversible.

Le lecteur connaît la liste ordonnée des épisodes, y compris les changements de saison. Il propose l’épisode suivant et l’enchaîne dix secondes après la fin. Retour à la série permet d’annuler cet enchaînement. Le dernier épisode revient à une proposition de retour, sans boucler. Les callbacks de progression restent liés à la lecture qui les a produits.

Les requêtes de fiche abandonnées sont annulées et ne peuvent remplacer la fiche d’une autre série. Chargement, erreur avec réessai et absence d’épisodes disposent d’états explicites. Les titres d’épisodes retirent les préfixes de langue et la répétition du nom de série quand ils sont reconnaissables.

Vérification : tests de sélection/reprise, transitions de lecteur et callbacks tardifs ; tests Room de migration et d’état vu ; compilation, lint et navigation D-pad sur le Fire Stick. Aucun contenu de catalogue réel ni identifiant de connexion n’entre dans le dépôt.
