# Contribuer à Popcorn

## Proposer une idée ou signaler un bug

Cherche d’abord dans les [issues ouvertes et fermées](https://github.com/fbaudry/popcorn/issues?q=is%3Aissue). Si le sujet existe, complète-le en commentaire. Sinon, [ouvre une issue](https://github.com/fbaudry/popcorn/issues/new/choose) par évolution ou par bug.

Les échanges sont publics. Ne publie aucun secret, identifiant, lien de flux ou renseignement sur ton compte. Masque les informations personnelles sur les captures et dans les journaux.

## Choisir un sujet

1. **[À discuter](https://github.com/fbaudry/popcorn/issues?q=is%3Aissue%20is%3Aopen%20-label%3A%22help%20wanted%22)** — L’équipe précise le périmètre, le résultat observable et la base de code publique à utiliser. Si ton APK se comporte différemment de `main`, indique la version installée et le commit comparé dans l’issue. Attends que l’équipe confirme la base.
2. **[À prendre](https://github.com/fbaudry/popcorn/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22help%20wanted%22%20no%3Aassignee)** — L’équipe ajoute le label `help wanted` aux sujets validés. La liste affiche uniquement les issues ouvertes portant ce label et sans personne assignée.
3. **En cours** — Propose-toi en commentaire et attends que l’équipe t’assigne l’issue avant de commencer. L’issue disparaît alors de la liste « À prendre ». Si tu dois passer la main, préviens l’équipe pour qu’elle retire l’assignation.

## Développer et faire relire

Crée une branche dédiée à partir de la base convenue, par exemple `fix/retour-fiche-film`. Sans accès en écriture au dépôt, [crée un fork](https://github.com/fbaudry/popcorn/fork) et travaille sur une branche de ce fork.

Lance les contrôles du [guide de développement](docs/development.md) qui correspondent à tes changements.

- **Android TV et Fire TV** — Lance `./scripts/check.sh` à la racine du dépôt.
- **LG webOS** — Dans `webos/`, lance `npm test` puis `npm run check`.

Pour une interface TV, décris un parcours vérifiable à la télécommande.

> Dans **Films**, le focus est sur la troisième affiche. **OK** ouvre sa fiche. **Retour** replace le focus sur la même affiche et conserve le défilement.

Ouvre une [pull request](https://github.com/fbaudry/popcorn/pulls) vers `main` et demande une relecture. Indique ce qui change, les contrôles effectués, leurs résultats et les limites. Utilise `Closes #123` si la PR résout toute l’issue, ou une référence simple comme `#123` pour un travail partiel.

L’équipe fusionne après relecture et vérification. La publication d’une nouvelle version de Popcorn est une étape distincte.
