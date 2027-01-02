<p align="center">
  <img src="docs/readme/popcorn.jpg" width="100%" alt="Popcorn — On regarde quoi ce soir ? TV en direct, films et séries">
</p>

<p align="center">
  <strong>Ton lecteur IPTV pour Android TV, Fire TV et LG webOS</strong><br>
  Retrouve le catalogue de ton compte Xtream. Popcorn ne fournit ni abonnement ni contenu.
</p>

<p align="center">
  <a href="https://github.com/fbaudry/popcorn/releases/latest/download/Popcorn.apk"><img src="docs/readme/telecharger.png" width="276" alt="Télécharger Popcorn pour Android TV et Fire TV (APK)"></a>
</p>

<p align="center">
  Code Downloader <strong>5799750</strong> · <a href="#installation">Installation</a>
</p>

## En direct ou à la demande

Sur la grille TV, repère en un coup d’œil les programmes en cours et à venir. Envie d’un film ? Parcours les affiches ou tape les premières lettres du titre. Appuie sur **OK** pour ouvrir la fiche ou choisir ta version.

<p align="center">
  <img src="docs/readme/tv.webp" width="49%" alt="TV en direct avec les chaînes par catégorie, le programme en cours et celui à suivre">
  <img src="docs/readme/films.webp" width="49%" alt="Catalogue de films avec le résumé du film sélectionné et les affiches des nouveautés">
</p>

## Chacun à son rythme

Même série, deux épisodes d’écart ? Dans **À reprendre**, tu retrouves ton épisode là où tu l’as laissé. Crée jusqu’à **six profils** sur la même TV. Chacun garde ses favoris et sa progression.

<p align="center">
  <img src="docs/readme/series.webp" width="49%" alt="Séries à reprendre avec le numéro de l’épisode et le temps restant">
  <img src="docs/readme/profils.webp" width="49%" alt="Écran Qui regarde ? avec les profils Lune et Soleil et la commande Ajouter">
</p>

*Les écrans sont des exemples. Ton abonnement détermine les chaînes et les titres disponibles.*

## Installation

- **Fire TV Stick** · Ouvre **Downloader by AFTVnews**, saisis [**5799750**](https://go.aftvnews.com/5799750+) et valide avec **Go**. Choisis **Installer**, puis **Ouvrir**.
- **Android TV** · [Télécharge Popcorn.apk](https://github.com/fbaudry/popcorn/releases/latest/download/Popcorn.apk) sur ta TV, ouvre le fichier et confirme l’installation.
- **TV LG sous webOS** · [Télécharge Popcorn pour LG (IPK 0.3.5)](https://github.com/fbaudry/popcorn/releases/download/webos-v0.3.5/Popcorn.ipk) et suis le [guide d’installation en mode développeur](docs/deployment/lg-webos.md). Retrouve le direct, les films et les séries sur ta TV.

Sur Android TV et Fire TV, ouvre Popcorn et saisis l’URL du serveur, l’identifiant et le mot de passe de ton compte Xtream. Sélectionne **Se connecter**, puis crée ton profil pendant que Popcorn prépare le catalogue.

<details>
<summary>Installer Downloader sur Fire TV Stick</summary>

Sur une clé sous Fire OS 6 ou supérieur, installe **Downloader by AFTVnews** depuis la boutique. Si Fire TV bloque l’installation de Popcorn, ouvre **Paramètres → Ma Fire TV → Options pour les développeurs → Installer des applications inconnues** et autorise Downloader le temps de l’installation.

Si le menu des développeurs est masqué, va dans **Ma Fire TV → À propos**, sélectionne le nom de ta clé, appuie sept fois sur le bouton central, puis une fois sur **Retour**. L’APK Android est incompatible avec Vega OS.

</details>

<details>
<summary>Android TV et Fire TV · Gérer les profils, changer de compte ou mettre Popcorn à jour</summary>

- Dans **Paramètres → Gérer les profils**, ajoute un profil ou modifie son prénom et son décor.
- Pour changer de compte, choisis **Se déconnecter**. Tes profils, tes favoris et tes reprises restent sur cette TV pour le compte d’origine.
- Dans **Paramètres → Mise à jour**, sélectionne **Vérifier maintenant**. Si la mise à jour bloque, installe le [dernier APK](https://github.com/fbaudry/popcorn/releases/latest/download/Popcorn.apk) par-dessus la version actuelle sans désinstaller Popcorn.

</details>

<details>
<summary>English · Quick start</summary>

Popcorn is an IPTV player for Android TV, Fire TV and LG webOS. Browse live channels, movies and series with your remote. Up to six profiles keep separate favorites and playback progress on the same TV.

[Download the webOS IPK](https://github.com/fbaudry/popcorn/releases/download/webos-v0.3.5/Popcorn.ipk) for LG TVs in Developer Mode.

[Download the latest APK](https://github.com/fbaudry/popcorn/releases/latest/download/Popcorn.apk) or enter **5799750** in Downloader on Fire TV. Install Popcorn, enter your Xtream server URL, username and password, then create a profile. You need your own Xtream account. Popcorn includes no subscription or media.

</details>

## Contribuer

Une idée ou un bug à signaler ? [Propose un sujet](https://github.com/fbaudry/popcorn/issues/new/choose). Pour participer au développement, consulte les sujets [À prendre](https://github.com/fbaudry/popcorn/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22help%20wanted%22%20no%3Aassignee) et le [guide de contribution](CONTRIBUTING.md).

## Développement

Cette page présente la [dernière version publiée](https://github.com/fbaudry/popcorn/releases/latest). Pour chaque nouvelle release, le code doit d’abord être poussé sur `main`. Le tag identifie le commit utilisé pour compiler l’application. Jusqu’à la 0.1.15 incluse, le tag et l’APK peuvent correspondre à des versions différentes.

<details>
<summary>Compiler, installer et tester l’application</summary>

Le client Android utilise Kotlin, Jetpack Compose, Media3 et Room. Avec un JDK 17 et le SDK Android, lance les commandes suivantes à la racine du dépôt.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./scripts/check.sh
```

L’APK de développement se trouve dans `app/build/outputs/apk/debug/app-debug.apk`. Le [guide Fire TV avec ADB](docs/deployment/firestick.md) détaille son installation. Les identifiants se saisissent dans l’application. Le build ne lit aucun fichier `.env`.

Popcorn est aussi une expérience de développement entièrement assisté par IA. Consulte le [guide des agents](AGENTS.md), l’[architecture](docs/architecture.md), le [guide de développement](docs/development.md) et les [règles de design](DESIGN.md).

Les ressources de `main` regroupent le [logo](app/src/main/res/drawable-nodpi/popcorn_brand.png), la [tuile carrée Fire TV](app/src/main/res/drawable-nodpi/popcorn_launcher_tile.png), la [bannière TV](app/src/main/res/drawable-nodpi/tv_banner.png) et l’[icône de l’application](app/src/main/res/mipmap-xxxhdpi/ic_launcher.png).

</details>

Aucune licence n’a encore été choisie.
