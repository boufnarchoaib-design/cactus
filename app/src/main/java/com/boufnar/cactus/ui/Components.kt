package com.boufnar.cactus.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boufnar.cactus.R
import com.boufnar.cactus.SiteIcons
import com.boufnar.cactus.TabPreview
import com.boufnar.cactus.engine.TabInfo

const val AUTHOR = "ch-b-dev"

/** Opens Android's list of apps to share [url] with. */
fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    context.startActivity(Intent.createChooser(send, null))
}

/** The app's icon as it looks on the home screen. */
@Composable
fun AppIcon(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)), contentAlignment = Alignment.Center) {
        // Launchers cut the outer part of the layers off too
        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(size * 1.5f))
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f))
    }
}

/** What a list shows while there is nothing in it. */
@Composable
fun EmptyState(@DrawableRes icon: Int, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 72.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

/** A small labelled button. */
@Composable
fun PillButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick)
            .height(44.dp)
            .padding(start = 14.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** How much of the bottom of a screen the floating bars cover. Lists scroll that much further. */
val LocalBottomSpace = staticCompositionLocalOf { 0.dp }

/** The same color each time for the same site. */
private fun siteColor(url: String): Color =
    Color.hsl(((displayHost(url).hashCode() % 360) + 360f) % 360f, 0.45f, 0.36f)

private fun siteLetter(name: String): String =
    name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"

val LocalSiteIcons = staticCompositionLocalOf<SiteIcons?> { null }

/** The logo of a site on a white circle. Until the site was visited, it is the first letter of [name]. */
@Composable
fun SiteBadge(url: String, size: Dp = 40.dp, name: String = displayHost(url)) {
    val icon = LocalSiteIcons.current?.get(url)
    if (icon != null) {
        Box(
            Modifier.size(size).background(Color.White, CircleShape).border(1.dp, Color.Black.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(icon, null, Modifier.size(size * 0.58f), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
        }
        return
    }
    Box(
        Modifier.size(size).background(siteColor(url), CircleShape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(siteLetter(name), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Medium)
    }
}

/** The app's name, or the title of a screen, with buttons on the right. */
@Composable
fun TopBar(title: String, @DrawableRes icon: Int? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.padding(end = 8.dp).size(28.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String, onOpen: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen))
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        if (onOpen != null) Icon(painterResource(R.drawable.ic_open), null, Modifier.padding(start = 6.dp).size(18.dp))
    }
}

/** One of several choices. The chosen one is filled. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (selected) colors.onSurface else colors.surfaceContainerHighest)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) colors.surface else colors.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

/** The picture of a page, or its site's color and logo when there is none. */
@Composable
fun PagePicture(url: String, preview: TabPreview?, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (url.isEmpty()) MaterialTheme.colorScheme.surfaceContainerHigh else siteColor(url)),
        contentAlignment = Alignment.Center
    ) {
        when {
            url.isEmpty() -> Icon(
                painterResource(R.drawable.ic_cactus), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary
            )
            preview != null && preview.url == url ->
                Image(preview.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            LocalSiteIcons.current?.get(url) != null -> SiteBadge(url, 80.dp)
            else -> Text(
                siteLetter(displayHost(url)), Modifier.clearAndSetSemantics { },
                color = Color.White.copy(alpha = 0.85f), fontSize = 56.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

/** An open tab as a large picture with its name below. */
@Composable
fun TabCard(tab: TabInfo, preview: TabPreview?, current: Boolean, onClick: () -> Unit, onClose: () -> Unit, onGroup: (() -> Unit)? = null) {
    val url = if (tab.isStartPage) "" else tab.url
    val title = if (tab.isStartPage) stringResource(if (tab.isPrivate) R.string.new_private_tab else R.string.new_tab) else tab.title.ifBlank { displayHost(url) }
    Column(
        Modifier
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .selectable(current, role = Role.Button, onClick = onClick)
    ) {
        PagePicture(
            url, preview,
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(
                    if (current) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                    else Modifier
                )
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (url.isNotEmpty()) SiteBadge(url)
            Column(Modifier.weight(1f).padding(start = if (url.isEmpty()) 6.dp else 0.dp)) {
                Text(
                    title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium
                )
                if (url.isNotEmpty()) {
                    Text(
                        displayHost(url), maxLines = 1, overflow = TextOverflow.StartEllipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (onGroup != null) IconAction(R.drawable.ic_group, stringResource(R.string.move_to_group), onGroup)
            IconAction(R.drawable.ic_close, stringResource(R.string.close_tab), onClose)
        }
    }
}
