# CatapulTV — Suivi du développement

But : pouvoir faire un `/clear` entre chaque étape. Ce fichier est la mémoire du projet :
le relire en début de session suffit pour reprendre. Le tenir court et à jour.

## Contexte fixe
- Appli : lanceur Android TV perso « CatapulTV », dépôt `andre-the-giant/CatapulTV`, dossier `~/src/CatapulTV`.
- Télé : Sony Bravia, Google TV, Android 14, armeabi-v7a, adb `192.168.0.48:5555` (Mac autorisé, télé allumée à fond).
- Mac : Android Studio (Java JBR dans `/Applications/Android Studio.app/Contents/jbr/Contents/Home`), SDK `~/Library/Android/sdk` (platform 37, build-tools 36/37), adb via Homebrew. Pas de Gradle global : utiliser le wrapper.
- Stack : Kotlin, Compose for TV (tv-material 1.1.0), Compose BOM 2026.08.00, AGP 9.2.1 (Kotlin intégré), plugin Compose 2.4.10, Gradle 9.4.1 (wrapper), compileSdk/targetSdk 37, minSdk 34. Météo : Environnement Canada, API GeoMet `api.weather.gc.ca` (sans clé), page ville Kingston `on-69`.
- Build : `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; ./gradlew assembleDebug`
- Installer : `adb -s 192.168.0.48:5555 install -r app/build/outputs/apk/debug/app-debug.apk` puis `adb -s 192.168.0.48:5555 shell am start -n com.catapultv/.MainActivity`
- Code : `app/src/main/java/com/catapultv/` → `MainActivity`, `data/` (Models : MediaItem, RowSource, HomeRow ; RowState : pagination ; FakeData : sources factices infinies), `data/Weather.kt` (Environnement Canada), `data/Network.kt` (état du réseau), `HomeButtonService`, `ui/` (HomeScreen, Hero, MediaRow, TopBar, Icons : icônes dessinées en Canvas, Theme).
- Pagination : une rangée = un `RowSource.loadPage(offset, limit)`. `RowState` charge 10 éléments, puis 10 de plus quand l'élément sélectionné est à 5 de la fin. Plex/YouTube n'auront qu'à implémenter `RowSource`.
- Défilement : la colonne des rangées ne défile pas seule (`BringIntoViewSpec` à 0) ; `HomeScreen` cale la rangée sélectionnée en haut avec `animateScrollToItem`. Bords des rangées en dégradé (masque `BlendMode.DstIn`).
- Test sans regarder l'écran : `adb shell uiautomator dump /sdcard/u.xml && adb shell cat /sdcard/u.xml | grep -oE 'text="[^"]+"'` liste les textes affichés.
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
| 4 | Plex : connexion au compte (code PIN plex.tv/link), rangées films / séries / en cours, serveur de l'ami, vitrine avec image et détails, OK ouvre la fiche dans Plex | à faire |
| 5 | Rangée « Applis » : tuiles d'applis ajoutables (Netflix, Prime…) | à faire |
| 6 | Réglages : ajouter/retirer/réordonner les rangées, choisir la source | à faire |
| 7 | YouTube : connexion Google, abonnements, playlists, tendances Canada, OK ouvre la vidéo | à faire |
| 8 | Écran de veille photos (reporté, méthode à choisir) | plus tard |

## Touche Home (étape 2, faite)
- `HomeButtonService` (AccessibilityService) : quand `com.google.android.apps.tv.launcherx` passe au premier plan, relance `MainActivity`. L'accueil Google TV s'affiche un court instant avant.
- Activé par adb : `settings put secure enabled_accessibility_services "flar2.homebutton/a.i:com.catapultv/.HomeButtonService"` (+ `accessibility_enabled 1`). Le service se désactive à chaque réinstallation ? À vérifier ; sinon relancer cette commande.
- Button Mapper ne gère pas Home sur cette télé (seulement le volume). LTvLauncher interceptait la vraie touche avec un filtre de touches (`capabilities=8`). L'utilisateur l'a désinstallé.
- Les touches simulées par `adb shell input keyevent` ne passent pas par les filtres de touches : tester aussi avec la vraie télécommande.
- Amélioration possible (sans flash) : `flagRequestFilterKeyEvents` + `onKeyEvent` sur KEYCODE_HOME, comme LTvLauncher.

## Barre du haut (étape 3, faite)
- Météo : `WeatherRepository.load(cityId)`, page ville `on-69` par défaut, rechargée toutes les 30 min (nouvel essai au bout de 5 min en cas d'échec). Emoji selon le code d'icône. Mention « Données Environnement Canada - [ville] ». La ville sera réglable plus tard (étape 6) : il suffira de passer un autre `cityId` à `TopBar`.
- Boutons réseau (OK ouvre les réglages Wi-Fi) et réglages (OK ouvre les réglages Android en attendant l'étape 6). Depuis la première rangée, flèche haut va aux boutons.

## Prochaine étape : 4, Plex
- Voir le tableau : connexion par code PIN (plex.tv/link), rangées films / séries / en cours, serveur de l'ami, vitrine avec image et détails, OK ouvre la fiche dans Plex. Implémenter `RowSource`.

## Journal (une ligne par session, la plus récente en haut)
- 2026-12-13 : étape 3 faite (météo Environnement Canada, réseau, réglages, heure 24 h, angles droits partout). PROCHAINE SESSION : étape 4 (Plex).
- 2026-12-13 : étape 2 faite (service d'accessibilité Home), installée et activée sur la télé. LTvLauncher désinstallé. PROCHAINE SESSION : étape 3.
- 2026-12-13 : retours étape 1 faits et commités. PROCHAINE SESSION : étape 2 (touche Home).
- 2026-12-13 : étape 1 codée, compilée et installée sur la télé (lancée à la main avec am start, pas encore écran d'accueil par défaut). Premier commit fait (sans push).
- 2026-12-13 : conception (pas de code). Modèle « accueil Plex » + rangées paramétrables + barre du haut validés, voir roadmap.md. Les étapes ci-dessus sont à refaire une fois la conception finie.
- 2026-12-13 : dépôt vide au départ. Création de roadmap.md et docs/PROGRESS.md. Grille 6×4 définie par l'utilisateur.

## Questions ouvertes
- (Reporté par l'utilisateur) Écran de veille Google Photos : depuis mars 2025 l'API ne lit plus les albums librement. Options : Picker API (choix des photos sur téléphone, copie en cache, pas de mise à jour auto), Ambient API (fait pour ça mais réservée aux partenaires Google), ou photos via Plex / Google Drive.
- Netflix / Prime : vérifier si Google TV expose leurs suggestions.
- YouTube : remplacer les recommandations par les tendances Canada ?
