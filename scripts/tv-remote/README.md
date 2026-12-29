# Vue et télécommande Android TV

Affichez l’écran d’un émulateur Android TV dans le navigateur et pilotez-le au clavier. Le script se connecte à un émulateur déjà lancé. Python et les outils du SDK Android suffisent pour utiliser la vue.

1. Lancez votre AVD Android TV dans Android Studio et attendez son démarrage.
2. Avec les Android SDK Platform-Tools, exécutez `adb devices` pour relever son identifiant `emulator-…`. Vous pouvez vérifier le nom exact avec `adb -s emulator-5554 emu avd name`, en adaptant l’identifiant.
3. Depuis la racine du dépôt, lancez la vue avec Python 3.9 ou ultérieur. Remplacez les valeurs par l’identifiant et le nom de votre AVD.

   ```sh
   python3 scripts/tv-remote/remote.py --serial emulator-5554 --avd Android_TV
   ```

4. Ouvrez [la vue locale](http://127.0.0.1:38915/) dans un navigateur récent et gardez l’onglet actif.

Le script cherche ADB dans le `PATH`, puis dans `platform-tools` sous `ANDROID_HOME` ou `ANDROID_SDK_ROOT`. Si le port 38915 est occupé, fermez d’abord le service qui l’utilise. Pour fermer la vue, utilisez `Ctrl+C` dans le terminal. L’émulateur reste ouvert.

| Touches | Action |
| --- | --- |
| Flèches | Naviguer avec le pavé directionnel |
| Entrée | Valider |
| Retour arrière ou Échap | Revenir en arrière |
| Espace | Lecture ou pause |

Sélectionnez **Plein écran** pour agrandir la vue. Dans ce mode, Échap reste réservé à la sortie du plein écran. Utilisez Retour arrière pour envoyer la commande Retour à l’émulateur.

Les tests utilisent une réponse ADB simulée et ne nécessitent ni appareil ni port local.

```sh
python3 -B -m unittest discover -s scripts/tv-remote -p 'test_*.py'
```
