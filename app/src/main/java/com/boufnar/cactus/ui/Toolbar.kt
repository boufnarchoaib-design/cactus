package com.boufnar.cactus.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.net.toUri
import com.boufnar.cactus.R
import com.boufnar.cactus.engine.TabInfo
import com.boufnar.cactus.glass.Springs

/** The height of the navigation bar, of the address bar and of the space around them. */
val NAV_HEIGHT = 66.dp
val ADDRESS_HEIGHT = 52.dp
val BAR_GAP = 8.dp
private val SEARCH_BUTTON = 56.dp

private class NavItem(val screen: Screen?, @param:DrawableRes val icon: Int, @param:StringRes val text: Int)

private val navItems = listOf(
    NavItem(null, R.drawable.ic_home, R.string.home),
    NavItem(Screen.ADDRESS, R.drawable.ic_search, R.string.search),
    NavItem(Screen.YOU, R.drawable.ic_you, R.string.you)
)

/**
 * The main places of the app. When [collapsed], it shrinks into a round search button at the end of its place.
 * [glass] gets the corner size. [onHome] is separate, because home is an empty tab and not a screen.
 */
@Composable
fun NavBar(
    collapsed: Boolean,
    glass: @Composable Modifier.(Dp) -> Modifier,
    screen: Screen,
    atHome: Boolean,
    onHome: () -> Unit,
    onOpen: (Screen) -> Unit
) {
    val shrink by animateFloatAsState(if (collapsed) 1f else 0f, Springs.calm(), label = "shrink")
    BoxWithConstraints(Modifier.fillMaxWidth().height(NAV_HEIGHT), Alignment.BottomEnd) {
        val full = maxWidth
        val height = lerp(NAV_HEIGHT, SEARCH_BUTTON, shrink)
        Box(Modifier.width(lerp(full, SEARCH_BUTTON, shrink)).height(height).glass(height / 2)) {
            // The places fade out first, and stay where they are while the glass closes over them
            if (shrink < 0.4f) {
                NavItems(
                    Modifier
                        .wrapContentWidth(Alignment.End, unbounded = true)
                        .width(full)
                        .graphicsLayer { alpha = 1f - shrink / 0.4f },
                    enabled = !collapsed, screen, atHome, onHome, onOpen
                )
            } else {
                val name = stringResource(R.string.search)
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = ((shrink - 0.4f) / 0.3f).coerceIn(0f, 1f) }
                        .clickable(enabled = collapsed, role = Role.Button) { onOpen(Screen.ADDRESS) }
                        .semantics { contentDescription = name },
                    Alignment.Center
                ) {
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(26.dp), MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun NavItems(
    modifier: Modifier, enabled: Boolean, screen: Screen, atHome: Boolean, onHome: () -> Unit, onOpen: (Screen) -> Unit
) {
    val selected = navItems.indexOfFirst { if (it.screen == null) atHome else it.screen == screen }
    var lastSelected by remember { mutableIntStateOf(0) }
    if (selected >= 0) lastSelected = selected
    val position by animateFloatAsState(lastSelected.toFloat(), Springs.lively(), label = "position")
    val strength by animateFloatAsState(if (selected >= 0) 1f else 0f, Springs.calm(), label = "strength")
    val glow = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Taps between the buttons must not reach the page
    Row(
        modifier
            .fillMaxWidth()
            .height(NAV_HEIGHT)
            .pointerInput(Unit) { detectTapGestures { } }
            .drawBehind {
                val inner = size.width - 12.dp.toPx()
                val along = 6.dp.toPx() + inner * (position + 0.5f) / navItems.size
                drawCircle(
                    glow, radius = (size.height / 2 - 3.dp.toPx()) * strength,
                    center = Offset(if (rtl) size.width - along else along, size.height / 2)
                )
            }
            .padding(horizontal = 6.dp)
            .selectableGroup()
    ) {
        navItems.forEachIndexed { index, item ->
            val color by animateColorAsState(
                if (index == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                label = "color"
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = index == selected, enabled = enabled, interactionSource = null, indication = null, role = Role.Tab
                    ) { if (item.screen == null) onHome() else onOpen(item.screen) },
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(painterResource(item.icon), null, Modifier.size(26.dp), tint = color)
                Text(
                    stringResource(item.text), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/** Opens the tabs, and shows how many there are. */
@Composable
fun TabsButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val name = stringResource(R.string.tabs)
    val description = pluralStringResource(R.plurals.open_tabs, count, count)
    IconButton(onClick, modifier.semantics {
        contentDescription = name
        stateDescription = description
    }) { TabCount(count, LocalContentColor.current) }
}

@Composable
private fun TabCount(count: Int, color: Color) {
    Box(
        Modifier
            .padding(2.dp)
            .size(22.dp)
            .border(2.dp, color, RoundedCornerShape(7.dp))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "∞" else count.toString(), color = color,
            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center
        )
    }
}

/** The controls of the page on screen. */
@Composable
fun AddressBar(
    modifier: Modifier,
    tab: TabInfo,
    canGoBack: Boolean,
    blockingHere: Boolean,
    onShield: () -> Unit,
    onAddress: () -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    tabCount: Int,
    onTabs: () -> Unit,
    onMenu: () -> Unit
) {
    // Leaves more room for the name of the site
    val narrow = Modifier.width(40.dp)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(modifier.fillMaxWidth().height(ADDRESS_HEIGHT).pointerInput(Unit) { detectTapGestures { } }) {
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, enabled = canGoBack, narrow)
                Row(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClick = onAddress).padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tab.isPrivate) Icon(painterResource(R.drawable.ic_private), stringResource(R.string.private_tab), Modifier.size(20.dp))
                    if (tab.committed || tab.error != null) {
                        Icon(
                            painterResource(if (tab.isSecure) R.drawable.ic_lock else R.drawable.ic_warning),
                            stringResource(if (tab.isSecure) R.string.secure else R.string.not_secure),
                            Modifier.size(18.dp)
                        )
                    }
                    // The end of the name is what tells a real site from a fake one
                    Text(
                        displayHost(tab.url), maxLines = 1, overflow = TextOverflow.StartEllipsis,
                        fontWeight = FontWeight.Medium
                    )
                }
                ShieldButton(tab.blocked, blockingHere, onShield)
                if (tab.loading) IconAction(R.drawable.ic_close, stringResource(R.string.stop), onStop, modifier = narrow)
                else IconAction(R.drawable.ic_reload, stringResource(R.string.reload), onReload, modifier = narrow)
                TabsButton(tabCount, onTabs, narrow)
                IconAction(R.drawable.ic_more, stringResource(R.string.menu), onMenu, modifier = narrow)
            }
            if (tab.loading) {
                LinearProgressIndicator(
                    { tab.progress / 100f },
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).height(3.dp),
                    trackColor = Color.Transparent
                )
            }
        }
    }
}

@Composable
private fun ShieldButton(blocked: Int, on: Boolean, onClick: () -> Unit) {
    val description =
        if (on) pluralStringResource(R.plurals.requests_blocked, blocked, blocked)
        else stringResource(R.string.blocking_off_here)
    Row(
        Modifier
            .height(48.dp)
            .widthIn(min = 40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(if (on) R.drawable.ic_shield else R.drawable.ic_shield_off), null, Modifier.size(20.dp))
        if (on && blocked > 0) {
            Text(if (blocked > 999) "999+" else blocked.toString(), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Downloads and tabs, for the top of the main screens. */
@Composable
fun TopActions(tabCount: Int, onOpen: (Screen) -> Unit) {
    IconAction(R.drawable.ic_download, stringResource(R.string.downloads), { onOpen(Screen.DOWNLOADS) })
    TabsButton(tabCount, { onOpen(Screen.TABS) })
}

@Composable
fun IconAction(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier
) {
    IconButton(onClick, modifier, enabled) { Icon(painterResource(icon), description) }
}

/** The site's name, without "www.". */
fun displayHost(url: String): String =
    url.toUri().host?.removePrefix("www.")?.ifEmpty { null } ?: url.take(100)
