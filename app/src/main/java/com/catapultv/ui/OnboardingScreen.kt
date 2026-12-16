package com.catapultv.ui

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.catapultv.R
import com.catapultv.data.City
import com.catapultv.data.CityStore
import com.catapultv.data.HomeRows
import com.catapultv.data.OnboardingState
import com.catapultv.data.PLEX_PACKAGE
import com.catapultv.data.YOUTUBE_PACKAGE
import com.catapultv.data.appInstalled
import com.catapultv.data.openStore
import com.catapultv.data.sync.SettingsSync
import com.catapultv.data.sync.SyncStatus
import com.catapultv.data.OnboardingStep
import com.catapultv.data.Provinces
import com.catapultv.data.Weather
import com.catapultv.data.WeatherRepository
import com.catapultv.data.homeServiceEnabled
import com.catapultv.data.loadCities
import com.catapultv.data.searchCities
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

private const val STUDIO_URL = "https://yourwebsquad.com"

/**
 * Accueil guidé du premier lancement, un écran par étape (voir [OnboardingStep]). Retour revient à l'étape
 * précédente. [launch] lance une action longue (connexion, choix des applis ou des rangées) : ses écrans
 * s'affichent à la place de celui-ci, et Retour sur un écran de connexion l'annule.
 */
@Composable
fun OnboardingScreen(
    state: OnboardingState,
    homeRows: HomeRows,
    cityStore: CityStore,
    sync: SettingsSync,
    launch: (suspend () -> Unit) -> Unit,
    onLeave: () -> Unit, // Retour à la première étape, quand l'accueil guidé a été rouvert depuis les réglages
) {
    BackHandler { if (state.back()) onLeave() }
    when (state.step) {
        OnboardingStep.HOME_KEY -> HomeKeyStep(state)
        OnboardingStep.PRIVACY -> PrivacyStep(state)
        OnboardingStep.BACKUP -> BackupStep(state, homeRows, sync, launch)
        OnboardingStep.CITY -> if (state.confirmingCity) CityConfirmStep(state, cityStore) else CityStep(state, cityStore)
        OnboardingStep.PLEX -> AppFirst(
            state, "Plex", PLEX_PACKAGE,
            "L'appli Plex n'est pas sur cette télé. C'est elle qui lit tes films et séries quand tu en choisis un sur l'accueil.",
        ) { PlexStep(state, homeRows, launch) }
        OnboardingStep.YOUTUBE -> if (!homeRows.youtube.configured) YouTubeStep(state, homeRows, launch) else AppFirst(
            state, "YouTube", YOUTUBE_PACKAGE,
            "L'appli YouTube n'est pas sur cette télé. C'est elle qui lit les vidéos quand tu en choisis une sur l'accueil.",
        ) { YouTubeStep(state, homeRows, launch) }
        OnboardingStep.APPS -> StepFrame(
            state, "Applis de l'accueil",
            listOf(
                "La première rangée de l'accueil ouvre tes applis d'un seul OK.",
                "Choisis celles que tu veux y voir (Netflix, Prime Video, YouTube, Plex…) et leur ordre.",
            ),
            buttons = listOf(
                "Choisir les applis" to { launch { homeRows.editApps(); state.next() } },
            ),
        )
        OnboardingStep.END -> EndStep(state)
    }
}

/**
 * L'appli d'abord, le compte ensuite : tant que l'appli [name] manque, on propose de l'installer. Dès qu'elle est là
 * (ou si l'on continue sans elle), [account] s'affiche.
 */
@Composable
private fun AppFirst(
    state: OnboardingState, name: String, packageName: String, why: String, account: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Revérifié chaque seconde : l'installation se fait dans le Play Store.
    val installed by produceState(appInstalled(context, packageName)) {
        while (true) {
            value = appInstalled(context, packageName)
            delay(1_000)
        }
    }
    LaunchedEffect(installed) { if (installed) state.withoutApp = false }
    if (installed || state.withoutApp) { account(); return }
    var noStore by remember { mutableStateOf(false) }
    StepFrame(
        state, "Installe d'abord $name",
        listOf(why, "Le Play Store va s'ouvrir sur sa fiche : choisis Installer, puis reviens ici avec Retour. Ensuite, on jumellera ton compte."),
        buttons = listOf(
            "Installer $name" to { noStore = !openStore(context, packageName) },
            "Continuer sans l'installer" to { state.withoutApp = true },
        ),
        note = if (noStore) "Le Play Store ne s'ouvre pas sur cette télé. Installe $name autrement, ou continue sans."
        else "Dès que $name est installé, cet écran passe à la suite tout seul.",
    )
}

/** Compte Plex : jumelage, puis choix des rangées. */
@Composable
private fun PlexStep(state: OnboardingState, homeRows: HomeRows, launch: (suspend () -> Unit) -> Unit) {
    if (homeRows.plexConnected) StepFrame(
        state, "Plex",
        listOf("Ton compte Plex est connecté.", "Tu peux choisir les rangées Plex à afficher sur l'accueil."),
        buttons = listOf(
            "Choisir les rangées" to { launch { homeRows.editRows(); state.next() } },
            "Continuer" to state::next,
        ),
    ) else StepFrame(
        state, "Plex",
        listOf(
            "Jumelle ton compte Plex pour voir sur l'accueil tes films et séries, et ceux des serveurs partagés avec toi.",
            "Un code va s'afficher : saisis-le sur plex.tv/link avec ton téléphone. Ensuite, tu choisiras les rangées.",
        ),
        buttons = listOf(
            "Jumeler mon compte Plex" to { launch { homeRows.loginPlex(); state.next() } },
            "Passer" to state::next,
        ),
        note = "Tu pourras le faire plus tard dans Réglages > Compte Plex.",
    )
}

/** Compte Google pour YouTube : jumelage, puis choix des rangées. */
@Composable
private fun YouTubeStep(state: OnboardingState, homeRows: HomeRows, launch: (suspend () -> Unit) -> Unit) {
    when {
        !homeRows.youtube.configured -> StepFrame(
            state, "Google / YouTube",
            listOf("Cette version de CatapulTV n'a pas d'identifiants Google : YouTube n'est pas disponible."),
            buttons = listOf("Continuer" to state::next),
        )
        homeRows.youtube.connected -> StepFrame(
            state, "Google / YouTube",
            listOf(
                "Ton compte Google est connecté${homeRows.youtube.accountName?.let { " ($it)" } ?: ""}.",
                "Tu peux choisir les rangées YouTube à afficher sur l'accueil.",
            ),
            buttons = listOf(
                "Choisir les rangées" to { launch { homeRows.editRows(); state.next() } },
                "Continuer" to state::next,
            ),
        )
        else -> StepFrame(
            state, "Google / YouTube",
            listOf(
                "Jumelle ton compte Google pour voir sur l'accueil tes abonnements, tes playlists, " +
                    "tes vidéos aimées et les tendances au Canada.",
                "Accès en lecture seule : CatapulTV ne peut rien publier ni modifier. Un code va s'afficher, " +
                    "à saisir sur google.com/device avec ton téléphone.",
            ),
            buttons = listOf(
                "Jumeler mon compte Google" to { launch { homeRows.loginYouTube(); state.next() } },
                "Passer" to state::next,
            ),
            note = "Tu pourras le faire plus tard dans Réglages > Compte YouTube.",
        )
    }
}

/** Sauvegarde dans Google Drive : c'est là qu'on cherche une installation antérieure (écran `RestoreScreen`). */
@Composable
private fun BackupStep(
    state: OnboardingState, homeRows: HomeRows, sync: SettingsSync, launch: (suspend () -> Unit) -> Unit,
) {
    val failed = sync.status as? SyncStatus.Failed
    when {
        !homeRows.youtube.configured -> StepFrame(
            state, "Sauvegarde", listOf("Cette version de CatapulTV n'a pas d'identifiants Google : pas de sauvegarde."),
            buttons = listOf("Continuer" to state::next),
        )
        sync.connected && sync.status is SyncStatus.Working -> StepFrame(
            state, "Sauvegarde", listOf("Recherche d'une installation antérieure…"),
            buttons = listOf("Continuer sans attendre" to state::next),
        )
        sync.connected && failed != null -> StepFrame(
            state, "Sauvegarde", listOf("${failed.message}.", "Tu peux réessayer, ou continuer : CatapulTV réessaiera plus tard."),
            buttons = listOf("Réessayer" to { launch { sync.sync() } }, "Continuer" to state::next),
        )
        sync.connected -> StepFrame(
            state, "Sauvegarde",
            listOf("Google Drive est connecté : les réglages de cette télé seront sauvegardés automatiquement."),
            buttons = listOf(
                "Continuer" to state::next,
                "Reprendre une sauvegarde" to { launch { sync.openOffer() } },
            ),
        )
        else -> StepFrame(
            state, "As-tu déjà utilisé CatapulTV ?",
            listOf(
                "Connecte Google Drive pour retrouver les réglages d'une installation antérieure ou d'une autre télé. " +
                    "Si c'est la première fois, tes réglages y seront sauvegardés.",
                "CatapulTV les garde dans un dossier « CatapulTV » de ton Google Drive et ne voit que ce dossier. " +
                    "YouTube se connecte à part, un peu plus loin.",
            ),
            buttons = listOf(
                "Connecter Google Drive" to { launch { if (homeRows.loginDrive()) sync.afterLogin() } },
                "Passer" to state::next,
            ),
            note = "Tu pourras le faire plus tard dans Réglages > Sauvegarde et télés.",
        )
    }
}

// --- Cadre commun ---

/**
 * Un écran d'étape : « Étape n sur 7 », titre, paragraphes, puis les boutons (le premier a le focus).
 * [extra] s'affiche entre le texte et les boutons.
 */
@Composable
private fun StepFrame(
    state: OnboardingState,
    title: String,
    paragraphs: List<String>,
    buttons: List<Pair<String, () -> Unit>>,
    note: String? = null,
    titleSize: TextUnit = 34.sp,
    lead: @Composable ColumnScope.() -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val firstButton = remember(state.step) { FocusRequester() }
    RequestInitialFocus(firstButton)
    StepColumn(state, title, titleSize) {
        lead()
        paragraphs.forEach {
            Text(it, fontSize = 20.sp, color = Color.White, lineHeight = 28.sp)
            Spacer(Modifier.height(12.dp))
        }
        extra()
        Spacer(Modifier.height(20.dp))
        StepButtons(buttons, firstButton)
        note?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, fontSize = 15.sp, color = TextSecondary)
        }
    }
}

/** Fond, marges, « Étape n sur 7 » et titre ; le contenu en dessous, sur une colonne lisible. */
@Composable
private fun StepColumn(
    state: OnboardingState,
    title: String,
    titleSize: TextUnit = 34.sp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().menuBackground()
            .padding(horizontal = Safe.horizontal + 40.dp, vertical = Safe.vertical + 24.dp)
    ) {
        StepProgress(state)
        Spacer(Modifier.height(20.dp))
        Text(title, fontSize = titleSize, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.width(720.dp), content = content)
    }
}

/** « Étape 3 sur 7 » et une barre de petits carrés (faits en couleur d'accent). */
@Composable
private fun StepProgress(state: OnboardingState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(state.stepCount) { i ->
            Box(
                Modifier.size(width = 28.dp, height = 4.dp)
                    .background(if (i < state.stepNumber) Accent else Divider)
            )
            Spacer(Modifier.width(6.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("Étape ${state.stepNumber} sur ${state.stepCount}", fontSize = 15.sp, color = TextSecondary)
    }
}

@Composable
private fun StepButtons(buttons: List<Pair<String, () -> Unit>>, firstButton: FocusRequester) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        buttons.forEachIndexed { i, (label, action) ->
            ActionButton(label, action, if (i == 0) Modifier.focusRequester(firstButton) else Modifier)
        }
    }
}

// --- 1. Réglages Android ---

/** Touche Home : le seul réglage Android dont CatapulTV a besoin (son service d'accessibilité). */
@Composable
private fun HomeKeyStep(state: OnboardingState) {
    val context = LocalContext.current
    // Revérifié chaque seconde : on revient des réglages Android avec Retour.
    val enabled by produceState(homeServiceEnabled(context)) {
        while (true) {
            value = homeServiceEnabled(context)
            delay(1_000)
        }
    }
    // Premier écran de l'appli : d'abord la bienvenue en grand, puis ce qu'on règle (télécommande + touche Home).
    StepFrame(
        state, "Bienvenue dans CatapulTV",
        listOf(
            "Sur cette télé, la touche Home de la télécommande ouvre l'accueil Google TV. Pour qu'elle ouvre " +
                "CatapulTV à la place, active le service d'accessibilité « CatapulTV — touche Home ».",
            "Ce service ne lit rien à l'écran : il réagit seulement à la touche Home et à l'ouverture de " +
                "l'accueil Google TV. C'est le seul réglage de la télé dont l'appli a besoin.",
        ),
        titleSize = 48.sp,
        lead = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MenuIconView(MenuIcon.REMOTE, Accent, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Text("Commençons par régler la touche Home", fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White)
            }
            Spacer(Modifier.height(16.dp))
        },
        buttons = if (enabled) listOf("Continuer" to state::next)
        else listOf(
            "Ouvrir les réglages d'accessibilité" to fun() {
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
            },
            "Plus tard" to state::next,
        ),
        note = if (enabled) "Retour ou Home pour quitter l'accueil guidé.".takeIf { state.reopened } else "Dans les réglages : CatapulTV — touche Home > Activer, puis Retour pour revenir ici.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(if (enabled) Accent else AlertRed))
            Spacer(Modifier.width(10.dp))
            Text(
                if (enabled) "Activé : la touche Home ramène CatapulTV." else "Pas encore activé.",
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) Accent else Color.White,
            )
        }
    }
}

// --- 2. Vie privée ---

@Composable
private fun PrivacyStep(state: OnboardingState) {
    StepFrame(
        state, "Vie privée",
        listOf(
            "CatapulTV respecte ta vie privée : il ne traque absolument rien. Aucune statistique, aucune publicité, " +
                "aucun compte chez nous.",
            "Tes connexions Plex et Google restent sur cette télé, nulle part ailleurs. L'appli parle directement " +
                "à Plex, à Google et à Environnement Canada, sans intermédiaire.",
        ),
        buttons = listOf("Continuer" to state::next),
    )
}

// --- 3. Ville de la météo ---

/** On écrit sa ville (clavier de la télé), puis « Rechercher » mène à la confirmation. */
@Composable
private fun CityStep(state: OnboardingState, cityStore: CityStore) {
    val context = LocalContext.current
    val currentName = remember(cityStore.cityId) {
        cityStore.cityId?.let { id -> loadCities(context).firstOrNull { it.id == id }?.name }
    }
    // Ville déjà choisie : son nom est proposé (une fois, à l'arrivée sur l'étape).
    LaunchedEffect(Unit) { if (state.cityQuery.isEmpty() && currentName != null) state.cityQuery = currentName }
    val field = remember { FocusRequester() }
    RequestInitialFocus(field)
    var fieldFocused by remember { mutableStateOf(false) }
    val search = { if (state.cityQuery.isNotBlank()) state.confirmingCity = true }

    StepColumn(state, "Ville de la météo") {
        Text(
            "Écris le nom de ta ville. La météo d'Environnement Canada s'affichera en haut de l'accueil.",
            fontSize = 20.sp, color = Color.White, lineHeight = 28.sp,
        )
        Spacer(Modifier.height(18.dp))
        BasicTextField(
            value = state.cityQuery,
            onValueChange = { state.cityQuery = it.take(60) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 26.sp, color = Color.White),
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }, onDone = { search() }),
            modifier = Modifier.width(520.dp).focusRequester(field)
                .onFocusChanged { fieldFocused = it.isFocused }
                .background(Panel)
                .border(BorderStroke(2.dp, if (fieldFocused) Color.White else Divider), RectangleShape)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(22.dp))
        StepButtons(
            listOf("Rechercher" to search, "Pas de météo" to { cityStore.set(null); state.next() }),
            remember { FocusRequester() },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Sans ville, la barre du haut n'affiche pas la météo. Modifiable plus tard dans Réglages > Ville de la météo.",
            fontSize = 15.sp, color = TextSecondary,
        )
    }
}

/**
 * Confirmation : les villes qui correspondent (avec leur province) ; la météo de celle qui a le focus se charge
 * à droite. OK la choisit. Aucune ville trouvée : on le dit, et on propose de corriger.
 */
@Composable
private fun CityConfirmStep(state: OnboardingState, cityStore: CityStore) {
    val context = LocalContext.current
    val matches = remember(state.cityQuery) { searchCities(loadCities(context), state.cityQuery) }
    if (matches.isEmpty()) {
        StepFrame(
            state, "Ville introuvable",
            listOf(
                "Aucune ville d'Environnement Canada ne s'appelle « ${state.cityQuery.trim()} ».",
                "Vérifie l'orthographe, ou essaie la grande ville la plus proche.",
            ),
            buttons = listOf(
                "Corriger" to { state.confirmingCity = false },
                "Pas de météo" to { cityStore.set(null); state.confirmingCity = false; state.next() },
            ),
        )
        return
    }
    var focused by remember(matches) { mutableStateOf(matches.first()) }
    val firstMatch = remember(matches) { FocusRequester() }
    RequestInitialFocus(firstMatch)
    StepColumn(state, "Confirme ta ville") {
        Text(
            if (matches.size == 1) "OK pour choisir cette ville. Retour pour corriger."
            else "Plusieurs villes correspondent : OK sur la bonne. Retour pour corriger.",
            fontSize = 20.sp, color = Color.White,
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.height(300.dp)) {
            LazyColumn(
                Modifier.width(330.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
            ) {
                itemsIndexed(matches, key = { _, city -> city.id }) { i, city ->
                    CityChoice(
                        city = city,
                        onFocused = { focused = city },
                        onClick = { cityStore.set(city); state.confirmingCity = false; state.next() },
                        modifier = if (i == 0) Modifier.focusRequester(firstMatch) else Modifier,
                    )
                }
            }
            Spacer(Modifier.width(28.dp))
            WeatherPreview(focused)
        }
    }
}

@Composable
private fun CityChoice(city: City, onFocused: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
    ActionSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(58.dp).onFocusChanged { if (it.isFocused) onFocused() },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
            Text(city.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Provinces[city.province] ?: city.province, fontSize = 14.sp)
        }
    }
}

/** Météo de la ville qui a le focus : elle prouve que la ville est la bonne (et que la météo répond). */
@Composable
private fun WeatherPreview(city: City) {
    val weather by produceState<Result<Weather>?>(null, city.id) {
        value = null
        delay(250) // on ne charge pas chaque ville survolée en descendant vite
        value = runCatching { WeatherRepository.load(city.id) }
    }
    Column(Modifier.fillMaxHeight().width(340.dp).background(Panel).padding(20.dp)) {
        Text("Météo · ${city.name}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(12.dp))
        val result = weather
        when {
            result == null -> Text("Chargement…", fontSize = 17.sp, color = TextSecondary)
            result.isFailure -> Text(
                "Météo introuvable pour cette ville en ce moment.", fontSize = 17.sp, color = TextSecondary,
            )
            else -> {
                val w = result.getOrThrow()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(w.now.icon, Color.White, 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(w.now.temperature.degrees(), fontSize = 36.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                if (w.now.condition.isNotBlank()) Text(w.now.condition, fontSize = 16.sp, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    w.days.forEach { day ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(day.name, fontSize = 13.sp, color = TextSecondary)
                            WeatherIcon(day.icon, Color.White, 22.dp)
                            Text(day.high.degrees(), fontSize = 13.sp, color = Color.White)
                        }
                    }
                }
                if (w.alerts.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlertMark()
                        Spacer(Modifier.width(8.dp))
                        Text(w.alerts.first().name, fontSize = 14.sp, color = Color.White, maxLines = 2)
                    }
                }
            }
        }
    }
}

// --- 7. Fin ---

@Composable
private fun EndStep(state: OnboardingState) {
    StepFrame(
        state, "C'est prêt !",
        listOf(
            "Bon visionnement ! Tout se règle plus tard avec ⚙ en haut de l'accueil.",
            "CatapulTV est fait avec soin par Your Web Squad, un petit studio de développement de Kingston, " +
                "en Ontario (Canada).",
        ),
        buttons = listOf("Ouvrir l'accueil" to state::finish),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            QrCode(STUDIO_URL, 120.dp)
            Spacer(Modifier.width(24.dp))
            Column {
                Image(
                    painterResource(R.drawable.yws_logo), contentDescription = "Your Web Squad",
                    modifier = Modifier.width(260.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(STUDIO_URL.removePrefix("https://"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                Text("Scanne le code avec ton téléphone pour visiter notre site.", fontSize = 15.sp, color = TextSecondary)
            }
        }
    }
}

/** Code QR de [text], noir sur blanc, pixels nets. */
@Composable
internal fun QrCode(text: String, size: Dp) {
    val bitmap = remember(text) {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix[i % matrix.width, i / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(bitmap, contentDescription = null, modifier = Modifier.size(size), filterQuality = FilterQuality.None)
}
