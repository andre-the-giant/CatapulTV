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

## Premier lancement : accueil guidé (demandé le 2026-12-14)
La toute première fois qu'on ouvre CatapulTV sur la télé, une suite d'écrans, un par étape :
1. **Réglages Android** : activer un par un tout ce dont l'appli a besoin (autorisations, notifications, service d'accessibilité pour la touche Home…), chaque écran expliquant pourquoi.
2. **Vie privée** : petit rappel que l'appli respecte la vie privée, ne traque absolument rien, est fournie gratuitement et sans aucune garantie, sans publicité.
3. **Ville de la météo** : on écrit sa ville, puis on confirme. L'écran de confirmation charge la météo de cette ville, ou prévient si la ville est introuvable. Ville confirmée : la météo s'affichera dans la barre du haut ; sinon, rien (voir « Météo »).
4. **Applis de l'accueil** : choisir les applications de la rangée « Applis ».
5. **Plex** : jumeler son compte Plex, puis choisir les rangées Plex à afficher.
6. **Google / YouTube** : jumeler son compte Google, puis choisir les rangées YouTube à afficher.
7. **Fin** : petit message sympathique rappelant que l'appli est faite par Your Web Squad, petit studio de développement de Kingston, Ontario, Canada, avec un petit logo et un lien vers Your Web Squad (sur une télé, prévoir un code QR à scanner avec le téléphone, en plus ou à la place du lien).

Les étapes Plex et Google / YouTube ont un bouton **Passer** ; on peut les faire plus tard dans Réglages.

Une fois ces étapes faites, CatapulTV ouvre directement la page d'accueil à chaque lancement.

## Rangées paramétrables (Réglages > Rangées de l'accueil)
Ajouter, retirer, réordonner. Pour chaque rangée : l'appli, puis la source.
- **Plex** : films, séries, « en cours », bibliothèques partagées par un ami (via le compte Plex). Faisable.
- **YouTube** : abonnements, tendances au Canada, vidéos aimées, playlists (connexion Google, lecture seule). Recommandations, historique et « À regarder plus tard » : plus fournis par YouTube aux applis externes.
- **Netflix / Prime Video** : pas d'API publique. Pour l'instant, simples tuiles logo dans la rangée « Applis ». À vérifier plus tard : lire leurs suggestions via Google TV (non garanti).
- **Rangée « Applis »** (validée) : une rangée de tuiles d'applications, choisies et ordonnées dans Réglages > Applis de l'accueil, **toujours la première rangée** (changé le 2026-12-14), juste sous les highlights quand il y en a.

## Highlights (demandé le 2026-12-14, fait le même jour, voir docs/PROGRESS.md étape 13)
Une rangée à part, **tout en haut de l'accueil, au-dessus des applis** : les nouveautés des rangées préférées, en diaporama.
- **Étoile** : dans Réglages > Rangées de l'accueil, chaque rangée choisie (Plex ou YouTube) a une étoile. Seules les rangées étoilées alimentent les highlights ; sans étoile, pas de rangée Highlights.
- **10 éléments au total** : le plus récent de chaque rangée étoilée, puis le deuxième de chacune, etc., sans doublon.
- **Un élément à la fois** : affiche, titre, description et bouton « Regarder », toujours sélectionné.
- Passe au suivant tout seul, avec la même transition que gauche/droite dans une rangée. ◀ ▶ pour changer soi-même.
- ▼ mène à la première appli de la rangée « Applis ».

## Comptes (validé)
- L'utilisateur accepte de connecter son compte Plex et son compte Google. Les jetons restent uniquement sur la télé.

## Barre du haut (validée)
Fine, semi-transparente, s'estompe quand on descend dans les rangées.
`[météo du jour Kingston | 5 jours : icône + max/min]  ……  [réseau] [réglages]  [heure · date]`
OK sur [réglages] ouvre les Réglages de CatapulTV (applis, rangées, réglages de la télé).

## Météo (demandé le 2026-12-14)
- **Sans ville, pas de météo** : si aucune ville n'est choisie dans Réglages, la barre du haut n'affiche pas la météo. À vérifier/corriger : aujourd'hui la ville par défaut est Kingston (`Cities.kt`), donc la météo s'affiche même sans choix.
- **Alertes météo** (averse de neige, tempête, etc., fournies par Environnement Canada) : quand il y en a une, un petit point rouge ou un point d'exclamation près de la météo dans la barre du haut.
- **Page Météo** : on peut remonter dans la barre du haut et sélectionner la météo ; OK ouvre une page Météo détaillée sur les 5 jours, jour par jour, avec les alertes en détail.

## Style (issu de UI UX Pro Max + règles Google TV)
- Sombre, cinématographique : les images donnent la couleur, interface neutre + une couleur d'accent pour la sélection.
- Police Inter. Titres ~32, texte 20 minimum (lisible à 3 m). Beaucoup d'espace.
- Icônes dessinées (pas d'emoji). Transitions 200-300 ms.
- Sélection toujours très visible (agrandissement + contour). Marge de sécurité ~5 % sur les bords.

## Système
- Touche **Home** ramène CatapulTV (service d'accessibilité, comme LTvLauncher).
- JAMAIS désactiver le paquet d'accueil Google TV : ça a planté la télé.

## Touche Home et démarrage (fait le 2026-12-14, voir docs/PROGRESS.md)
Vraie touche Home interceptée par notre service (appui court : CatapulTV ; appui long : panneau rapide de Google TV), CatapulTV ouvert au démarrage de la télé, réglage « Ouvrir au démarrage ».

## Sauvegarde et plusieurs télés, par Google Drive (codé le 2026-12-14, voir docs/PROGRESS.md étape 12)
- **Sauvegarde** : les réglages de chaque télé (rangées, applis, ville) sont gardés dans le Google Drive de l'utilisateur, automatiquement.
- **Réinstallation** : l'accueil guidé cherche une installation antérieure et propose de reprendre les réglages d'une télé, de synchroniser toutes les télés, ou de repartir de zéro.
- **Synchro au choix, réglage par réglage** : « Partagé » ou « Propre à cette télé ».
- Dossier « CatapulTV » **visible** (le dossier caché prévu au départ est refusé par Google sur télé). L'appli ne voit que ses propres fichiers. Les connexions Plex et Google ne sont jamais sauvegardées.
- Pas de serveur YWS. Écarté : copie par le Wi-Fi de la maison.

## Éditeur : passer sous Your Web Squad (décidé le 2026-12-14, en cours : voir docs/PROGRESS.md)
Aujourd'hui tout est au nom du compte Google perso du développeur (projet Google Cloud, écran de consentement YouTube). Idée : publier CatapulTV sous Your Web Squad et l'ajouter au portfolio des applis que YWS sait développer.
À changer si on le fait (le plus tôt possible, ça coûte plus cher après une publication) :
- **Projet Google Cloud** : ajouter le compte YWS comme propriétaire (ou recréer le projet sous YWS), e-mail d'assistance YWS sur l'écran de consentement, nouveaux identifiants dans `local.properties`.
- **Page d'accueil + politique de confidentialité sur le domaine YWS** (pas sur GitHub) : c'est exigé pour faire vérifier l'appli par Google et retirer l'avertissement « Google n'a pas validé cette application » à la connexion YouTube.
- **Identifiant de l'appli** : `com.catapultv` → `com.yourwebsquad.catapultv` (fait le 2026-12-14). Sur la télé, c'est une nouvelle appli : réglages et connexions à refaire.
- **Signature** : une vraie clé de publication YWS au lieu de la clé debug.
- Nom « Your Web Squad » dans l'accueil guidé et les Réglages (le logo `yws_logo` est déjà là).
- Si on vise le Play Store : compte développeur YWS, et vérifier les règles Google sur le service d'accessibilité (touche Home) et sur les lanceurs, qui risquent de bloquer la publication.

## Abandonné
- Suggestions Netflix / Prime Video (2026-12-14) : rien d'exposé par Google TV aux autres applis.
- Écran de veille Google Photos (2026-12-14) : l'API ne lit plus les albums librement depuis mars 2025.
- Grille fixe 6×4 avec gros logos Plex/YouTube (remplacée par le modèle « accueil Plex »).
