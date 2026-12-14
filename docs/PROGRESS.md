# CatapulTV — Suivi du développement

But : pouvoir faire un `/clear` entre chaque étape. Ce fichier est la mémoire du projet :
le relire en début de session suffit pour reprendre. Le tenir court et à jour.

## Contexte fixe
- Appli : lanceur Android TV perso « CatapulTV », dépôt `andre-the-giant/CatapulTV`, dossier `~/src/CatapulTV`.
- Télé : Sony Bravia, Google TV, Android 14, armeabi-v7a, adb `192.168.0.44:5555` depuis le 2026-12-14 (avant : .48 ; adresse donnée par l’Orbi, peut changer : chercher le port 5555 sur 192.168.0.x ; .15 = NAS Synology, pas la télé). Mac autorisé, télé allumée à fond.
- Mac : Android Studio (Java JBR dans `/Applications/Android Studio.app/Contents/jbr/Contents/Home`), SDK `~/Library/Android/sdk` (platform 37, build-tools 36/37), adb via Homebrew. Pas de Gradle global : utiliser le wrapper.
- Stack : Kotlin, Compose for TV (tv-material 1.1.0), Compose BOM 2026.08.00, AGP 9.2.1 (Kotlin intégré), plugin Compose 2.4.10, Gradle 9.4.1 (wrapper), compileSdk/targetSdk 37, minSdk 34. Météo : Environnement Canada, API GeoMet `api.weather.gc.ca` (sans clé), page ville Kingston `on-69`.
- Build (version optimisée, celle qu'on installe) : `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; ./gradlew assembleRelease` (R8, signée avec la clé debug : réinstallation sans perte de données).
- Installer : `adb -s 192.168.0.44:5555 install -r app/build/outputs/apk/release/app-release.apk`, puis **`adb -s 192.168.0.44:5555 shell cmd package compile -m speed -f com.yourwebsquad.catapultv`** (sinon l'appli tourne interprétée après chaque installation), puis `adb -s 192.168.0.44:5555 shell am start -n com.yourwebsquad.catapultv/com.catapultv.MainActivity`.
- **Ne pas installer la version debug pour l'usage** : debuggable = ART sans optimisations, ~600 ms par image. Elle ne sert qu'à lire l'écran par adb (voir ligne suivante).
- Code : `app/src/main/java/com/catapultv/` → `MainActivity`, `data/` (Models : MediaItem, RowSource, HomeRow ; RowState : pagination ; RowSpec : définition d'une rangée Plex ou YouTube + RowsStore ; HomeRows : connexion Plex + liste des rangées + états des écrans de réglage ; Apps : applis installées, choix, bannières ; Cities : villes météo + CityStore ; `youtube/` : YouTubeAccount, YouTubeApi, YouTubeSource ; `plex/` : PlexApi, PlexStore, PlexSource), `data/Weather.kt` (Environnement Canada), `data/Network.kt` (état du réseau), `HomeButtonService`, `ui/` (HomeScreen, Hero, Backdrop, MediaRow, RowsEditor (+ cadre et liste ordonnée communs), AppsEditor, SettingsScreen, CityPickerScreen, YouTubeLoginScreen, TopBar, Icons, Theme).
- Pagination : une rangée = un `RowSource.loadPage(offset, limit)`. `RowState` charge 10 éléments, puis 10 de plus quand l'élément sélectionné est à 5 de la fin. Plex/YouTube n'auront qu'à implémenter `RowSource`.
- Défilement : la colonne des rangées ne défile pas seule (`BringIntoViewSpec` à 0) ; `HomeScreen` cale la rangée sélectionnée en haut avec `animateScrollToItem`. Bords des rangées en dégradé (masque `BlendMode.DstIn`).
- Test sans regarder l'écran : `adb shell uiautomator dump /sdcard/u.xml && adb shell cat /sdcard/u.xml | grep -oE 'text="[^"]+"'` liste les textes affichés. **Seulement avec la version debug** : la version optimisée n'expose rien à l'accessibilité (voir Performances).
- Mesurer la fluidité : `adb shell dumpsys gfxinfo com.yourwebsquad.catapultv reset`, 10 × `adb shell input keyevent KEYCODE_DPAD_RIGHT` (0,8 s d'écart), puis `dumpsys gfxinfo com.yourwebsquad.catapultv` (50th percentile, Janky frames). Profilage : `simpleperf record --app com.yourwebsquad.catapultv -g` sur la télé (manifeste `profileable`), noms à traduire avec `app/build/outputs/mapping/release/mapping.txt`.
- Style : AUCUN arrondi, angles droits partout (choix ferme de l'utilisateur). Donner `RectangleShape` à chaque composant tv-material (IconButton, Card, bordures). Heure en 24 h.
- adb : si la télé a été éteinte et que `adb connect` répond « No route to host » alors que le ping passe, faire `adb kill-server && adb start-server`, puis `adb connect`.
- Note : le crash `com.sony.dtv.airplayserver` dans logcat est un service Sony, sans rapport avec nous.
- Règles : demander la permission avant CHAQUE action (code, install d'outil, commit, push, install sur la télé).
  Commits : message d'UNE ligne, aucun Co-Authored-By ni mention d'attribution.
  Ne JAMAIS désactiver le paquet d'accueil Google TV (a fait planter la télé).
- Spécification fonctionnelle : voir `roadmap.md`.

## Étapes (ordre validé : Plex + barre du haut + Home d'abord, YouTube ensuite)
| # | Étape | État |
|---|---|---|
| 0 | Conception : roadmap.md + ce fichier | ✅ fait |
| 1 | Squelette : projet Kotlin/Compose for TV, appli HOME, fond plein écran + vitrine + rangées avec données factices, barre du haut (heure/date) | ✅ fait (+ retours : rangée calée en haut, dégradés, pagination factice) |
| 2 | Touche Home via service d'accessibilité (sans toucher au paquet Google TV) | ✅ fait (amélioration possible : intercepter la touche, voir plus bas) |
| 3 | Barre du haut complète : météo du jour + 5 jours (Environnement Canada, Kingston), réseau, réglages | ✅ fait |
| 4 | Plex : connexion au compte (code PIN plex.tv/link), rangées films / séries / en cours, serveur de l'ami, vitrine avec image et détails, OK ouvre la fiche dans Plex | ✅ fait (coche « vu » à valider à l'œil) |
| 5 | Rangée « Applis » : tuiles d'applis ajoutables (Netflix, Prime…) | ✅ codé (pas encore vu sur la télé) |
| 6 | Réglages : ajouter/retirer/réordonner les rangées, choisir la source | ✅ codé (pas encore vu sur la télé) |
| 7 | YouTube : connexion Google, abonnements, playlists, tendances Canada, OK ouvre la vidéo | ✅ codé, en attente des identifiants Google (voir plus bas) |
| 8 | Écran de veille photos | ❌ abandonné (2026-12-14) |
| 9 | Météo : sans ville pas de météo, alertes Environnement Canada, page Météo 5 jours | ✅ codé (pas encore vu sur la télé) |
| 10 | Accueil guidé au premier lancement (7 écrans), Plex devenu facultatif | ✅ codé (pas encore vu sur la télé) |
| 11 | Menus « Ciné ambiant » (direction 1 choisie le 2026-12-14, voir plus bas) | ✅ codé, pas installé (télé injoignable) |

## Passage sous Your Web Squad (2026-12-14, en cours)
- **Identifiant de l'appli** : `com.yourwebsquad.catapultv` (`applicationId`) ; le code garde `namespace`/paquets `com.catapultv`. D'où les commandes adb avec le nom complet de la classe (`…catapultv/com.catapultv.MainActivity`). Sur la télé, c'est une nouvelle appli : **désinstaller l'ancienne** (`adb uninstall com.catapultv`), refaire l'accueil guidé, Plex, YouTube, la ville, la réactiver comme écran d'accueil et réactiver le service d'accessibilité.
- **Site** : page `yourwebsquad.com/fr/apps/catapultv/` (+ `/en/`), section `#catapultv` dans `/fr/apps/confidentialite/` et `/en/apps/privacy/` (mentions exigées par Google pour l'API YouTube), plateforme « Android TV » ajoutée au site. Commit `25c22ae` sur `playground` du dépôt `yourwebsquad`, poussé ; l'utilisateur fusionne dans `main` pour publier. `PRIVACY.md` du dépôt CatapulTV n'est plus la référence.
- **Projet Google Cloud** (à faire par l'utilisateur, compte Gmail YWS, pas de Workspace) : ajouter YWS comme Propriétaire dans IAM ; connecté en YWS, Branding : e-mail d'assistance YWS, page d'accueil et politique ci-dessus, domaine autorisé `yourwebsquad.com` (validé dans la Search Console), contact développeur YWS ; puis retirer le compte perso. Les identifiants OAuth ne changent pas.
- **Icône** : catapulte de SVG Repo (n° 120416, licence SVG Repo : commercial, sans mention), bleu glacier sur `#101018`. Icône adaptative `mipmap-anydpi/ic_launcher.xml` (+ monochrome) ; bannière TV `drawable-xhdpi/banner.png` 640×360 avec « CatapulTV » (image, car un vecteur Android ne sait pas écrire de texte). Même icône sur le site.
- Reste (roadmap) : vraie clé de signature YWS, nom « Your Web Squad » dans Réglages.

## Touche Home (étape 2, faite)
- `HomeButtonService` (AccessibilityService) : quand `com.google.android.apps.tv.launcherx` passe au premier plan, relance `MainActivity`. L'accueil Google TV s'affiche un court instant avant.
- Activé par adb : `settings put secure enabled_accessibility_services "flar2.homebutton/a.i:com.yourwebsquad.catapultv/com.catapultv.HomeButtonService"` (+ `accessibility_enabled 1`). Le service se désactive à chaque réinstallation ? À vérifier ; sinon relancer cette commande.
- Button Mapper ne gère pas Home sur cette télé (seulement le volume). LTvLauncher interceptait la vraie touche avec un filtre de touches (`capabilities=8`). L'utilisateur l'a désinstallé.
- Les touches simulées par `adb shell input keyevent` ne passent pas par les filtres de touches : tester aussi avec la vraie télécommande.
- Amélioration possible (sans flash) : `flagRequestFilterKeyEvents` + `onKeyEvent` sur KEYCODE_HOME, comme LTvLauncher.

## Barre du haut (étape 3, faite)
- Météo : `WeatherRepository.load(cityId)`, page ville `on-69` par défaut, rechargée toutes les 30 min (nouvel essai au bout de 5 min en cas d'échec). Emoji selon le code d'icône. Mention « Données Environnement Canada - [ville] ». La ville sera réglable plus tard (étape 6) : il suffira de passer un autre `cityId` à `TopBar`.
- Boutons réseau (OK ouvre les réglages Wi-Fi) et réglages (OK ouvre les réglages Android en attendant l'étape 6). Depuis la première rangée, flèche haut va aux boutons.

## Étape 4, Plex (faite)
- Rangée Plex = **serveur + bibliothèque + contenu** (ajouts récents / en cours / tout). Serveurs : Alienology (le sien), Fatflix et BRAD (partagés ; BRAD ne répond que par le relais Plex, lent).
- Connexion : PIN `POST plex.tv/api/v2/pins?strong=false`, interrogé toutes les 2 s ; carte « code à saisir sur plex.tv/link » tant que non connecté. Jeton + rangées dans `PlexStore` (préférences privées, clé `row_specs`).
- Serveurs : `GET plex.tv/api/v2/resources` ; serveur partagé = son propre `accessToken`. Adresse : https local > public > relais, `/identity` testé en parallèle (10 s, pour le relais), une seule fois par serveur. Pas de http (Android le bloque).
- Chemins : films `/library/sections/K/all?type=1&sort=addedAt:desc` ; séries `type=2&sort=episode.addedAt:desc` (repli `addedAt`) ; en cours `/onDeck` ; pagination `X-Plex-Container-Start/Size`. Images `/photo/:/transcode` (logo du titre : `Image[type=clearLogo]`, `format=png`).
- **« Mes rangées »** (`ui/RowsEditor.kt`, `RowsEditorState` dans `data/HomeRows.kt`) : s'ouvre à la première connexion ; **appui long sur ⚙** pour le rouvrir (en attendant l'étape 6). Grille bibliothèques × contenus (cases à cocher) + liste ordonnée (OK prend, haut/bas déplace, OK pose). L'étape 6 n'aura qu'à y ajouter l'entrée Réglages et YouTube.
- Accueil (validé par l'utilisateur, ne pas changer sans demander) : fond = dégradé des couleurs de l'image (Palette) + image réduite aux 2/3 en haut à droite, fondu large et doux (~40 % à gauche et en bas, coin bas gauche arrondi par un vignettage) ; **titre en grand en haut à gauche** (logo clearLogo jusqu'à 460×150 dp, sinon texte 48 sp) ; **description (infos, résumé, acteurs) en bas à droite** juste au-dessus des affiches ; affiches 110×165 ; logo Plex moitié de la hauteur des affiches, aligné en haut, infos de la rangée dessous ; bande en bas de l'écran, on voit juste le haut de la rangée suivante (atténuée).
- Transitions (validées) : à droite, titre et image du film arrivent en glissant depuis la droite + fondu (l'inverse à gauche ; simple fondu en changeant de rangée), la description apparaît ~0,3 s après. Dès qu'on change d'élément, l'ancien titre et l'ancienne image partent tout de suite ; le nouveau titre n'entre qu'une fois son logo chargé (2 s max, sinon texte), la nouvelle image une fois préparée. Préchargement des logos/fonds des 2 voisins dans le sens de la marche + le précédent.
- Navigation : focus initial sur la 1re affiche (réessayé à chaque image) ; « haut » remonte d'une rangée (géré à la main, la rangée du dessus n'existe pas hors écran) ; barre du haut atteignable seulement depuis la 1re rangée ; **Retour** dans une rangée = revenir à la 1re affiche.
- Dépendances ajoutées : Coil 3.6.3 (3.7.0 exige le SDK 37.1), Palette 1.1.0.
- `RowState` : une erreur ne marque pas la fin ; rangée vide ou en erreur masquée (`isHidden`).
- Tailles demandées au serveur : affiches 300×450, fonds 1280×720, logos 1000×400 (PNG).
- **OK ouvre la fiche** (`MediaItem.openUri`, `openItem` dans MediaRow) avec les routes internes de l'appli Plex (trouvées dans son bundle JS, testées) : film `plex://libraries/{serveur}/movie/{slug}/{ratingKey}`, série `.../show/{slug}/{ratingKey}`, épisode `.../show/{slug}/{showKey}/s/{saison}/{seasonKey}/e/{n}/{ratingKey}` (c'est la clé de l'épisode qui compte). Le slug sert aux infos complémentaires (distribution) : `slug` du serveur, sinon fabriqué depuis le titre. `plex://watch/video?uri=server://…` lance la lecture directement : ne pas l'utiliser. Lien refusé → simple lancement de Plex. Chaque ouverture est journalisée (`CatapulTV: Ouverture : …`).
- **Voile derrière le texte de la description** (`textVeil` dans Hero.kt) : pour chaque texte, la forme réelle des lignes écrites (réunies en un seul tracé) floutée (`BlurMaskFilter` 12 dp), couleur du bas du fond (`BackdropState.tint`, fondu 0,4 s) assombrie à 60 %, opacité 60 % (35 % était trop peu lisible). **Erreur à ne pas refaire** : un voile rectangulaire sur tout le bloc avec bords en dégradé était laid, et `AnimatedContent` coupe ce qui déborde pendant le fondu (d'où `SizeTransform(clip = false)`). Fluidité : 30-32 ms, 10-12 % (dans le bruit).
- **Notes** (`MediaItem.ratings`, ligne sous les infos de la vitrine) : `rating`/`ratingImage` (critiques) et `audienceRating`/`audienceRatingImage` (public) des listes Plex, source d'après l'image : `IMDb 7,0` (jaune), `TMDB` (bleu), `🍅 75 %` critiques Rotten Tomatoes, `🍿 76 %` public. Le tableau `Rating` (4 notes, comme la fiche Plex) n'existe que dans la fiche détaillée `/library/metadata/{clé}` : pris s'il est là, pas demandé (une requête de plus par élément).
- **Indicateurs de visionnage** (`WatchState`) : la nouvelle appli Plex n'a plus le triangle orange ; elle met un carré « Watched » de 40 px (sur affiche de 240 px) collé au coin haut droit des éléments vus, et une barre de progression de 8 px à 7 px des bords. Reproduit à l'échelle (18 dp, coche blanche sur carré noir à 80 %, barre jaune Plex). Aspect exact non vérifié (capture d'écran refusée) : à comparer à l'œil.

## Étape 5, rangée « Applis » + écran Réglages
- **Rangée « Applis » toujours en premier** (demande du 2026-12-14), avant Plex et YouTube. Exception : pendant un message Plex (code de connexion, injoignable, chargement), la carte du message passe devant pour être vue.
- `HomeRow.kind = RowKind.APPS` : pas de logo d'appli en tête, tuiles 16:9 de 100 dp de haut (`AppTile`), OK lance l'appli (`MediaItem.appPackage`). Vitrine : nom de l'appli, « Application » ; fond = dégradé de la couleur de la bannière (Palette, pas d'image).
- `data/Apps.kt` : `installedApps` (lanceur TV puis lanceur classique, sans CatapulTV), `AppsStore` (préférences `apps`, clé `packages` ; rien de choisi = Netflix, Prime, Disney+, Crave, Apple TV, YouTube, Plex, Spotify s'ils sont installés), `AppArtCache` (bannière de l'activité TV > bannière de l'appli > icône, dessinée une fois ; couleur calculée à la demande), `AppsSource`. Appli désinstallée : simplement absente au prochain affichage de l'accueil.
- **Réglages** (`ui/SettingsScreen.kt`) : **OK sur ⚙** (l'appui long n'existe plus). Entrées : Applis de l'accueil, Rangées Plex (grisée tant que non connecté), Réglages de la télé (réglages Android). Retour = accueil (`BackHandler`, prioritaire sur le rappel de `MainActivity` qui avale Retour).
- **Applis de l'accueil** (`ui/AppsEditor.kt`) : grille 3 colonnes des applis installées (bannière, atténuée si non cochée, coche ambre), à droite la liste ordonnée. **Retour enregistre et ferme** (pareil pour Rangées Plex s'il y a au moins une rangée).
- Code commun : `OrderedSelection<T>` (cocher, déplacer), `EditorFrame`, `OrderColumn`, `RequestInitialFocus` dans `RowsEditor.kt`.
- Au retour des réglages, l'accueil est recomposé : focus sur la 1re tuile, les rangées déjà chargées ne redemandent pas de page.

## Étape 6, réglages des rangées (faite, pas encore vue sur la télé)
- **Rangées unifiées** : `RowSpec` (scellée : `Plex(PlexRowSpec)` ou `YouTube(contenu, playlist)`), enregistrées dans les préférences `rows`, clé `specs`. Au premier lancement, reprise des anciennes rangées Plex (`PlexStore.rows`, plus écrites). Ordre libre entre Plex et YouTube ; la rangée « Applis » reste toujours en tête.
- **Réglages** : Applis de l'accueil ; **Rangées de l'accueil** (grille Plex comme avant + section YouTube : abonnements, tendances Canada, vidéos aimées, chaque playlist ; grisée tant que Plex n'est pas connecté) ; **Compte YouTube** (connexion, ou déconnexion avec deux OK) ; **Ville de la météo** ; Réglages de la télé.
- **Ville de la météo** (`CityPickerScreen`, `CityStore`, préférences `settings` clé `city`) : provinces à gauche, la liste des villes suit la province qui a le focus ; OK choisit. Les 844 villes sont dans `assets/cities.tsv` (id, nom), tirées une fois de l'API GeoMet (la liste en ligne pèse 29 Mo).

## Étape 7, YouTube (codée, pas encore testée : il manque les identifiants Google)
- **Identifiants** (dans `local.properties`, jamais commité ; lus à la compilation dans `BuildConfig`) :
  `youtube.clientId=….apps.googleusercontent.com` et `youtube.clientSecret=GOCSPX-…`. Sans eux : entrée Compte YouTube grisée, rangées YouTube = carte d'explication. **Recompiler après les avoir ajoutés.**
- Pour les créer (console.cloud.google.com) : projet CatapulTV → activer **YouTube Data API v3** → écran de consentement : Externe, accès `youtube.readonly`, **publier en production** (en mode Test, Google déconnecte tous les 7 jours ; la validation Google n'est pas nécessaire : à la connexion, « Paramètres avancés > Accéder à CatapulTV ») → client OAuth de type **TV et appareils à saisie limitée**.
- **Connexion** (`YouTubeAccount`) : code à saisir sur google.com/device (`oauth2.googleapis.com/device/code`, interrogé selon `interval`, `slow_down` géré), écran plein `YouTubeLoginScreen`, Retour annule. Jetons dans les préférences `youtube` ; jeton d'accès renouvelé avec le jeton de rafraîchissement ; `invalid_grant` = accès retiré → déconnecté. Une fois connecté, « Rangées de l'accueil » s'ouvre pour ajouter des rangées YouTube.
- **Sources** (`YouTubeApi`, `YouTubeSource`) : tendances `videos?chart=mostPopular&regionCode=CA` ; aimées `videos?myRating=like` ; playlist `playlistItems` puis `videos` ; **abonnements** = `subscriptions?mine=true` (≤ 500 chaînes) puis **flux RSS** de chaque chaîne (`youtube.com/feeds/videos.xml?channel_id=`, gratuit, 8 à la fois ; repli sur la playlist « UU… » de la chaîne), vidéos de moins de 30 jours triées par date, fil gardé 30 min (`SubscriptionFeedCache`). Quota : 1 unité par page de 10, sur 10 000 par jour. Le premier affichage des abonnements peut prendre une dizaine de secondes (un flux par chaîne).
- Doublons (même vidéo deux fois dans une playlist) filtrés : deux fois la même clé ferait planter la rangée.
- **Affichage** : `HomeRow.wide` → cartes 16:9 de 210×118 dp (miniature `mqdefault`, toujours sans bandes noires), durée en étiquette (`MediaItem.badge`, « EN DIRECT » si direct). Vitrine : titre (32 sp au-delà de 32 caractères), « il y a 3 j · 12:34 · 1,2 M vues », description sans liens, chaîne. Fond : image `maxres` si elle existe, sinon `medium`.
- **OK** : `https://www.youtube.com/watch?v=ID` envoyé à `com.google.android.youtube.tv` (repli : lancement simple). À vérifier sur la télé.
- La rangée YouTube factice (`FakeData`) est supprimée.

## Correctifs après essai sur la télé (2026-12-14, après-midi)
- **Plantage « dernière rangée »** (vu par l'utilisateur : impossible de remonter, rangée sélectionnée sous le bas de l'écran). Cause : une rangée YouTube encore en chargement n'a que son logo ; « haut » visait sa première affiche (inexistante) et rien ne se passait ; puis, en arrivant, les vidéos agrandissaient la rangée et poussaient la sélection hors de l'écran. Corrigé : **cartes squelette** à la taille exacte des vraies pendant le chargement (et 2 au bout pendant la page suivante), `RowState.isLoading`/`loading` ; « haut » se rabat sur le logo (`logoFocusRequester`) ; la rangée sélectionnée est retenue elle-même (`focusedRowState`), pas sa place ; filet de sécurité qui recale la rangée en haut dès que plus rien ne défile.
- Texte sous le code YouTube : décrit l'écran anglais « Google hasn't verified this app » > Advanced > Go to CatapulTV (normal pour une appli non validée, la validation Google n'est pas nécessaire en usage perso).
- « À regarder plus tard » (Watch Later) : **inaccessible** par l'API YouTube officielle (vérifié dans l'historique de l'API : listes vides depuis le 15/09/2016, confirmé le 28/01/2021). Les applis qui l'affichent (SmartTube) passent par l'API interne non officielle. **Décision de l'utilisateur : une playlist normale** à la place, rien à coder.
- **Image par défaut = la mire** (photo de la mire PM5544 envoyée par l'utilisateur) : `drawable-nodpi/mire.webp`, recadrée en 16:9 et **assombrie dans le fichier** (voile noir 55 %). `Backdrop` l'utilise comme image (en haut à droite, bords fondus) quand rien n'est sélectionné (démarrage) ou que l'élément n'a pas d'image (applis, messages, image introuvable) ; le dégradé garde la couleur de l'élément (bannière de l'appli).

## Étape 11, menus « Ciné ambiant » (codée, pas encore vue sur la télé)
- Fait : `ui/Menu.kt` (jetons `Glass`/`GlassFocused`/`Hairline`/`FocusLine`/`MenuText…`, `glassColors()`/`glassBorder()`/`glassScale()`, `MenuBackdrop` + `Modifier.menuBackground()` : dernière image de l'accueil réduite à 192×108, flou boîte 3 passes, voile sombre ; calculé une fois à l'ouverture d'un menu). `Accent` = bleu glacier `#A9C8FF` (fini l'ambre). Réglages en deux colonnes avec icônes dessinées (`MenuIcon` dans Icons.kt). Tous les menus passés au verre : éditeurs, ville, connexions, page Météo, accueil guidé.
- Icônes météo dessinées (fini les emoji) : `WeatherIcon(code, couleur, taille)` dans Icons.kt, `WeatherRepository.kind(code)` → `WeatherKind` (soleil, lune, nuages, pluie, neige, mélange, orage, brouillard, vent, tornade, thermomètre si code inconnu). Barre du haut, page Météo, accueil guidé.
Issue de UI UX Pro Max (style « Modern Dark Cinema », adapté : angles droits, pas de flou animé sur la puce Mali). L'utilisateur trouve les menus actuels (noir uni, gris, jaune ambre, focus blanc) « cheap ».
- Fond des menus : l'image de l'accueil floutée **une fois** et assombrie (bitmap préparé, gratuit à l'affichage), au lieu du noir uni.
- Panneaux translucides (blanc 5-8 %) avec filet blanc fin (8 %) ; deux colonnes façon tvOS : liste à gauche, à droite grande icône dessinée + valeur actuelle + explication.
- Sélection : panneau plus clair (~12 %), contour blanc fin, léger agrandissement. Blanc à plusieurs opacités, un seul accent discret (remplace l'ambre partout dans les menus).
- Icônes dessinées à la place des emoji (y compris la météo). Concerne : Réglages, Applis/Rangées de l'accueil, ville, connexions, page Météo, accueil guidé.

## Étape 9, météo (codée, pas encore vue sur la télé)
- **Sans ville, pas de météo** : `CityStore.cityId` est null par défaut (plus de Kingston d'office) ; `TopBar(cityId = null)` n'affiche rien à gauche. Le choix de la ville propose « Aucune ville (pas de météo) » en tête des provinces.
- **Alertes** : `WeatherRepository.load` fait une 2e requête, `collections/weather-alerts/items?bbox=` autour de la position de la ville (géométrie de la page ville), qui donne le **texte complet** (le champ `warnings` de la page ville n'a que le titre). On écarte `status_en = ended` et les expirées ; avertissements d'abord. Échec des alertes = météo quand même.
- Barre du haut : la météo est **sélectionnable** (contour blanc), carré rouge « ! » s'il y a une alerte (carré : pas d'arrondi). OK ouvre **`WeatherScreen`** : conditions actuelles (humidité, vent, heure du relevé), alertes (titre, zone, fin, puis chaque paragraphe sélectionnable pour lire en descendant), puis les jours (`DayDetail` : journée + nuit, texte complet d'Environnement Canada ; le soir, la liste commence par « Ce soir et cette nuit »). Retour = accueil.

## Étape 10, accueil guidé (codé, pas encore vu sur la télé)
- `data/Onboarding.kt` (`OnboardingState`, préférences `settings` clé `onboarding_done`) et `ui/OnboardingScreen.kt`. Affiché à la place de l'accueil tant que non terminé ; **Réglages > Accueil guidé** le relance. Retour = étape précédente. La télé actuelle n'a pas encore la clé : elle le verra au prochain lancement.
- Écrans : 1 **Touche Home** (seul réglage Android nécessaire : le service d'accessibilité ; état revérifié chaque seconde, bouton vers les réglages d'accessibilité, « Plus tard ») ; 2 **Vie privée** ; 3 **Ville** (champ texte, clavier de la télé ; `searchCities` sans accents : exact > début > contenu ; confirmation avec la météo de la ville sélectionnée, ou « Ville introuvable » ; « Pas de météo ») ; 4 **Applis** (ouvre « Applis de l'accueil ») ; 5 **Plex** et 6 **Google / YouTube** (jumeler, puis choix des rangées ; **Passer**) ; 7 **Fin** (logo Your Web Squad `drawable/yws_logo.xml` tiré du SVG du site, code QR vers yourwebsquad.com avec ZXing `core:3.5.3`).
- **Plex facultatif** : plus de carte « code plex.tv/link » sur l'accueil. `HomeRows.loginPlex()` (écran de code commun `DeviceLoginScreen`, comme YouTube), `logoutPlex()` ; **Réglages > Compte Plex** (deux OK pour déconnecter). Sans jeton, l'accueil s'affiche tout de suite (applis + YouTube) ; avec jeton, on attend la connexion comme avant. « Rangées de l'accueil » marche avec Plex **ou** YouTube connecté ; Retour y enregistre même une liste vide.
- Réglages : 7 entrées (Applis, Rangées, Compte Plex, Compte YouTube, Ville, Accueil guidé, Réglages de la télé), liste défilante.

## Performances (2026-12-13, important)
- Mesuré : 600 ms par image au départ → **~30 ms** (5-9 % d'images en retard). Causes trouvées, dans l'ordre :
  1. Version debug (debuggable) : ART quasi sans optimisations → installer la version release + `cmd package compile -m speed`.
  2. Accessibilité : un service d'accessibilité est actif (flar2, touche Home) → Compose recalcule tout l'arbre d'accessibilité à chaque mouvement (~40 % du fil principal). `MainActivity` met `clearAndSetSemantics {}` à la racine en release (gardé en debug pour uiautomator).
  3. Puce graphique (Mali, faible) : calques hors écran + dégradés plein écran redessinés à chaque image. Règle : **pas de `CompositingStrategy.Offscreen` ni de masque `BlendMode.DstIn` animé ; pas de dégradé plein écran animé.** Le fond est préparé d'avance hors affichage (`Backdrop.kt` : dégradé 1920×1080 + image fondue, en bitmaps HARDWARE) ; les bords en dégradé des rangées redessinent le fond par-dessus (`drawBackdropEdges`, BitmapShader + ComposeShader) au lieu d'un calque ; la rangée suivante est atténuée avec `CompositingStrategy.ModulateAlpha`.
- Notre `HomeButtonService` est **désactivé par chaque réinstallation** (confirmé) ; actuellement seul flar2.homebutton est actif et gère Home.

## Journal (une ligne par session, la plus récente en haut)
- 2026-12-14 (soir) : passage sous Your Web Squad commencé : pages CatapulTV sur yourwebsquad.com (branche playground poussée), identifiant `com.yourwebsquad.catapultv`, compilé. Télé éteinte. PROCHAINE SESSION : console Google Cloud (si pas faite), désinstaller `com.catapultv` sur la télé, installer la nouvelle appli, tout vérifier (liste « Reste à vérifier »).
- 2026-12-14 (midi) : icônes météo dessinées (fin de l'étape 11), compilé. Télé joignable au début puis plus du tout (rien installé). PROCHAINE SESSION : allumer la télé, installer, vérifier accueil guidé, mire, menus Ciné ambiant, icônes météo ; ensuite étape « réglages partagés par Google Drive » (roadmap).
- 2026-12-14 (fin d'après-midi) : essai de l'utilisateur (YouTube connecté, plantage dernière rangée) → squelettes + correctif ; Watch Later vérifié (impossible) ; mire comme image par défaut (codée, pas commitée). Télé injoignable : rien d'installé. PROCHAINE SESSION : installer, vérifier l'accueil guidé et la mire, puis étape 11.
- 2026-12-14 (après-midi) : étapes 9 (météo) et 10 (accueil guidé, Plex facultatif) codées et compilées, pas installées (l'utilisateur vérifiait la version précédente sur la télé). PROCHAINE SESSION : installer, parcourir l'accueil guidé, la page Météo, Réglages > Compte Plex.
- 2026-12-14 (nuit, seul) : étapes 5, 6, 7 codées ; identifiants Google ajoutés ; version optimisée installée sur la télé ; réglages vérifiés par adb (2 défauts corrigés). Étape 8 abandonnée. PROCHAINE SESSION : connecter YouTube (code sur google.com/device), vérifier à l'œil (liste « Reste à vérifier »), pousser sur GitHub (PRIVACY.md).
- 2026-12-14 : étape 4 partie 4 faite : OK ouvre la fiche Plex (films, séries, épisodes, serveur partagé testés), coche « vu » et barre de progression façon Plex, notes dans la vitrine, voile léger derrière la description. PROCHAINE SESSION : étape 5 (rangée « Applis »).
- 2026-12-13 : performances (600 → ~30 ms par image : version release, accessibilité coupée, fond préparé d'avance), nouvelle mise en page (grand titre à gauche, description en bas à droite), transitions directionnelles, images plus nettes. Validé sur la télé. PROCHAINE SESSION : étape 4 partie 4 (coche « déjà vu », OK ouvre la fiche Plex).
- 2026-12-13 : étape 4 parties 1-3 faites et validées sur la télé (connexion Plex, écran « Mes rangées », fond aux couleurs de l'image, logo du titre, Retour). PROCHAINE SESSION : étape 4 partie 4 (coche « déjà vu », OK ouvre la fiche Plex).
- 2026-12-13 : étape 3 faite (météo Environnement Canada, réseau, réglages, heure 24 h, angles droits partout). PROCHAINE SESSION : étape 4 (Plex).
- 2026-12-13 : étape 2 faite (service d'accessibilité Home), installée et activée sur la télé. LTvLauncher désinstallé. PROCHAINE SESSION : étape 3.
- 2026-12-13 : retours étape 1 faits et commités. PROCHAINE SESSION : étape 2 (touche Home).
- 2026-12-13 : étape 1 codée, compilée et installée sur la télé (lancée à la main avec am start, pas encore écran d'accueil par défaut). Premier commit fait (sans push).
- 2026-12-13 : conception (pas de code). Modèle « accueil Plex » + rangées paramétrables + barre du haut validés, voir roadmap.md. Les étapes ci-dessus sont à refaire une fois la conception finie.
- 2026-12-13 : dépôt vide au départ. Création de roadmap.md et docs/PROGRESS.md. Grille 6×4 définie par l'utilisateur.

## Vérifié sur la télé par adb (2026-12-14, nuit, version debug + uiautomator)
- Démarrage sans plantage ; anciennes rangées Plex reprises ; rangée « Applis » en tête (Netflix, Prime Video, YouTube, Plex, Spotify proposées par défaut), vitrine « Netflix · Application ».
- ⚙ ouvre les Réglages ; Retour ramène à l'accueil ; en revenant d'une sous-page, la sélection revient sur l'entrée d'où l'on vient (corrigé).
- Ville de la météo : le changement s'applique tout de suite à la barre du haut (testé avec Kirkland Lake, remis sur Kingston).
- Applis de l'accueil : 23 applis installées, Retour enregistre. Rangées de l'accueil : grille Plex + 6 rangées reprises, Retour enregistre.
- **Identifiants Google valides** : Compte YouTube affiche bien un code google.com/device. Retour annule et ramène aux Réglages (corrigé).
- Fluidité (version optimisée) : rangée Applis 27 ms, 0,9 % en retard ; rangée Plex 29 ms, 9,5 % (comme avant).

## Reste à vérifier à l'œil
- Accueil guidé : chaque écran, clavier de la télé sur l'étape Ville, code QR lisible au téléphone, logo. Page Météo et carré d'alerte (trouver une ville avec une alerte en cours pour tester).
- Aspect de la rangée « Applis » (taille des tuiles, bannières, fond), OK lance l'appli.
- YouTube : connexion par code (avec le téléphone), les 4 sortes de rangées, OK ouvre bien la vidéo dans YouTube (sinon essayer `vnd.youtube:ID`), fluidité avec les cartes 16:9.
- Identifiants Google en place dans `local.properties` (client « TV et appareils à saisie limitée », appli publiée en production). Page d'accueil et politique de confidentialité déclarées : le dépôt GitHub et `PRIVACY.md` (à pousser pour que le lien marche).

## Questions ouvertes
- Netflix / Prime : vérifier si Google TV expose leurs suggestions.
