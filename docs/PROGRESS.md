# CatapulTV — Suivi du développement

But : pouvoir faire un `/clear` entre chaque étape. Ce fichier est la mémoire du projet :
le relire en début de session suffit pour reprendre. Le tenir court et à jour.

## Contexte fixe
- Appli : lanceur Android TV perso « CatapulTV », dépôt `andre-the-giant/CatapulTV`, dossier `~/src/CatapulTV`.
- Télé : Sony Bravia, Google TV, Android 14, armeabi-v7a, adb `192.168.0.48:5555` (Mac autorisé, télé allumée à fond).
- Mac : Android Studio (Java JBR dans `/Applications/Android Studio.app/Contents/jbr/Contents/Home`), SDK `~/Library/Android/sdk` (platform 37, build-tools 36/37), adb via Homebrew. Pas de Gradle global : utiliser le wrapper.
- Stack : Kotlin, Compose for TV (tv-material 1.1.0), Compose BOM 2026.08.00, AGP 9.2.1 (Kotlin intégré), plugin Compose 2.4.10, Gradle 9.4.1 (wrapper), compileSdk/targetSdk 37, minSdk 34. Météo : Open-Meteo (sans clé).
- Build : `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; ./gradlew assembleDebug`
- Installer : `adb -s 192.168.0.48:5555 install -r app/build/outputs/apk/debug/app-debug.apk` puis `adb -s 192.168.0.48:5555 shell am start -n com.catapultv/.MainActivity`
- Code : `app/src/main/java/com/catapultv/` → `MainActivity`, `data/` (modèles + FakeData), `ui/` (HomeScreen, Hero, MediaRow, TopBar, Theme).
- Note : le crash `com.sony.dtv.airplayserver` dans logcat est un service Sony, sans rapport avec nous.
- Règles : demander la permission avant CHAQUE action (code, install d'outil, commit, push, install sur la télé).
  Commits : message d'UNE ligne, aucun Co-Authored-By ni mention d'attribution.
  Ne JAMAIS désactiver le paquet d'accueil Google TV (a fait planter la télé).
- Spécification fonctionnelle : voir `roadmap.md`.

## Étapes (ordre validé : Plex + barre du haut + Home d'abord, YouTube ensuite)
| # | Étape | État |
|---|---|---|
| 0 | Conception : roadmap.md + ce fichier | ✅ fait |
| 1 | Squelette : projet Kotlin/Compose for TV, appli HOME, fond plein écran + vitrine + rangées avec données factices, barre du haut (heure/date) | ✅ installé sur la télé, test utilisateur en cours |
| 2 | Touche Home via service d'accessibilité (sans toucher au paquet Google TV) | à faire |
| 3 | Barre du haut complète : météo du jour + 5 jours (Open-Meteo, Kingston), réseau, réglages | à faire |
| 4 | Plex : connexion au compte (code PIN plex.tv/link), rangées films / séries / en cours, serveur de l'ami, vitrine avec image et détails, OK ouvre la fiche dans Plex | à faire |
| 5 | Rangée « Applis » : tuiles d'applis ajoutables (Netflix, Prime…) | à faire |
| 6 | Réglages : ajouter/retirer/réordonner les rangées, choisir la source | à faire |
| 7 | YouTube : connexion Google, abonnements, playlists, tendances Canada, OK ouvre la vidéo | à faire |
| 8 | Écran de veille photos (reporté, méthode à choisir) | plus tard |

## Journal (une ligne par session, la plus récente en haut)
- 2026-12-13 : étape 1 codée, compilée et installée sur la télé (lancée à la main avec am start, pas encore écran d'accueil par défaut). Premier commit fait (sans push).
- 2026-12-13 : conception (pas de code). Modèle « accueil Plex » + rangées paramétrables + barre du haut validés, voir roadmap.md. Les étapes ci-dessus sont à refaire une fois la conception finie.
- 2026-12-13 : dépôt vide au départ. Création de roadmap.md et docs/PROGRESS.md. Grille 6×4 définie par l'utilisateur.

## Questions ouvertes
- (Reporté par l'utilisateur) Écran de veille Google Photos : depuis mars 2025 l'API ne lit plus les albums librement. Options : Picker API (choix des photos sur téléphone, copie en cache, pas de mise à jour auto), Ambient API (fait pour ça mais réservée aux partenaires Google), ou photos via Plex / Google Drive.
- Netflix / Prime : vérifier si Google TV expose leurs suggestions.
- YouTube : remplacer les recommandations par les tendances Canada ?
