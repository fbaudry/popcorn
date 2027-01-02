# Installer Popcorn sur une TV LG webOS

[Télécharger Popcorn 0.3.5 pour LG (IPK)](https://github.com/fbaudry/popcorn/releases/download/webos-v0.3.5/Popcorn.ipk)

Télécharge le fichier sur ton ordinateur. Configure le mode développeur en suivant les étapes 1 à 3, puis passe à l’étape 5. L’étape 4 sert uniquement à reconstruire le paquet depuis les sources.

La version webOS `0.3.5` conserve la connexion Xtream et l’accès au catalogue historique. Dans **Paramètres → Changer de compte**, la TV vérifie le nouvel abonnement avant de remplacer la connexion. Chaque compte retrouve ses profils, ses listes et ses reprises sur cette TV. La LG utilise son lecteur natif pour les chaînes HLS, les films et les épisodes. Les formats pris en charge dépendent du téléviseur.

Le profil local Maison est actif par défaut. Dans les paramètres, on peut créer un profil, choisir la reprise automatique, retrouver Ma liste et actualiser le catalogue. Chaque profil garde ses propres favoris, derniers visionnages et positions de lecture. Aucune donnée de profil ne transite entre appareils.

Le service local de Popcorn conserve une copie compressée de chaque rubrique par compte. L’application sait encore relire les anciens catalogues du navigateur. Si l’enregistrement échoue, la rubrique chargée reste disponible pour la session. Le message dans **Paramètres** indique si le cache a été mis à jour.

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

Vérifie que la cible enregistrée correspond toujours au téléviseur voulu. Une ancienne adresse IP peut avoir été réattribuée. Si l’adresse a changé, identifie la TV avant d’actualiser la cible et répète le contrôle en lecture seule.

## 4. Valider Et Créer L'IPK

Depuis la racine du dépôt :

```bash
cd webos
npm test
npm run check
npm run package
```

Les tests valident les URLs Xtream, la normalisation des données, le stockage, la navigation télécommande, les écrans et le contrat du service. Le contrôle de projet vérifie les fichiers requis, la syntaxe JavaScript, l’ordre des modules, les commandes du service et la cohérence des versions.

Le script de packaging exécute de nouveau `npm run check`, puis construit une copie temporaire minimale de l'application avec `appinfo.json`, `package.json`, `index.html`, `css/`, `js/` et les assets publics. Il exclut explicitement `assets/generated`, `tests` et `scripts`, puis demande à `ares-package` d'empaqueter cette copie avec le service provenant de `services/xtream`.

Il crée `webos/com.popcorn.live.webos_0.3.5_all.ipk`. Les IPK sont des artefacts locaux ignorés par Git.

## 5. Installer en conservant les données

Depuis le dossier contenant le fichier téléchargé, vérifie l’identité de la LG puis installe Popcorn. Si tu as compilé le paquet, utilise son nom complet à la place de `Popcorn.ipk`.

```bash
ares-device --system-info --device lg-tv
ares-install --device lg-tv --list
ares-install --device lg-tv ./Popcorn.ipk
ares-launch --device lg-tv com.popcorn.live.webos
ares-launch --device lg-tv --running
```

La désinstallation efface les données locales. Pour une mise à jour, conserve la configuration et les caches. Sur une première installation, saisis l’adresse du serveur Xtream et les identifiants directement sur la TV.

## 6. Test Manuel Sur La TV

Valide ces points avec la télécommande LG et le pointeur Magic Remote :

1. Les champs de configuration et le clavier virtuel LG restent utilisables.
2. Des valeurs invalides produisent une erreur en français sans afficher d'identifiants.
3. Une connexion valide ouvre l’accueil. À la relance, le profil actif est conservé et la première action de l’accueil est ciblée.
4. Dans TV, les catégories et la grille restent accessibles. Sur une chaîne avec guide, vérifier le programme en cours et le suivant après stabilisation du focus.
5. Depuis une catégorie, Droite place le focus sur la première chaîne affichée.
6. Depuis une catégorie vide, Droite conserve le focus sur cette catégorie. Si
   le fournisseur ne propose aucune catégorie vide, marque ce contrôle physique
   comme non applicable et vérifie le test automatisé
   `category Right is consumed and stays put when the channel grid is empty`.
7. Depuis une chaîne de la première colonne, Gauche rejoint la catégorie
   sélectionnée.
8. Depuis une chaîne d'une autre colonne, Gauche rejoint la chaîne voisine sur
   la même ligne.
9. Depuis la première ligne, Haut rejoint la barre de navigation. Bas retrouve la chaîne.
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
26. Une relance conserve la configuration et affiche le catalogue en cache. Seules les rubriques périmées ou absentes se rechargent automatiquement. Dans les paramètres, vérifier aussi l’actualisation manuelle des trois rubriques.
27. Sélectionner une catégorie puis `Afficher plus`. Ouvrir une chaîne de la page suivante, vérifier le son et l’image, l’ajouter aux favoris et revenir à la même carte. Vérifier aussi la rubrique Favoris.
28. Rechercher un film, choisir une version sur sa fiche et lancer la lecture. Vérifier pause, avance de dix secondes et reprise. Retour rejoint la fiche puis le résultat d’origine.
29. Rechercher une série, changer de saison, choisir un épisode et répéter le parcours. Vérifier les épisodes spéciaux, la vignette de repli et le retour sur l’épisode choisi.
30. Vérifier après relance la reprise, Ma liste et l’historique dans deux profils différents. Refaire une ouverture hors ligne en conservant le dernier catalogue.
31. Pour chaque format essayé, noter séparément image, son, déplacement et reprise. Un format illisible doit laisser Retour accessible. Ne consigner aucune adresse de lecture.
32. Dans les paramètres, ouvrir **Changer de compte** puis revenir sans valider. Vérifier que la session est intacte. Sur deux comptes de recette autorisés, vérifier que le changement isole profils, historique et favoris.
33. Quand le catalogue le permet, vérifier la priorité des chaînes françaises, le changement de qualité dans **Sources** et le retour à la même carte. Vérifier les favoris créés avant le regroupement.
34. Rechercher rapidement un titre au clavier de l’application, puis inverser ses mots. Contrôler les résultats, le chargement des affiches et le focus au retour de la fiche.
35. Sur une installation avec un grand catalogue, vérifier que deux actualisations successives aboutissent et que les trois rubriques se rouvrent après relance. En cas de quota dépassé, vérifier que le dernier cache lisible reste accessible.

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
