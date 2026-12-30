# Accueil Android TV

Le focus initial est sur le direct. Gauche et droite changent de colonne. Haut rejoint le titre cliquable, puis la recherche, les paramètres et le profil. Bas au bord de chaque colonne ouvre les rangées correspondantes ou le guide TV. Retour ferme le sélecteur d’envie ou les rangées avant de lancer la première chaîne disponible.

- **À découvrir** propose une à quatre affiches issues de ses propres rangées. OK ouvre la fiche du film ou de la série. Maintenir OK permet de donner un avis. Les nouveaux profils démarrent avec les affiches. Les anciens conservent leur billet. Le choix se modifie dans **Paramètres → Mon univers → Ton accueil**.
- **Séance mystère** masque le titre et son affiche. OK le révèle, puis ouvre la fiche. Maintenir OK explique le choix et permet de donner un avis. « Mon envie » sélectionne un genre et « Autre idée » avance dans les suggestions.
- **Guide TV** privilégie la première épingle à la sortie de [Première séance](premiere-seance.md). Ensuite viennent la dernière chaîne regardée, les épingles et les chaînes du pays choisi. Les chaînes récentes et le catalogue complètent la sélection. Jusqu’à quatre stations distinctes apparaissent. La prévisualisation muette réutilise le lecteur du direct quand les aperçus sont activés. Le décor local reste disponible en cas d’échec.
- **Ciné & séries** alterne une à quatre affiches, selon les titres disponibles. Les rangées réunissent reprises, sélections et favoris du profil, avec un accès aux deux catalogues même à vide. Une rangée propose au plus huit choix avant « Tout voir ». Le retour de fiche préserve la sélection.

Le zoom des boutons, des logos de chaînes et des affiches de la dernière rangée garde leur bord inférieur aligné. Une affiche seule grandit moins pour laisser le titre visible.

## Cadrage des affiches

Une tuile horizontale conserve toute la jaquette à gauche et réserve la partie droite au titre et à une courte légende. Un visuel paysage remplit la tuile. Un dégradé latéral protège alors le texte. La grande case unique empile l’affiche et le titre. Dans le mode À deux, le badge reste du côté du texte.

Avec trois ou quatre affiches, **Galerie** réserve les petites cases de **Ciné & séries** et **À découvrir** aux images entières. À trois, la grande tuile du haut conserve son texte. Les flèches changent la sélection. Son titre et son type apparaissent sous les colonnes, avec le genre et l’année disponibles. « ↓ Explorer » reste visible, même pour les titres longs. En quittant les affiches pour le titre de la colonne, on retrouve le nom de la rangée.

![Galerie avec quatre affiches sur un catalogue fictif](readme/galerie.webp)

Les rangées, leurs aperçus et les grilles utilisent ce cadrage. Les images absentes ou illisibles ne suppriment aucun titre du catalogue. Sur la mosaïque, une jaquette en échec laisse sa place à une autre affiche disponible. Le billet mystère conserve son propre dévoilement. Les commandes et les positions de focus restent les mêmes.

## Titres de découverte

Le casting et les suggestions partagent une sélection de 80 films et 80 séries au maximum. Le choix de langue du profil est prioritaire, avec le français par défaut. Les premiers emplacements de chaque format favorisent cette langue et les avis positifs. Les autres langues et les titres sans indice restent accessibles. Ni le pays ni la rubrique ne garantissent une piste audio.

La lecture se fait en arrière-plan sur les index du compte actif. Pour chaque format, Popcorn examine jusqu’à 16 groupes de 8 positions, complète par des rubriques de la langue choisie et consulte aussi l’index de langue des films. Il répartit les places entre les rubriques à priorité égale. Le profil actif et la révision du catalogue déterminent les lectures. Un changement de focus ne relit pas la base. Si les index sont indisponibles, l’aperçu ordinaire reste utilisable.

Si l’apprentissage est actif, ouvrir une fiche enregistre la consultation immédiatement. Pour retrouver la même affiche avec **Retour**, les consultations récentes influencent le classement au prochain renouvellement de l’accueil, notamment en remontant des rangées. Un avis explicite ou un genre masqué s’applique sans attendre. Une image en échec ou un titre retiré du catalogue peut toujours entraîner un remplacement.

Les sélections sont partielles. Une langue rare sans signal de rubrique peut échapper aux groupes de positions. La sélection ne change ni l’ordre du catalogue complet ni celui de la recherche.

## À deux

Depuis **À découvrir**, descendre sur **À deux**, puis appuyer sur **OK**. Chacun choisit une envie. Une fois la seconde validée, le premier résultat prend le focus. **←** permet de refaire le choix. **Tout voir** conserve la sélection et son ordre.

- Si des films répondent aux deux envies, la rangée se limite à ces films et le premier porte le badge **Votre film**.
- Si les deux envies ont des résultats distincts, **Une idée chacun** alterne les propositions en commençant par la première envie. **Une envie sur deux** indique qu’une seule des deux a donné des résultats.
- Sans correspondance, la rangée reste accessible sans badge. Popcorn distingue l’absence d’indices et les titres correspondant à d’autres envies.
- S’il n’y a aucun film dans la sélection du profil, le même parcours propose des séries.

Popcorn utilise le genre du titre. S’il est absent, une rubrique précise comme « Films | Comédies » peut servir d’indice. Un nom de plateforme ou une rubrique trop large ne suffit pas. Le billet et les rangées par envie utilisent les mêmes indices. Deux rangées thématiques voisines présentent des premières affiches différentes quand le choix le permet.

## Rubriques du catalogue

Depuis la première carte d’une rangée de **Ciné & séries**, **←** ouvre toutes les catégories. **↑** et **↓** parcourent la liste. **←** rejoint les onglets Films et Séries. **OK** ou **→** ouvre une catégorie, **Retour** retrouve la carte. Dans une grille de catalogue, **Catégories** peut changer la rubrique sans changer de format.

Le nom d’origine reste visible sous la liste. Pour l’affichage, Popcorn harmonise les séparateurs et la casse, puis distingue les homonymes par langue ou numéro. La clé associe compte, format et identifiant opaque. Un changement de nom conserve le lien. Sans libellé, « Sans nom » reste sélectionnable. Sans identifiant exploitable, les titres restent dans le catalogue complet. Deux identifiants distincts restent deux entrées, même si les noms se ressemblent.

1. À la synchronisation ou lors d’un changement des préférences ou des avis, le calcul local présélectionne au plus 64 catégories. Une part revient aux noms sans thème reconnu, répartis sur le catalogue.
2. Pour chaque catégorie, trois titres au plus renseignent le classement. Le genre du titre prime. Si le genre est vide, le nom de rubrique peut aider. Les marqueurs de langue du titre priment sur ceux de la rubrique. Une majorité d’indices de la langue choisie est prioritaire. VOSTFR désigne des sous-titres et MULTI ne certifie aucune piste.
3. Le moteur compare la moyenne des scores des titres et varie les formats et les thèmes. Les rubriques de trois titres ou plus passent avant les plus courtes. Si le thème reste inconnu, la catégorie reste dans la liste. Un refus, un genre masqué ou la mention « Déjà vu » écarte le titre concerné de la sélection. Les autres titres éligibles de la rubrique restent proposés. Une sélection entièrement écartée disparaît des suggestions. Le catalogue complet reste intact.
4. Après les reprises, trois rubriques au plus reprennent chacune les cartes éligibles parmi les huit premières dans l’ordre du catalogue. Une quatrième peut remplacer la troisième à la prochaine visite. La sélection reste stable pendant la navigation. Si les informations manquent, les rangées générales restent disponibles pour chaque format sans rubrique retenue.

Un échantillon peut manquer un genre rare ou un titre intéressant. La sélection ne constitue pas un contrôle parental. « Tout voir » et la recherche par **↑ maintenu** couvrent la rubrique complète.

## Depuis « Tout voir »

La grille part des miniatures de « Tout voir ». Le déploiement dure 613 ms et le retour 467 ms à vitesse normale. La touche Retour et la remontée depuis les filtres retrouvent la carte d’origine. Une nouvelle pression pendant la transition inverse le mouvement depuis sa position courante. Le réglage système qui désactive les animations est respecté.

Les sélections éditoriales et les reprises conservent leurs identifiants, leur ordre et leurs types. Les deux catalogues complets restent paginés. Consulter [la découverte et les durées](home-motion.md), [les filtres](catalogue-filters.md) et [les fiches](cinema-navigation.md).

## Données et limites

Le billet et la mosaïque lisent les aperçus Room de 80 films et 80 séries au maximum, sans modifier les filtres des catalogues. Les favoris sont lus séparément. Les suggestions locales dépendent des genres du fournisseur. Les durées et heures de fin ne sont pas déduites d’une fiche incomplète. Les chaînes récentes supplémentaires disparaissent au changement de session. Les rubriques utilisent les index locaux de la [base média v6](architecture.md#persistence), sans requête réseau de classement.

Quand les affiches sont actives, la sélection alterne les rangées et leurs titres à chaque retour. Elle privilégie les contenus absents de « Ciné & séries ». Si toutes les affiches disponibles sont déjà à droite, une seule est déplacée à gauche pour éviter un doublon. Sans affiche utilisable, une entrée illustrée ouvre les rangées. La sélection examine au plus 16 adresses distinctes dans les aperçus de gauche pour limiter les essais en cas de panne. Un titre écarté de l’accueil reste accessible dans les catalogues.

## Validation

```bash
./gradlew :app:testDebugUnitTest --tests 'com.popcorn.live.ui.home.*' --max-workers=2
POPCORN_FULL_CHECK=1 ./scripts/check.sh
```

Vérifier aussi le dernier élément de chaque liste, la recherche d’un titre au-delà de la huitième carte et le retour depuis une grille ou une fiche. Comparer les premiers titres de la grille à ceux de la rangée.

Sur Android TV, vérifier le chargement à froid, le billet et les deux envies, les retours de fiche et de recherche, le guide, puis le passage au direct avec et sans aperçu. Confirmer l’arrêt du son en quittant la lecture et l’isolation des reprises après changement de profil. Répéter sans programme, sans affiche et sans historique.
