# Affiches sportives au démarrage

- [x] Récupérer les rencontres du jour filtrées sur les sept identifiants API-Football et le calendrier des séances Jolpica-F1. Appliquer la fenêtre des 20 minutes avec un test aux limites et traiter les annulations et reports.
- [x] Rapprocher chaque rencontre des données françaises par équipes, date et heure de départ. Vérifier les correspondances exactes avec le catalogue et la distinction entre CANAL+ et CANAL+ SPORT.
- [x] Afficher la rangée photo au-dessus des chaînes dans Live et brancher OK sur la lecture existante. Vérifier la navigation et l’absence de minuteur sur l’appareil.
- [x] Exécuter `POPCORN_FULL_CHECK=1 ./scripts/check.sh` puis tester sur Fire Stick avec une séance réelle et une horloge avancée pour la fenêtre d’essai. Réinstaller le build normal.
- [ ] Valider un vrai match sur le Fire Stick avec une clé API-Football et une diffusion française confirmée.
