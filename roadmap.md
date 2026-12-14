# CatapulTV — Roadmap

Toutes les idées pour l'application, même lointaines. Une idée validée passe dans `docs/PROGRESS.md` sous forme d'étape.

## Accueil : modèle « accueil Plex » (validé le 2026-12-13)
Référence visuelle : l'accueil de l'appli Plex sur la télé (photo envoyée par l'utilisateur).

- **Fond plein écran** = image de l'élément sélectionné (image « art » Plex, miniature YouTube), dégradé sombre en bas et à gauche, fondu à chaque changement.
- **Vitrine** en haut à gauche : logo du titre (« clearLogo » Plex, sinon texte), puis année · durée · genres · classification, 2 lignes de résumé, acteurs. Pour YouTube : titre, chaîne, date, début de description.
- **Rangées** en dessous, qu'on descend à volonté. **Une rangée = une source**, titrée (ex. « Vidéos YouTube », « Films ajoutés · Plex »).
  - Chaque rangée **commence par le logo de l'appli** (OK dessus ouvre l'appli).
  - Gauche/droite fait défiler les éléments (environ 6-7 visibles). Élément sélectionné agrandi + contour clair. Coche « déjà vu » quand la source le dit.
  - Chaque déplacement charge les détails de l'élément et change le fond.
  - Défilement sans fin, par pages : 10 éléments chargés au départ ; quand on arrive à ~5 du dernier chargé, on charge les 10 suivants en avance, et ainsi de suite. Pas de rebouclage.
  - La rangée sélectionnée reste toujours calée en haut de la zone des rangées.
  - Les rangées tronquées (bas de l'écran, bords) s'effacent en dégradé, pas de coupure nette.
- **OK sur un élément** : ouvre sa fiche dans l'appli (film Plex) ou la vidéo dans YouTube.

## Rangées paramétrables (Réglages > Rangées de l'accueil)
Ajouter, retirer, réordonner. Pour chaque rangée : l'appli, puis la source.
- **Plex** : films, séries, « en cours », bibliothèques partagées par un ami (via le compte Plex). Faisable.
- **YouTube** : abonnements, tendances au Canada, vidéos aimées, playlists (connexion Google, lecture seule). Recommandations, historique et « À regarder plus tard » : plus fournis par YouTube aux applis externes.
- **Netflix / Prime Video** : pas d'API publique. Pour l'instant, simples tuiles logo dans la rangée « Applis ». À vérifier plus tard : lire leurs suggestions via Google TV (non garanti).
- **Rangée « Applis »** (validée) : une rangée de tuiles d'applications, choisies et ordonnées dans Réglages > Applis de l'accueil, **toujours la première rangée** (changé le 2026-12-14).

## Comptes (validé)
- L'utilisateur accepte de connecter son compte Plex et son compte Google. Les jetons restent uniquement sur la télé.

## Barre du haut (validée)
Fine, semi-transparente, s'estompe quand on descend dans les rangées.
`[météo du jour Kingston | 5 jours : icône + max/min]  ……  [réseau] [réglages]  [heure · date]`
OK sur [réglages] ouvre les Réglages de CatapulTV (applis, rangées, réglages de la télé).

## Style (issu de UI UX Pro Max + règles Google TV)
- Sombre, cinématographique : les images donnent la couleur, interface neutre + une couleur d'accent pour la sélection.
- Police Inter. Titres ~32, texte 20 minimum (lisible à 3 m). Beaucoup d'espace.
- Icônes dessinées (pas d'emoji). Transitions 200-300 ms.
- Sélection toujours très visible (agrandissement + contour). Marge de sécurité ~5 % sur les bords.

## Système
- Touche **Home** ramène CatapulTV (service d'accessibilité, comme LTvLauncher).
- JAMAIS désactiver le paquet d'accueil Google TV : ça a planté la télé.

## Abandonné
- Écran de veille Google Photos (2026-12-14) : l'API ne lit plus les albums librement depuis mars 2025.
- Grille fixe 6×4 avec gros logos Plex/YouTube (remplacée par le modèle « accueil Plex »).
