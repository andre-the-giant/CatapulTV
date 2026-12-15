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
- **Rangée « Applis »** (validée) : une rangée de tuiles d'applications, choisies et ordonnées dans Réglages > Applis de l'accueil, **toujours la première rangée** (changé le 2026-12-14).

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

## Touche Home et démarrage, façon Button Mapper (idée du 2026-12-14, pas encore validée)
Button Mapper passe lui aussi par un service d'accessibilité : tout se fait dans notre `HomeButtonService`, sans autre autorisation.
- **Intercepter la vraie touche Home** (fini le court passage par l'accueil Google TV) : dans `home_button_service.xml`, `canRequestFilterKeyEvents="true"` + drapeau `flagRequestFilterKeyEvents` ; dans le service, `onKeyEvent` sur KEYCODE_HOME : lancer CatapulTV et bloquer la touche. Garder la méthode actuelle (accueil Google TV au premier plan → relancer CatapulTV) en secours.
  - Risque : Button Mapper ne gère pas Home sur cette télé (seulement le volume), LTvLauncher y arrivait. Tester **à la télécommande** : les touches envoyées par adb ne passent pas par ce filtre.
  - L'appui long sur Home ouvre le panneau rapide de Google TV : ne réagir qu'à l'appui court pour le garder.
- **Ouvrir CatapulTV quand la télé s'allume** : Android 14 interdit d'ouvrir une appli depuis l'arrière-plan (un simple récepteur BOOT_COMPLETED ne suffit pas), sauf depuis un service d'accessibilité actif. Le service est relancé au démarrage : ouvrir CatapulTV dans `onServiceConnected`. Normalement, la méthode actuelle devrait déjà le faire à l'affichage de l'accueil Google TV ; si ce n'est pas le cas, le service est sans doute prêt trop tard.
- Réglage « Ouvrir CatapulTV au démarrage » (oui/non) dans Réglages.
- Environ 30 lignes. À tester après la réinstallation sous `com.yourwebsquad.catapultv` : télécommande, puis télé éteinte et rallumée.

## Plusieurs télés : réglages partagés par Google Drive (décidé le 2026-12-14)
Quelqu'un qui installe CatapulTV sur plusieurs télés doit pouvoir retrouver ses réglages sans tout refaire.
- **Ce qui passe d'une télé à l'autre** : rangées de l'accueil (ordre, sources), applis choisies, ville de la météo. Une appli choisie mais absente sur l'autre télé est gardée en réserve, sans tuile vide.
- **Ce qui ne passe pas** : les connexions Plex et YouTube (les jetons restent sur la télé, voir « Comptes »). On reconnecte chaque compte par code sur chaque télé.
- **Copie ou synchro, au choix, réglage par réglage** (décidé le 2026-12-14 : on veut pouvoir garder de petites différences d'une télé à l'autre). Dans Réglages > Mes autres télés, pour chaque groupe (rangées, applis, ville) : « Partagé avec mes autres télés » ou « Propre à cette télé ». Exemple : mêmes rangées partout, mais applis différentes dans la chambre.
  - Un groupe partagé suit les changements faits sur n'importe quelle télé ; un groupe propre ne bouge jamais tout seul.
  - Repasser un groupe en « Partagé » demande quelle version garder : celle de cette télé ou celle des autres.
- **Par un fichier dans le Google Drive de l'utilisateur** (choisi le 2026-12-14). Dossier caché réservé à l'appli (portée `drive.appdata`) : seule CatapulTV le lit, il n'apparaît pas dans les fichiers de l'utilisateur, il ne compte quasiment pas dans son espace, et il se supprime dans Drive > Paramètres > Gérer les applications. Pas de serveur YWS, et ça marche entre deux maisons.
  - Même connexion Google que YouTube, avec une autorisation de plus. `drive.appdata` est autorisée pour la connexion par code sur télé et classée « non sensible » par Google : rien de plus à faire vérifier que pour YouTube. Qui est déjà connecté devra réaccepter une fois.
  - La synchro demande un compte Google ; sans compte, chaque télé garde ses réglages pour elle. Chaque compte a son propre fichier (deux personnes, deux jeux de réglages).
  - Le fichier contient les groupes partagés, chacun avec sa date de modification ; la version la plus récente gagne. La télé écrit le fichier à chaque changement et le relit au démarrage, au retour sur l'accueil et toutes les quelques minutes (Drive ne prévient pas la télé tout seul).
  - Accueil guidé : si le compte Google a déjà des réglages, proposer « Reprendre les réglages de mes autres télés » (et sauter les étapes déjà réglées, comme la ville).
  - Jamais de jetons Plex ou Google dans le fichier.
  - Mettre à jour `PRIVACY.md` : les réglages partagés sont stockés dans le Drive de l'utilisateur, nulle part ailleurs.
- Écarté : copie par le Wi-Fi de la maison (plus compliqué, et pas de synchro entre deux maisons).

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
- Écran de veille Google Photos (2026-12-14) : l'API ne lit plus les albums librement depuis mars 2025.
- Grille fixe 6×4 avec gros logos Plex/YouTube (remplacée par le modèle « accueil Plex »).
