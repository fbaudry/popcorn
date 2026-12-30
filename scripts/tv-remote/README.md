# Vue et télécommande Android TV

Affichez l’écran d’un émulateur Android TV dans le navigateur et pilotez-le au clavier. Le script se connecte à un émulateur déjà lancé. Python et les outils du SDK Android suffisent pour utiliser la vue.

1. Lancez votre AVD Android TV dans Android Studio et attendez son démarrage.
2. Avec les Android SDK Platform-Tools, exécutez `adb devices` pour relever son identifiant `emulator-…`. Vous pouvez vérifier le nom exact avec `adb -s emulator-5554 emu avd name`, en adaptant l’identifiant.
3. Depuis la racine du dépôt, lancez la vue avec Python 3.9 ou ultérieur. Remplacez les valeurs par l’identifiant et le nom de votre AVD.

   ```sh
   python3 scripts/tv-remote/remote.py --serial emulator-5554 --avd Android_TV
   ```

4. Ouvrez [la vue locale](http://127.0.0.1:38915/) dans un navigateur récent. Cliquez sur l’écran pour reprendre la main au clavier.

Le script cherche ADB dans le `PATH`, puis dans `platform-tools` sous `ANDROID_HOME` ou `ANDROID_SDK_ROOT`. Si le port 38915 est occupé, ajoutez `--port 38917` à la commande et ouvrez [la vue sur ce port](http://127.0.0.1:38917/). Le serveur écoute uniquement sur `127.0.0.1`. Une seule capture est active à la fois. Fermez l’onglet pour libérer la capture et utilisez `Ctrl+C` dans le terminal pour arrêter le serveur. L’émulateur reste ouvert.

## Fluidité et diagnostic

Quand le navigateur décode le H.264 avec WebCodecs, la vue utilise directement le flux vidéo de `screenrecord` à 5 Mbit/s. Elle renouvelle la capture toutes les trois minutes au plus, avec une courte interruption possible. Elle relance le flux si le décodage se bloque ou prend trop de retard. Si la vidéo est indisponible, la vue passe aux captures PNG et réessaie la vidéo après 15 secondes si WebCodecs existe. Le clavier fonctionne dans les deux modes.

L’en-tête indique les images reçues et décodées par seconde. Faites défiler une rangée pour mesurer la fluidité. Un écran immobile peut produire peu d’images. La page [de diagnostic local](http://127.0.0.1:38915/stats) donne le dernier échantillon transmis par le navigateur. Adaptez aussi son port si nécessaire.

- `mode` indique `h264`, `png` ou `waiting` pendant la connexion.
- `received_fps` compte les images complètes reçues et `decoded_fps` celles dessinées sur le canevas.
- `age_seconds` mesure le temps depuis le dernier relevé. La valeur est `null` avant le premier envoi. Un relevé ancien peut signaler un onglet inactif ou fermé.

Le serveur conserve uniquement le dernier relevé en mémoire. Aucun fichier vidéo ni historique des touches n’est enregistré.

## Télécommande

| Touches | Action |
| --- | --- |
| Flèches | Naviguer avec le pavé directionnel |
| Entrée | Valider |
| Retour arrière ou Échap | Revenir en arrière |
| Espace | Lecture ou pause |

Sélectionnez **Plein écran** pour agrandir la vue. Dans ce mode, Échap reste réservé à la sortie du plein écran. Utilisez Retour arrière pour envoyer la commande Retour à l’émulateur.

## Tests

Les tests simulent ADB et le décodeur vidéo, sans appareil ni port local. Node.js 22 ou ultérieur sert uniquement aux tests JavaScript.

```sh
python3 -B -m unittest discover -s scripts/tv-remote -p 'test_*.py'
node --test scripts/tv-remote/test_player.mjs
```
