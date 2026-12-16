package com.catapultv.ui

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.catapultv.data.sync.SettingsSync
import kotlinx.coroutines.delay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.catapultv.data.CityStore
import com.catapultv.data.HomeRows
import com.catapultv.data.MediaItem
import com.catapultv.data.OnboardingState
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Hauteur de la zone des rangées : une rangée complète + le haut de la suivante. */
/** Hauteur d'une rangée (affiches + marges), pour que la dernière puisse se caler en haut. */
private val RowHeight = 190.dp

/** Zone des rangées, en bas de l'écran : une rangée complète + juste le haut de la suivante. */
private val RowsAreaHeight = RowHeight + 36.dp

/** Sous les highlights, on ne voit que le haut de la rangée suivante, fondu dans le fond. */
private val HighlightsPeek = 42.dp

/** Ce que les highlights, plus hauts qu'une rangée, prennent sur la vitrine : la colonne monte d'autant. */
private val HighlightsLift = HighlightsRowHeight + HighlightsPeek - RowsAreaHeight

/** Hauteur de la colonne des rangées : descendue (autres rangées), son bas dépasse simplement de l'écran. */
private val RowsListHeight = RowsAreaHeight + HighlightsLift

private const val SYNC_EVERY_MS = 5 * 60_000L

/** Au lancement, la sélection attend les highlights au plus ce temps-là ; ensuite, elle va sur la rangée suivante. */
private const val HIGHLIGHTS_WAIT_MS = 6_000L

/** Page affichée à la place de l'accueil : réglages, ville de la météo, page Météo. */
private enum class SettingsPage { NONE, MAIN, CITY, BACKUP, WEATHER }

/** La colonne des rangées ne défile jamais toute seule vers l'élément sélectionné : c'est nous qui la calons. */
private val NoAutoScroll = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

/**
 * L'accueil façon Plex : fond plein écran de l'élément sélectionné, vitrine en haut,
 * rangées en bas (une par source), barre du haut qui s'estompe quand on descend.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    homePresses: Int = 0,
    homeRows: HomeRows = LocalContext.current.let { context -> remember { HomeRows(context) } },
) {
    val context = LocalContext.current
    LaunchedEffect(homeRows) { homeRows.run() }
    // Portée qui survit à l'écran « Mes rangées » (déclarée avant le retour anticipé ci-dessous).
    val scope = rememberCoroutineScope()
    val cityStore = remember { CityStore(context) }
    val onboarding = remember { OnboardingState(context) }
    // Réglages ouverts (OK sur ⚙), et la sous-page « Ville de la météo ».
    var settings by remember { mutableStateOf(SettingsPage.NONE) }
    var actionJob by remember { mutableStateOf<Job?>(null) } // connexion en cours : Retour l'annule
    val launchAction = { action: suspend () -> Unit -> actionJob = scope.launch { action() } }
    var settingsEntry by remember { mutableIntStateOf(0) } // dernière entrée sélectionnée dans les réglages
    val sync = remember { SettingsSync(context, homeRows, cityStore) }
    // Sauvegarde et synchro : à chaque retour sur l'accueil (donc après chaque changement), puis toutes les 5 minutes,
    // seulement quand CatapulTV est à l'écran. Sans Drive connecté, `sync` ne fait rien.
    val homeVisible = settings == SettingsPage.NONE && !onboarding.active && homeRows.editor == null &&
        homeRows.appsEditor == null && homeRows.editorLoading == null && homeRows.googleLogin == null
    LaunchedEffect(homeVisible) {
        val activity = context as? ComponentActivity
        if (homeVisible && activity != null) activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { sync.sync(); delay(SYNC_EVERY_MS) }
        }
    }
    // Home pendant l'accueil guidé rouvert depuis les réglages : retour à l'accueil. Un choix de rangées ou d'applis
    // en cours n'est pas perdu : on le finit d'abord.
    LaunchedEffect(homePresses) {
        if (homePresses > 0 && homeRows.editor == null && homeRows.appsEditor == null && onboarding.leave()) actionJob?.cancel()
    }
    // Retour pendant une connexion ou un chargement : on revient à l'écran d'où l'on vient (accueil guidé ou réglages).
    val cancelLogin = {
        actionJob?.cancel()
        if (!onboarding.active) settings = SettingsPage.MAIN
    }
    // Écrans de réglage à la place de l'accueil (choix des rangées, des applis, connexions).
    homeRows.editorLoading?.let { (title, message) -> EditorLoadingScreen(title, message, cancelLogin); return }
    homeRows.editor?.let { RowsEditorScreen(it); return }
    homeRows.appsEditor?.let { AppsEditorScreen(it); return }
    homeRows.plexLogin?.let { DeviceLoginScreen("Connexion à Plex", it, PlexLoginHint, cancelLogin); return }
    homeRows.googleLogin?.let {
        if (it.forDrive) DeviceLoginScreen("Connexion à Google Drive", it, DriveLoginHint, cancelLogin)
        else DeviceLoginScreen("Connexion à YouTube", it, YouTubeLoginHint, cancelLogin)
        return
    }
    // Une installation antérieure a été trouvée dans Drive : la proposer avant tout le reste.
    sync.offer?.let { found ->
        RestoreScreen(sync, found, firstTime = onboarding.active, launchAction) { restored ->
            if (onboarding.active) onboarding.afterBackup(restored)
        }
        return
    }
    // Premier lancement : accueil guidé à la place de l'accueil.
    if (onboarding.active) {
        OnboardingScreen(onboarding, homeRows, cityStore, sync, launchAction, onLeave = { settings = SettingsPage.MAIN })
        return
    }
    when (settings) {
        SettingsPage.MAIN -> {
            SettingsScreen(
                plexConnected = homeRows.plexConnected,
                canEditRows = homeRows.canEditRows,
                youtube = homeRows.youtube,
                cityId = cityStore.cityId,
                focusedEntry = settingsEntry,
                onEntryFocused = { settingsEntry = it },
                // Une fois le choix fait, l'accueil est refait : on y revient directement.
                onApps = { settings = SettingsPage.NONE; launchAction { homeRows.editApps() } },
                onRows = { settings = SettingsPage.NONE; launchAction { homeRows.editRows() } },
                onPlexLogin = { settings = SettingsPage.NONE; launchAction { homeRows.loginPlex() } },
                onPlexLogout = { homeRows.logoutPlex() },
                onYouTubeLogin = { settings = SettingsPage.NONE; launchAction { homeRows.loginYouTube() } },
                onYouTubeLogout = { homeRows.logoutYouTube() },
                backupValue = backupValue(sync),
                onBackup = { settings = SettingsPage.BACKUP },
                onCity = { settings = SettingsPage.CITY },
                onOnboarding = { settings = SettingsPage.NONE; onboarding.restart() },
                onClose = { settings = SettingsPage.NONE },
            )
            return
        }
        SettingsPage.CITY -> {
            CityPickerScreen(
                currentId = cityStore.cityId,
                onPick = { cityStore.set(it); settings = SettingsPage.MAIN },
                onClose = { settings = SettingsPage.MAIN },
            )
            return
        }
        SettingsPage.BACKUP -> {
            BackupScreen(
                sync, launch = { action -> scope.launch { action() } },
                onConnect = { launchAction { if (homeRows.loginDrive()) sync.afterLogin() } },
                onClose = { settings = SettingsPage.MAIN },
            )
            return
        }
        SettingsPage.WEATHER -> {
            val cityId = cityStore.cityId
            if (cityId != null) {
                WeatherScreen(cityId, onClose = { settings = SettingsPage.NONE })
                return
            }
            settings = SettingsPage.NONE
        }
        SettingsPage.NONE -> Unit
    }
    val rowStates = homeRows.rows
    // Les rangées vides (source vide ou en erreur) sont masquées.
    val visibleRows = rowStates.filterNot { it.isHidden }
    var focusedItem by remember { mutableStateOf<MediaItem?>(null) }
    // Rangée sélectionnée, retenue elle-même (pas sa place) : si une rangée au-dessus disparaît (vide, en erreur),
    // sa place change et l'accueil se recale dessus.
    var focusedRowState by remember { mutableStateOf<RowState?>(null) }
    val focusedRow = visibleRows.indexOf(focusedRowState).coerceAtLeast(0)
    val listState = rememberLazyListState()
    // Une cible de focus par rangée : sa première affiche (pour le focus initial et pour « haut »),
    // et le logo de l'appli (seul élément sélectionnable tant que la rangée charge).
    val entryFocus = remember(rowStates) { rowStates.associateWith { FocusRequester() } }
    val logoFocus = remember(rowStates) { rowStates.associateWith { FocusRequester() } }
    // Défilement horizontal de chaque rangée : « haut » la ramène au début avant de viser sa première affiche
    // (dans une rangée restée défilée à droite, ni l'affiche ni le logo n'existent).
    val rowLists = remember(rowStates) { rowStates.associateWith { LazyListState() } }
    // « Haut » en cours : le filet de sécurité attend, et les appuis répétés aussi.
    var movingUp by remember { mutableStateOf(false) }
    val backdrop = rememberBackdropState()
    // Sens du dernier déplacement, pour les transitions : +1 droite, -1 gauche, 0 changement de rangée.
    var direction by remember { mutableIntStateOf(0) }
    var lastFocus by remember { mutableStateOf(-1 to -1) } // (rangée, élément)
    val horizontalSpec = LocalBringIntoViewSpec.current

    // À chaque nouvelle liste de rangées : on charge la première page de toutes (pour savoir
    // lesquelles sont vides), puis focus sur la première affiche de la première rangée visible.
    LaunchedEffect(rowStates) {
        focusedItem = null
        focusedRowState = null
        lastFocus = -1 to -1
        listState.scrollToItem(0)
        // (Rangées déjà chargées, au retour des réglages : on ne redemande pas de page.)
        rowStates.forEach { if (it.items.isEmpty()) launch { it.loadMore() } }
        // On observe aussi « a-t-elle des éléments » : la rangée elle-même ne change pas quand ils arrivent.
        suspend fun firstReady(candidates: List<RowState>) = snapshotFlow {
            val row = candidates.firstOrNull { !it.isHidden }
            row to (row == null || row.items.isNotEmpty())
        }.first { it.second }.first
        val others = rowStates.filter { it.row.kind != RowKind.HIGHLIGHTS }
        val first = (if (others.size == rowStates.size) null else withTimeoutOrNull(HIGHLIGHTS_WAIT_MS) { firstReady(rowStates) })
            ?: firstReady(others) ?: return@LaunchedEffect
        focusedItem = first.items.first()
        // L'affiche n'existe qu'une fois la rangée composée et mesurée : on réessaie à chaque image.
        repeat(60) {
            withFrameNanos { }
            if (runCatching { entryFocus.getValue(first).requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    // La rangée sélectionnée reste toujours calée en haut de la zone.
    LaunchedEffect(focusedRow) {
        // Un autre défilement (« haut ») peut interrompre celui-ci : sans ce « catch », l'interruption arrêterait
        // aussi le filet de sécurité. Une vraie annulation (rangée changée, écran quitté) passe quand même.
        suspend fun settle() = try {
            listState.animateScrollToItem(focusedRow)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
        }
        settle()
        // Filet de sécurité : si une rangée change de hauteur ou disparaît et décale la sélection hors de sa place
        // (voire sous le bas de l'écran), on la recale dès que plus rien ne défile.
        snapshotFlow {
            Triple(listState.isScrollInProgress || movingUp, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collect { (scrolling, first, offset) ->
            val misplaced = first != focusedRow || offset != 0
            // Tout en bas, la dernière rangée ne peut pas toujours monter jusqu'en haut : on ne force pas.
            val reachable = first > focusedRow || listState.canScrollForward
            if (!scrolling && misplaced && reachable) settle()
        }
    }

    val focusManager = LocalFocusManager.current
    /** Donne le focus à la première affiche de [target] ; si la rangée charge encore (pas d'affiche), à son logo. */
    suspend fun enterRow(target: RowState): Boolean {
        repeat(30) {
            withFrameNanos { }
            val focused = listOfNotNull(entryFocus[target], logoFocus[target]).any {
                runCatching { it.requestFocus() }.getOrDefault(false)
            }
            if (focused) return true
        }
        return false
    }

    val topBarAlpha by animateFloatAsState(if (focusedRow == 0) 1f else 0f, tween(300), label = "topbar")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
      CompositionLocalProvider(LocalBackdrop provides backdrop) {
        // 1. Fond préparé d'avance : dégradé aux couleurs de l'image, image réduite en haut à droite, bas assombri.
        val onHighlights = visibleRows.getOrNull(focusedRow)?.row?.kind == RowKind.HIGHLIGHTS
        // Highlights : le suivant est connu (le diaporama, ou le même sens que le dernier appui).
        val next = visibleRows.getOrNull(focusedRow)?.items.takeIf { onHighlights && !it.isNullOrEmpty() }
            ?.let { it[(lastFocus.second + if (direction < 0) -1 else 1).mod(it.size)] }
        Backdrop(focusedItem, backdrop, direction, next = next)

        // 2. Contenu (barre du haut remontée : demi-marge).
        Column(Modifier.fillMaxSize().padding(top = Safe.vertical / 2)) {
            TopBar(Modifier.padding(horizontal = Safe.horizontal).alpha(topBarAlpha), buttonsFocusable = focusedRow == 0,
                cityId = cityStore.cityId,
                onSettings = { settingsEntry = 0; settings = SettingsPage.MAIN },
                onWeather = { settings = SettingsPage.WEATHER },
            )
            Hero(
                item = focusedItem,
                direction = direction,
                modifier = Modifier.padding(horizontal = Safe.horizontal).padding(top = HeroTopPadding).weight(1f),
                highlights = onHighlights,
                barVisible = focusedRow == 0,
            )
            // Lu seulement au placement : la montée ne recompose et ne remesure rien.
            val lift = animateFloatAsState(if (onHighlights) 1f else 0f, tween(300), label = "lift")
            CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoScroll) {
              Box(
                  Modifier.fillMaxWidth().height(RowsAreaHeight).drawWithContent {
                      drawContent()
                      if (lift.value > 0f) drawBackdropBottom(backdrop, HighlightsPeek.toPx(), lift.value)
                  }
              ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = false,
                    // Marge en bas pour que la dernière rangée, même moins haute qu'une rangée d'affiches (YouTube,
                    // applis), puisse se caler en haut. Sans risque : le défilement est toujours commandé.
                    contentPadding = PaddingValues(bottom = RowsListHeight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .offset { IntOffset(0, (-HighlightsLift.toPx() * lift.value).roundToInt()) }
                        .height(RowsListHeight)
                        // Les rangées coupées en bas s'effacent en dégradé.
                        // « Haut » : la rangée du dessus est hors écran (donc pas encore créée) et la télé
                        // ne la trouve pas toute seule. On remonte la liste puis on lui donne le focus.
                        // « Bas » depuis les highlights : toujours la première appli, pas celle qui est sous le bouton.
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown &&
                                visibleRows.getOrNull(focusedRow)?.row?.kind == RowKind.HIGHLIGHTS
                            ) {
                                val next = visibleRows.getOrNull(focusedRow + 1) ?: return@onPreviewKeyEvent false
                                scope.launch { if (!enterRow(next)) focusManager.moveFocus(FocusDirection.Down) }
                                return@onPreviewKeyEvent true
                            }
                            if (ev.type != KeyEventType.KeyDown || ev.key != Key.DirectionUp || focusedRow == 0)
                                return@onPreviewKeyEvent false
                            val target = visibleRows.getOrNull(focusedRow - 1) ?: return@onPreviewKeyEvent false
                            if (movingUp) return@onPreviewKeyEvent true
                            val targetIndex = focusedRow - 1
                            movingUp = true // avant le saut, sinon le filet de sécurité l'annule
                            scope.launch {
                                try {
                                    listState.scrollToItem(targetIndex)
                                    // « request » : n'attend rien. `scrollToItem` attendrait pour toujours dans la rangée
                                    // des highlights, qui n'a pas de défilement, et « haut » resterait bloqué.
                                    rowLists[target]?.requestScrollToItem(0)
                                    enterRow(target)
                                } finally {
                                    movingUp = false
                                }
                            }
                            true
                        },
                ) {
                    itemsIndexed(visibleRows, key = { _, state -> System.identityHashCode(state) }) { index, state ->
                        // Aperçu de la rangée suivante atténué (ModulateAlpha : sans calque, presque gratuit).
                        val dimmed = Modifier.graphicsLayer {
                            alpha = when {
                                index == focusedRow -> 1f
                                // Sous les highlights, la rangée suivante se fond déjà dans le bas de l'écran.
                                onHighlights && index == focusedRow + 1 -> 0.8f
                                else -> 0.35f
                            }
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        if (state.row.kind == RowKind.HIGHLIGHTS) HighlightsRow(
                            state = state,
                            modifier = dimmed,
                            onItemShown = { item, i, step ->
                                direction = step
                                lastFocus = index to i
                                focusedItem = item
                                prefetchAround(context, state.items, i, step)
                            },
                            onRowFocused = { focusedRowState = state },
                            focusRequester = entryFocus.getValue(state),
                        ) else MediaRow(
                            state = state,
                            modifier = dimmed,
                            horizontalSpec = horizontalSpec,
                            onItemFocused = { item, i ->
                                direction = if (lastFocus.first == index) (i - lastFocus.second).coerceIn(-1, 1) else 0
                                lastFocus = index to i
                                focusedItem = item
                                prefetchAround(context, state.items, i, direction)
                            },
                            onRowFocused = { focusedRowState = state },
                            firstItemFocusRequester = entryFocus[state],
                            rowList = rowLists.getValue(state),
                            logoFocusRequester = logoFocus[state],
                        )
                    }
                }
              }
            }
        }
      }
    }
}

/**
 * Précharge les logos et images de fond des voisins (les deux suivants dans le sens où l'on va, et le précédent) :
 * en avançant normalement, ils sont déjà là quand on arrive dessus.
 */
private fun prefetchAround(context: Context, items: List<MediaItem>, index: Int, direction: Int) {
    val step = if (direction == 0) 1 else direction
    val loader = SingletonImageLoader.get(context)
    listOf(index + step, index + 2 * step, index - step).mapNotNull(items::getOrNull).forEach { item ->
        item.logoUrl?.let { loader.enqueue(ImageRequest.Builder(context).data(it).build()) }
        // Image de fond : sur le disque seulement (le fond la relit et la prépare quand on arrive dessus).
        item.backdropUrl?.let {
            loader.enqueue(ImageRequest.Builder(context).data(it).memoryCachePolicy(CachePolicy.DISABLED).build())
        }
    }
}
