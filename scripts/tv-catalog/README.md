# Catalogue de démonstration Popcorn

Un serveur Xtream fictif pour tester Popcorn dans l’émulateur Android Studio sur Mac. Il fournit 240 chaînes, 1 200 films, 360 séries, 7 212 épisodes et un guide TV calculé à l’heure de la requête. Les logos, affiches, fonds et la mire vidéo sont générés sur le Mac. Aucun abonnement ni fichier média préinstallé n’est nécessaire.

## Démarrer

Sur macOS, vérifie que Python 3.9 ou ultérieur et les outils en ligne de commande de Xcode sont disponibles.

```sh
python3 --version
xcrun --find swift
python3 scripts/tv-catalog/server.py
```

Le serveur écoute uniquement sur `127.0.0.1:38914`. Laisse le terminal ouvert jusqu’à la fin des essais. Swift prépare les illustrations et la mire dans des répertoires temporaires. La vidéo peut être encore en cours de génération lorsque le serveur affiche son adresse. Si la lecture échoue à ce moment-là, attends quelques secondes puis réessaie. Pour arrêter le serveur, appuie sur **Ctrl+C**.

Dans Popcorn, sur un émulateur Android Studio déjà démarré, indique `http://10.0.2.2:38914` comme URL du serveur. Saisis des valeurs fictives de ton choix dans les deux autres champs. N’utilise aucun compte réel.

L’adresse `10.0.2.2` permet à l’émulateur Android Studio de joindre la boucle locale du Mac. Depuis le Mac, tu peux vérifier l’API directement à l’adresse `http://127.0.0.1:38914/player_api.php?action=get_live_categories`.

Les identifiants sont fictifs et le serveur les accepte sans authentification. Les chaînes, films et épisodes lisent la même mire H.264 de cinq minutes, sans audio. Le direct utilise une playlist HLS finie et le guide est simulé. Le serveur vise les essais locaux dans l’émulateur.

## Vérifier

Depuis la racine du dépôt, lance les tests ci-dessous. Les tests HTTP utilisent des ports éphémères. Les tests d’illustrations exécutent Swift et vérifient les JPEG générés.

```sh
python3 -B -m unittest discover -s scripts/tv-catalog -v
```
