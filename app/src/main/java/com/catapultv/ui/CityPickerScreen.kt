package com.catapultv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.City
import com.catapultv.data.Provinces
import com.catapultv.data.loadCities

/**
 * Ville de la météo : provinces à gauche (la liste des villes suit la province sélectionnée),
 * villes à droite, OK choisit. En tête des provinces, « Aucune ville » retire la météo. Retour ferme sans changer.
 */
@Composable
fun CityPickerScreen(currentId: String?, onPick: (City?) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val cities = remember { loadCities(context).groupBy { it.province } }
    val current = remember { cities.values.flatten().firstOrNull { it.id == currentId } }
    var province by remember { mutableStateOf(current?.province ?: "on") }
    val cityList = rememberLazyListState()
    val currentFocus = remember { FocusRequester() } // ville actuelle, ou « Aucune ville » s'il n'y en a pas
    BackHandler(onBack = onClose)

    // Liste des villes défilée jusqu'à la ville actuelle si elle est dans cette province, sinon en haut.
    LaunchedEffect(province) {
        cityList.scrollToItem(cities[province]?.indexOfFirst { it.id == currentId }?.coerceAtLeast(0) ?: 0)
    }
    // Focus initial sur la ville actuelle.
    LaunchedEffect(Unit) {
        repeat(60) {
            withFrameNanos { }
            if (runCatching { currentFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }

    Column(
        Modifier.fillMaxSize().background(ScreenBackground)
            .padding(horizontal = Safe.horizontal, vertical = Safe.vertical + 8.dp)
    ) {
        Text("Ville de la météo", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            "Actuelle : ${current?.name ?: "aucune"}. Choisis la province, puis la ville. Retour pour annuler.",
            fontSize = 14.sp, color = TextSecondary,
        )
        Spacer(Modifier.height(20.dp))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.width(300.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item(key = "none") {
                    ListEntry(
                        text = "Aucune ville (pas de météo)",
                        selected = current == null,
                        onClick = { onPick(null) },
                        modifier = if (current == null) Modifier.focusRequester(currentFocus) else Modifier,
                    )
                }
                Provinces.forEach { (code, name) ->
                    item(key = code) {
                        ListEntry(
                            text = name,
                            selected = code == province,
                            onClick = {},
                            onFocused = { province = code },
                        )
                    }
                }
            }
            Spacer(Modifier.width(28.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Divider))
            Spacer(Modifier.width(28.dp))
            LazyColumn(
                state = cityList,
                modifier = Modifier.width(420.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                itemsIndexed(cities[province].orEmpty(), key = { _, city -> city.id }) { _, city ->
                    ListEntry(
                        text = city.name,
                        selected = city.id == currentId,
                        onClick = { onPick(city) },
                        modifier = if (city.id == current?.id) Modifier.focusRequester(currentFocus) else Modifier,
                    )
                }
            }
        }
    }
}

/** Une ligne de liste : ambre si c'est le choix actuel, blanche quand elle a le focus. */
@Composable
private fun ListEntry(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(42.dp).onFocusChanged { if (it.isFocused) onFocused() },
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Panel, contentColor = if (selected) Accent else Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            pressedContainerColor = Accent, pressedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
