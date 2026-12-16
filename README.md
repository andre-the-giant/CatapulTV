<div align="center">

<img src="app/src/main/res/drawable-xhdpi/banner.png" alt="CatapulTV" width="480">

### L'écran d'accueil Android TV qui réunit Plex, YouTube et tes applis

Tes films, tes abonnements et la météo sur un seul écran. Sans publicité ni pistage.

![Android TV 14+](https://img.shields.io/badge/Android_TV-14+-A9C8FF?style=flat-square&logo=android&logoColor=white&labelColor=101018)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-A9C8FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=101018)
![Compose for TV](https://img.shields.io/badge/Compose_for_TV-1.1-A9C8FF?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=101018)
![Version](https://img.shields.io/badge/version-0.1.0-A9C8FF?style=flat-square&labelColor=101018)

<!-- TODO : remplacer LIEN_DU_STORE par l'adresse de la fiche, et « bientôt disponible » par « disponible ». -->
[![Google Play : bientôt disponible](https://img.shields.io/badge/Google_Play-bientôt_disponible-101018?style=for-the-badge&logo=googleplay&logoColor=A9C8FF)](LIEN_DU_STORE)

[Fonctionnalités](#fonctionnalités) ·
[Architecture](#architecture) ·
[Environnement local](#environnement-local) ·
[Vie privée](#vie-privée) ·
[Site web](https://yourwebsquad.com/fr/apps/catapultv/)

</div>

---

CatapulTV remplace l'accueil Google TV par une page que tu composes toi-même. Chaque rangée correspond à une source : une bibliothèque Plex, une playlist YouTube, tes applis. Le fond, le titre et la description suivent l'élément sélectionné.

## Fonctionnalités

| | |
|---|---|
| **Accueil immersif** | Le fond reprend l'image et les couleurs de l'élément sélectionné. Le logo du titre, le résumé, les acteurs et les notes (IMDb, Rotten Tomatoes, TMDB) s'affichent avec lui. |
| **Rangées à la carte** | Ajoute, retire et réordonne les rangées Plex et YouTube. Les éléments se chargent au fil du défilement. |
| **Plex** | Films et séries : ajouts récents, en cours ou bibliothèque complète, y compris sur les serveurs partagés par tes amis. Les éléments vus et la progression sont indiqués. OK ouvre la fiche dans Plex. |
| **YouTube** | Abonnements, tendances au Canada, vidéos aimées et playlists. OK ouvre la vidéo dans YouTube. |
| **Applis** | Les applis de ton choix, dans ton ordre, toujours sur la première rangée. |
| **Météo** | Conditions, prévisions et alertes d'Environnement Canada pour 844 villes, avec une page détaillée. |
| **Touche Home** | Un appui court ouvre CatapulTV, un appui long ouvre le panneau rapide de Google TV. CatapulTV peut aussi s'ouvrir à l'allumage de la télé. |
| **Accueil guidé** | Au premier lancement, une étape par écran. Si l'appli Plex ou YouTube manque, il propose de l'installer avant de connecter le compte. Plex, YouTube et la météo sont facultatifs. |
| **Sauvegarde et synchro** | Retrouve tes réglages après une réinstallation ou partage-les entre tes télés, par ton propre Google Drive. |

## Architecture

L'application tient dans un seul module Gradle, `:app`, écrit en Kotlin avec Jetpack Compose for TV. Il n'y a pas de serveur CatapulTV : la télé parle directement à Plex, à Google et à Environnement Canada.

```mermaid
flowchart TB
    subgraph SYS["Système Android"]
        HBS["HomeButtonService<br/>touche Home, démarrage"]
        MA["MainActivity"]
    end

    subgraph UI["ui/ · Compose for TV"]
        HS["HomeScreen<br/>choisit l'écran affiché"]
        ROWUI["Backdrop · Hero · MediaRow"]
        TB["TopBar · WeatherScreen"]
        MENU["Réglages · éditeurs · accueil guidé"]
    end

    subgraph DATA["data/ · état et sources"]
        HR["HomeRows<br/>comptes et liste des rangées"]
        RS["RowState<br/>pagination d'une rangée"]
        SRC{{"RowSource<br/>loadPage(offset, limit)"}}
        APPS["AppsSource"]
        PLEX["PlexSource"]
        YT["YouTubeSource"]
        WR["WeatherRepository"]
        SYNC["SettingsSync<br/>sauvegarde, synchro"]
        PREFS[("SharedPreferences<br/>réglages et jetons")]
    end

    subgraph EXT["Services externes"]
        PLEXAPI["plex.tv et serveurs Plex"]
        GAPI["YouTube Data API et flux RSS"]
        EC["api.weather.gc.ca"]
        DRIVE["Google Drive de l'utilisateur"]
    end

    HBS --> MA --> HS
    HS --> ROWUI & TB & MENU
    HS --> HR
    HS --> SYNC
    HR --> RS --> SRC
    HR <--> PREFS
    SRC --> APPS & PLEX & YT
    PLEX --> PLEXAPI
    YT --> GAPI
    TB --> WR --> EC
    SYNC --> DRIVE
```

### Les pièces principales

**`RowSource`, le contrat commun.** Plex, YouTube et les applis installées implémentent la même interface d'une seule méthode. L'interface graphique affiche des `MediaItem` sans savoir d'où ils viennent.

```kotlin
fun interface RowSource {
    /** Renvoie jusqu'à [limit] éléments à partir de [offset]. Liste vide = fin de la source. */
    suspend fun loadPage(offset: Int, limit: Int): List<MediaItem>
}
```

**`RowState`, la pagination.** Une rangée charge 10 éléments, puis 10 de plus quand la sélection arrive à 5 éléments de la fin. Des cartes squelettes occupent la place pendant le chargement. Une rangée vide ou en erreur est masquée, et les autres continuent de fonctionner.

**`RowSpec`, la configuration.** Chaque rangée choisie est décrite par une petite valeur enregistrée en JSON sur la télé. `HomeRows` la transforme en rangée affichable.

**`HomeScreen`, la navigation.** Il n'y a ni bibliothèque de navigation, ni injection de dépendances. Des classes d'état observables (`HomeRows`, `OnboardingState`) indiquent quel écran montrer, et `HomeScreen` l'affiche.

**`HomeButtonService`, la touche Home.** Ce service d'accessibilité intercepte la touche. Si l'accueil Google TV apparaît malgré tout, il rouvre CatapulTV par-dessus. Le lanceur d'origine n'est jamais modifié ni désactivé.

### Ajouter une source

1. Implémente `RowSource` dans un nouveau dossier de `data/`.
2. Ajoute une variante à `RowSpec`, avec sa lecture et son écriture en JSON.
3. Associe cette variante à ta source dans `HomeRows`.
4. Propose-la dans `RowsEditor`, pour qu'on puisse la choisir.

### Organisation du code

```text
app/src/
├── main/
│   ├── assets/cities.tsv          Villes d'Environnement Canada
│   ├── java/com/catapultv/
│   │   ├── MainActivity.kt        Point d'entrée
│   │   ├── HomeButtonService.kt   Touche Home et ouverture au démarrage
│   │   ├── data/                  Modèles, rangées, applis, météo, réglages
│   │   │   ├── plex/              Connexion, API et rangées Plex
│   │   │   ├── youtube/           Connexion Google, API et rangées YouTube
│   │   │   └── sync/              Sauvegarde et synchro des réglages
│   │   └── ui/                    Écrans et composants Compose
│   └── res/                       Icônes, bannière, textes système
└── test/                          Tests unitaires, exécutés sans télé
```

### Choix techniques

| Domaine | Choix |
|---|---|
| Interface | Compose for TV (`tv-material` 1.1.0), Compose BOM 2026.08.00 |
| Images | Coil 3, et Palette pour les couleurs du fond |
| Réseau | `HttpURLConnection`, coroutines et `org.json` |
| Stockage | `SharedPreferences`, privées à l'application |
| Connexion aux comptes | Par code, à saisir sur un téléphone ou un ordinateur |
| Build | Gradle 9.4.1 (wrapper), Android Gradle Plugin 9.2.1, R8 |
| Android | `minSdk` 34, `targetSdk` et `compileSdk` 37 |

**Performances.** Les puces des télés sont modestes : le fond est donc calculé une fois, hors affichage, puis gardé en bitmap. Évite les calques hors écran et les dégradés plein écran animés. Les mesures et leurs causes sont dans [docs/PROGRESS.md](docs/PROGRESS.md).

**Style.** Interface sombre et neutre, colorée par les images, avec un seul accent : le bleu glacier `#A9C8FF`. Tous les angles sont droits. Les composants `tv-material` sont arrondis par défaut : donne-leur `RectangleShape`.

## Environnement local

### Prérequis

- **Android Studio**, ou un JDK 17 ou plus récent avec le SDK Android
- La **plateforme Android 37**, à installer depuis le SDK Manager
- **adb**, fourni avec les Platform Tools du SDK
- Une **télé sous Android TV ou Google TV 14** ou plus récent, ou un émulateur Android TV

Gradle n'est pas à installer : le wrapper s'en charge.

### 1. Récupérer le projet

```bash
git clone https://github.com/andre-the-giant/CatapulTV.git
cd CatapulTV
```

En ligne de commande sur Mac, utilise le Java d'Android Studio :

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### 2. Créer `local.properties`

Place ce fichier à la racine du projet. Git l'ignore : ne le commite jamais.

```properties
sdk.dir=/Users/TON_NOM/Library/Android/sdk

# Facultatif : nécessaire seulement pour YouTube
youtube.clientId=TON_ID.apps.googleusercontent.com
youtube.clientSecret=TON_SECRET
```

Sans identifiants Google, l'application compile et fonctionne. Seules les fonctions liées au compte Google sont désactivées. Plex et la météo ne demandent aucune clé.

<details>
<summary><b>Créer les identifiants Google</b></summary>

<br>

Dans la [console Google Cloud](https://console.cloud.google.com) :

1. Crée un projet, puis active **YouTube Data API v3**. Pour la sauvegarde des réglages, active aussi **Google Drive API**.
2. Configure l'écran de consentement en mode **Externe**, avec l'accès `youtube.readonly`, et `drive.file` pour la sauvegarde. L'appli demande ces deux accès séparément : Google refuse de les accorder ensemble.
3. Publie l'application en production. En mode Test, Google déconnecte les comptes tous les 7 jours.
4. Crée un client OAuth de type **TV et appareils à saisie limitée**.
5. Copie l'identifiant et le secret dans `local.properties`, puis recompile.

Tant que Google n'a pas validé ton projet, un avertissement s'affiche à la connexion. Choisis **Paramètres avancés**, puis l'accès à ton application.

</details>

### 3. Compiler et tester

```bash
./gradlew testDebugUnitTest   # tests unitaires, sans télé
./gradlew assembleRelease     # version optimisée
```

L'APK se trouve dans `app/build/outputs/apk/release/app-release.apk`.

> [!IMPORTANT]
> Utilise la version **release** sur une vraie télé. La version debug tourne presque sans optimisations : environ 600 ms par image, contre 30 ms en release. Réserve-la au débogage.

> [!NOTE]
> La version release est signée pour l'instant avec la clé debug de ta machine. Il faudra une vraie clé de signature avant toute publication.

### 4. Installer sur la télé

Active les options pour les développeurs et le débogage réseau sur la télé. Si elle propose plutôt le **débogage sans fil**, jumelle-la une première fois avec `adb pair ADRESSE_IP:PORT CODE`.

Le script `tv` trouve ensuite les télés allumées sur le réseau, sans avoir à chercher leur port :

```bash
./tv list                          # voir les télés et leur IP
./tv 192.168.0.10                  # installer sur une télé
./tv 192.168.0.10 192.168.0.11     # sur plusieurs
./tv all                           # sur toutes celles de la liste
```

Il compile la version release, l'installe, la précompile et l'ouvre. Il prévient aussi si le service de la touche Home est désactivé. S'il n'y a qu'une télé, `./tv` suffit.

<details>
<summary>Installer à la main, sans le script</summary>

```bash
# Se connecter (débogage sans fil : remplacer 5555 par le port affiché sur la télé)
adb connect ADRESSE_IP:5555

# Installer
adb install -r app/build/outputs/apk/release/app-release.apk

# Précompiler : sans cette étape, l'application est lente après chaque installation
adb shell cmd package compile -m speed -f com.yourwebsquad.catapultv

# Lancer
adb shell am start -n com.yourwebsquad.catapultv/com.catapultv.MainActivity
```

</details>

L'accueil guidé t'aide ensuite à activer le service d'accessibilité de la touche Home. Certaines télés le désactivent à chaque réinstallation : si la touche ne répond plus, réactive-le dans les réglages d'accessibilité.

> [!WARNING]
> Ne désactive jamais le lanceur Google TV par adb : la télé peut planter. CatapulTV n'en a pas besoin.

### Dépannage

| Symptôme | Solution |
|---|---|
| `SDK location not found` | Vérifie `sdk.dir` dans `local.properties`. |
| `No route to host`, alors que la télé répond au ping | Lance `adb kill-server && adb start-server`, puis reconnecte-toi. |
| « Compte YouTube » est grisé | Ajoute les identifiants Google dans `local.properties`, puis recompile. |
| Navigation saccadée | Installe la version release, puis refais la précompilation. |
| Comprendre une erreur | Lance `adb logcat -s CatapulTV`. |

## Vie privée

- Il n'y a ni publicité, ni statistiques d'utilisation, ni serveur CatapulTV.
- Les jetons de connexion restent sur la télé, dans le stockage privé de l'application.
- L'accès à YouTube est en lecture seule.
- La sauvegarde est facultative. Elle n'accède qu'aux fichiers créés par CatapulTV dans ton Drive et ne contient aucun jeton.

Consulte la [politique de confidentialité](https://yourwebsquad.com/fr/apps/confidentialite/#catapultv).

## Documentation

- [roadmap.md](roadmap.md) : les idées et les décisions de conception
- [docs/PROGRESS.md](docs/PROGRESS.md) : l'avancement, les détails techniques et les pièges connus

---

<div align="center">

Conçu à Kingston, en Ontario, par **[Your Web Squad](https://yourwebsquad.com)**.

<sub>CatapulTV n'est affilié ni à Plex, ni à Google, ni à YouTube, ni à Environnement Canada. Les marques citées appartiennent à leurs propriétaires.</sub>

</div>
