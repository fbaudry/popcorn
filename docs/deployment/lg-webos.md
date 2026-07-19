# Installer Popcorn Sur Une TV LG webOS

Ce guide concerne l'installation native sur TV LG webOS, sans Firestick. L'APK Android ne peut pas être installé sur webOS ; le port LG vit dans `webos/` et se package en IPK.

La version webOS `0.2.0` est volontairement limitée à la TV en direct :

- configuration Xtream au premier lancement ;
- catalogue à deux zones avec catégories à gauche et cartes des chaînes dans la
  zone principale ;
- actualisation automatique avec repli sur le dernier catalogue en cache ;
- lecture HLS native en plein écran ;
- navigation par flèches, OK, Retour et pointeur Magic Remote.

Le catalogue présente deux zones interactives : la liste des catégories et la
grille. La grille contient les cartes des chaînes et peut aussi contenir
`Afficher plus`. Aucun contrôle d'en-tête de recherche, d'actualisation ou de
modification du compte n'est présent. Pour changer de compte, réinitialise
l'application puis saisis les nouvelles valeurs de connexion.

La TV cible connue est une LG UK6300PLB, firmware `05.50.70`. L'interface reste donc compatible avec le navigateur webOS 4.x et utilise Flexbox.

## 1. Installer Les Outils LG

Installe LG webOS TV CLI ou webOS Studio, puis vérifie que les commandes `ares-*` sont disponibles :

```bash
ares-package --version
ares-install --version
ares-launch --version
ares-setup-device --version
```

Si ces commandes sont introuvables, `npm run package` ne pourra pas créer l'IPK.

## 2. Activer Developer Mode Sur La TV

1. Connecte la TV LG et le Mac au même réseau.
2. Sur la TV, ouvre le LG Content Store.
3. Installe l'application `Developer Mode`.
4. Lance `Developer Mode`.
5. Connecte-toi avec un compte LG Developer.
6. Active `Dev Mode Status`.
7. Redémarre la TV si elle le demande.
8. Rouvre `Developer Mode`.
9. Note l'adresse IP affichée.
10. Active `Key Server`.

Le Developer Mode est temporaire. Prolonge la session dans l'application Developer Mode avant son expiration.

## 3. Déclarer La TV Sur Le Mac

Ajoute la TV comme cible webOS :

```bash
ares-setup-device --add lg-tv
```

Valeurs habituelles :

- host/address : adresse IP affichée par `Developer Mode` ;
- port : `9922` ;
- user : `prisoner` ;
- password : vide si la connexion par clé est utilisée.

Récupère ensuite la clé depuis la TV :

```bash
ares-novacom --device lg-tv --getkey
```

Entre la passphrase affichée par `Developer Mode`, puis vérifie la cible et la connexion :

```bash
ares-setup-device --list
ares-device -i --device lg-tv
```

La cible enregistrée `lg-tv` utilisait précédemment `192.168.86.31:9922`. Si l'adresse de la TV a changé, mets à jour cette cible avec `ares-setup-device`, puis répète le contrôle en lecture seule.

## 4. Valider Et Créer L'IPK

Depuis la racine du dépôt :

```bash
cd webos
npm test
npm run check
npm run package
```

Les tests valident les URLs Xtream, la normalisation des données, le stockage, la navigation télécommande, les écrans et le contrat du service. Le contrôle de projet vérifie les fichiers requis, la syntaxe ES5, l'absence d'anciens modules multi-sections et la protection des identifiants.

Le script de packaging exécute de nouveau `npm run check`, puis construit une copie temporaire minimale de l'application avec `appinfo.json`, `package.json`, `index.html`, `css/`, `js/` et les assets publics. Il exclut explicitement `assets/generated`, `tests` et `scripts`, puis demande à `ares-package` d'empaqueter cette copie avec le service provenant de `services/xtream`.

Il crée `webos/com.popcorn.live.webos_0.2.0_all.ipk`. Les IPK sont des artefacts locaux ignorés par Git.

## 5. Effectuer La Première Installation Propre

Après validation et packaging, exécute exactement :

```bash
cd webos
npm test
npm run check
npm run package
POPCORN_RESET_APP=1 LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

`POPCORN_RESET_APP=1` demande au script de désinstaller `com.popcorn.live.webos` avant la nouvelle installation. Cette désinstallation supprime les anciennes données locales webOS, notamment la configuration Xtream et le catalogue en cache. Le script installe ensuite le dernier IPK et lance Popcorn.

Cette option est destructive et doit être réservée au reset initial ou à une réinitialisation explicitement voulue. Pour les installations de développement suivantes, conserve les données locales en omettant la variable :

```bash
cd webos
LG_WEBOS_DEVICE=lg-tv npm run install:lg
```

Au premier lancement après reset, l'écran de configuration demande l'URL Xtream, l'utilisateur et le mot de passe directement sur la TV.

## 6. Test Manuel Sur La TV

Valide ces points avec la télécommande LG et le pointeur Magic Remote :

1. Les champs de configuration et le clavier virtuel LG restent utilisables.
2. Des valeurs invalides produisent une erreur en français sans afficher d'identifiants.
3. Des identifiants valides ouvrent le catalogue TV en direct.
4. Le catalogue contient deux zones interactives : la liste des catégories et
   la grille. La grille contient les cartes des chaînes et peut aussi contenir
   `Afficher plus`. Aucun contrôle d'en-tête de recherche, d'actualisation ou de
   modification du compte n'est présent.
5. Depuis une catégorie, Droite place le focus sur la première chaîne affichée.
6. Depuis une catégorie vide, Droite conserve le focus sur cette catégorie. Si
   le fournisseur ne propose aucune catégorie vide, marque ce contrôle physique
   comme non applicable et vérifie le test automatisé
   `category Right is consumed and stays put when the channel grid is empty`.
7. Depuis une chaîne de la première colonne, Gauche rejoint la catégorie
   sélectionnée.
8. Depuis une chaîne d'une autre colonne, Gauche rejoint la chaîne voisine sur
   la même ligne.
9. Depuis une chaîne de la première ligne, Haut conserve le focus sur cette
   chaîne.
10. Depuis une ligne suivante, Haut rejoint une chaîne de la ligne précédente.
11. Depuis une chaîne qui possède une ligne suivante, Bas rejoint la chaîne la
    plus proche sur cette ligne sans entrer dans la liste des catégories.
12. Des cartes dont la position verticale diffère de 2 px ou moins sont
    considérées sur la même ligne ; Haut et Bas choisissent alors la carte la
    plus proche horizontalement.
13. Quand `Afficher plus` est visible sous la dernière ligne, Bas depuis cette
    ligne rejoint le bouton, puis Haut revient à la chaîne la plus proche.
14. Sans `Afficher plus`, Bas depuis la dernière ligne conserve le focus sur la
    chaîne.
15. Catégorie + Droite cible toujours la première chaîne et jamais
    `Afficher plus`.
16. Le focus reste visible sans déplacer les cartes voisines.
17. L'échec d'un logo affiche les initiales de la chaîne.
18. Un grand catalogue affiche `Afficher plus` et reste réactif.
19. OK ouvre une chaîne en plein écran ; le nom de la chaîne, l’état et le
    bouton Retour restent visibles pendant le chargement.
20. Trois secondes après le début réel de la lecture, l’overlay disparaît avec
    un fondu court sans interrompre la vidéo.
21. Overlay caché, la première flèche ou pression sur OK affiche l’overlay et
    replace le focus sur Retour sans fermer le lecteur.
22. Overlay visible, les flèches et OK conservent leur comportement et
    redémarrent le délai de trois secondes.
23. Un mouvement, survol ou clic du Magic Remote affiche l’overlay et redémarre
    le délai.
24. La touche Retour ferme immédiatement le lecteur, overlay visible ou caché,
    puis replace le focus sur la même chaîne.
25. Un échec de lecture annule le masquage, affiche un message sûr et laisse
    l’action Retour fonctionnelle.
26. Une relance conserve la configuration, affiche le catalogue en cache et
    déclenche automatiquement son actualisation.
27. Pour changer de compte, un reset affiche de nouveau la configuration ; ce
    test destructif ne doit être exécuté que lorsqu’une réinitialisation est
    explicitement voulue.
28. Aucun écran Films, Séries, Favoris, Reprendre ou Réglages n’est présent.

## 7. Dépannage

Si `ares-package` est introuvable, installe LG webOS TV CLI ou webOS Studio et recharge le terminal.

Si la TV n'est pas détectée :

```bash
ares-setup-device --list
ares-device -i --device lg-tv
```

Vérifie que la TV et le Mac sont sur le même réseau, que `Developer Mode` est actif et que `Key Server` est activé.

Si l'app s'installe mais ne charge pas les données Xtream, le service webOS peut être indisponible ou le fournisseur peut bloquer la requête. Selon le profil TV, `ares-log` peut être indisponible :

```bash
ares-log --device lg-tv
```

Dans ce cas, utilise `ares-inspect --device lg-tv com.popcorn.live.webos` pour vérifier l'interface et tester `PalmServiceBridge` depuis l'inspecteur webOS.

Si une chaîne ne se lance pas, le flux HLS peut ne pas être compatible avec le lecteur vidéo natif de la TV. Popcorn ne transcode pas les flux.

## Références

- Documentation LG Developer Mode : https://webostv.developer.lge.com/develop/getting-started/developer-mode-app
- Types d'applications webOS TV : https://webostv.developer.lge.com/develop/getting-started/web-app-types
- Guide webOS TV CLI : https://webostv.developer.lge.com/develop/tools/webos-tv-cli-dev-guide
- Services JavaScript webOS : https://webostv.developer.lge.com/develop/guides/js-service-usage
