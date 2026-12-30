package com.boufnar.cactus.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.boufnar.cactus.BrowserViewModel
import com.boufnar.cactus.R
import com.boufnar.cactus.TabPreview
import com.boufnar.cactus.engine.BrowserState
import com.boufnar.cactus.engine.TabGroup
import com.boufnar.cactus.engine.TabInfo

private val groupColors = listOf(
    Color(0xFF2EAD5B), Color(0xFF3B82F6), Color(0xFF9B5DE5), Color(0xFFE5484D), Color(0xFFE58A00), Color(0xFF0FA3A3)
)

private fun colorOf(group: TabGroup) = groupColors[group.color.mod(groupColors.size)]

/** One row of the list: a tab, or the title of [group] when [tab] is null. */
internal data class TabItem(val tab: TabInfo?, val group: TabGroup?)

/** Puts the tabs of a group together, where its first tab is. Only groups in [open] show their tabs. */
internal fun tabItems(tabs: List<TabInfo>, groups: List<TabGroup>, open: Set<Long>): List<TabItem> = buildList {
    val done = mutableSetOf<Long>()
    for (tab in tabs) {
        val group = groups.find { it.id == tab.groupId }
        if (group == null) {
            add(TabItem(tab, null))
        } else if (done.add(group.id)) {
            add(TabItem(null, group))
            if (group.id in open) tabs.filter { it.groupId == group.id }.forEach { add(TabItem(it, group)) }
        }
    }
}

/** [onLeave] shows the current tab. */
@Composable
fun TabsScreen(
    viewModel: BrowserViewModel,
    state: BrowserState,
    showPrivate: Boolean,
    onShowPrivate: (Boolean) -> Unit,
    onOpen: (Screen) -> Unit,
    onLeave: () -> Unit
) {
    val engine = viewModel.engine
    val tabs = state.tabs.filter { it.isPrivate == showPrivate }
    var closing by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<TabInfo?>(null) }
    var editing by remember { mutableStateOf<TabGroup?>(null) }
    // A group that just got a tab, to be scrolled to
    var changed by remember { mutableStateOf<Long?>(null) }
    var open by remember { mutableStateOf(setOfNotNull(state.current?.groupId)) }

    if (closing) {
        AlertDialog(
            onDismissRequest = { closing = false },
            title = { Text(stringResource(if (showPrivate) R.string.close_all_private_question else R.string.close_all_question)) },
            text = { Text(pluralStringResource(R.plurals.open_tabs, tabs.size, tabs.size)) },
            confirmButton = {
                TextButton({
                    closing = false
                    viewModel.closeAll(showPrivate)
                    onLeave()
                }) { Text(stringResource(R.string.close_all_tabs)) }
            },
            dismissButton = { TextButton({ closing = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    moving?.let { tab ->
        MoveDialog(
            tab,
            groups = state.groups.filter { group -> tabs.any { it.groupId == group.id } },
            onMove = { group ->
                moving = null
                engine.setGroup(tab.id, group)
                if (group != null) open = open + group.id
                changed = group?.id
            },
            onCreate = { name, color ->
                moving = null
                val group = engine.newGroup(name, color)
                engine.setGroup(tab.id, group)
                open = open + group.id
                changed = group.id
            },
            onClose = { moving = null }
        )
    }
    editing?.let { group ->
        EditDialog(
            title = R.string.edit_group,
            name = group.name,
            color = group.color,
            onSave = { name, color ->
                editing = null
                engine.changeGroup(group.copy(name = name, color = color))
            },
            onClose = { editing = null }
        ) {
            TextButton({
                editing = null
                engine.removeGroup(group.id)
            }) { Text(stringResource(R.string.ungroup)) }
            TextButton({
                editing = null
                viewModel.closeGroup(group)
            }) { Text(stringResource(R.string.close_group)) }
        }
    }

    Surface(Modifier.fillMaxSize()) { Column(Modifier.topInsets()) {
        TopBar(stringResource(R.string.tabs)) {
            if (tabs.size > 1) TextButton({ closing = true }) { Text(stringResource(R.string.close_all_tabs)) }
            IconAction(R.drawable.ic_add, stringResource(if (showPrivate) R.string.new_private_tab else R.string.new_tab), {
                engine.newTab(isPrivate = showPrivate)
                onLeave()
            })
            IconAction(R.drawable.ic_download, stringResource(R.string.downloads), { onOpen(Screen.DOWNLOADS) })
        }
        if (engine.canBePrivate) {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(stringResource(R.string.normal_tabs), !showPrivate) { onShowPrivate(false) }
                Chip(stringResource(R.string.private_tabs), showPrivate) { onShowPrivate(true) }
            }
        }
        if (tabs.isEmpty()) {
            if (showPrivate) EmptyState(R.drawable.ic_private, stringResource(R.string.no_private_tabs))
            else EmptyState(R.drawable.ic_cactus, stringResource(R.string.no_tabs))
        }
        val rows = tabItems(tabs, state.groups, open)
        // Each kind of tabs keeps its own place in the list
        key(showPrivate) {
            val current = remember { rows.indexOfFirst { it.tab?.id == state.currentId }.coerceAtLeast(0) }
            val grid = rememberLazyGridState(current)
            LaunchedEffect(changed, rows) {
                val index = rows.indexOfFirst { it.tab == null && it.group?.id == changed }
                if (changed == null || index < 0) return@LaunchedEffect
                grid.animateScrollToItem(index)
                changed = null
            }
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), grid,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = LocalBottomSpace.current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    rows,
                    key = { row -> row.tab?.let { "tab ${it.id}" } ?: "group ${row.group?.id}" },
                    span = { row -> GridItemSpan(if (row.tab == null) maxLineSpan else 1) }
                ) { row ->
                    val tab = row.tab
                    val group = row.group
                    if (tab != null) {
                        SwipeToDismissBox(
                            state = rememberSwipeToDismissBoxState(),
                            backgroundContent = {},
                            modifier = Modifier.animateItem(),
                            onDismiss = { viewModel.closeTab(tab.id) }
                        ) {
                            TabTile(
                                tab, viewModel.previews[tab.id], tab.id == state.currentId, group?.let(::colorOf),
                                onClick = {
                                    engine.select(tab.id)
                                    onLeave()
                                },
                                onClose = { viewModel.closeTab(tab.id) },
                                onGroup = { moving = tab }
                            )
                        }
                    } else if (group != null) {
                        GroupHeader(
                            Modifier.animateItem(), group,
                            count = tabs.count { it.groupId == group.id },
                            open = group.id in open,
                            onToggle = { open = if (group.id in open) open - group.id else open + group.id },
                            onNewTab = {
                                engine.newTab(isPrivate = showPrivate, group = group)
                                onLeave()
                            },
                            onEdit = { editing = group }
                        )
                    }
                }
            }
        }
    } }
}

/** An open tab in the grid: its name above its picture. Tabs of a group have its [groupColor]. */
@Composable
private fun TabTile(
    tab: TabInfo, preview: TabPreview?, current: Boolean, groupColor: Color?,
    onClick: () -> Unit, onClose: () -> Unit, onGroup: () -> Unit
) {
    val url = if (tab.isStartPage) "" else tab.url
    val title = if (tab.isStartPage) stringResource(if (tab.isPrivate) R.string.new_private_tab else R.string.new_tab) else tab.title.ifBlank { displayHost(url) }
    val shape = RoundedCornerShape(20.dp)
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        Modifier
            .clip(shape)
            .background(groupColor?.copy(alpha = 0.35f)?.compositeOver(background) ?: background)
            .then(if (current) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .selectable(current, role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (url.isNotEmpty()) SiteBadge(url, 24.dp)
            Text(
                title, Modifier.weight(1f).padding(start = if (url.isEmpty()) 2.dp else 8.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium
            )
            IconAction(R.drawable.ic_close, stringResource(R.string.close_tab), onClose)
        }
        Box {
            PagePicture(url, preview, Modifier.fillMaxWidth().aspectRatio(1f))
            Box(Modifier.align(Alignment.BottomEnd).size(48.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape))
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    IconAction(R.drawable.ic_group, stringResource(R.string.move_to_group), onGroup)
                }
            }
        }
    }
}

@Composable
private fun groupName(group: TabGroup) = group.name.ifBlank { stringResource(R.string.unnamed_group) }

@Composable
private fun GroupHeader(
    modifier: Modifier, group: TabGroup, count: Int, open: Boolean,
    onToggle: () -> Unit, onNewTab: () -> Unit, onEdit: () -> Unit
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "turn")
    val stateText = stringResource(if (open) R.string.expanded else R.string.collapsed)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = stateText }
            .heightIn(min = 64.dp)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(16.dp).background(colorOf(group), CircleShape))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                groupName(group), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
            )
            Text(
                pluralStringResource(R.plurals.open_tabs, count, count),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
            )
        }
        IconAction(R.drawable.ic_add, stringResource(R.string.new_tab_in_group), onNewTab)
        IconAction(R.drawable.ic_more, stringResource(R.string.edit_group), onEdit)
        Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 4.dp, end = 16.dp).size(22.dp).rotate(turn))
    }
}

/** Chooses the group of a tab. */
@Composable
private fun MoveDialog(
    tab: TabInfo, groups: List<TabGroup>, onMove: (TabGroup?) -> Unit, onCreate: (String, Int) -> Unit, onClose: () -> Unit
) {
    // With nothing to choose from, a new group is the only possible answer
    var creating by remember { mutableStateOf(groups.isEmpty()) }
    if (creating) {
        EditDialog(R.string.new_group, "", groups.size, onCreate, onClose)
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.move_to_group)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                for (group in groups) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(group.id == tab.groupId, role = Role.RadioButton) { onMove(group) }
                            .background(
                                if (group.id == tab.groupId) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
                            )
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(16.dp).background(colorOf(group), CircleShape))
                        Text(groupName(group), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TextButton({ creating = true }) { Text(stringResource(R.string.new_group)) }
                if (tab.groupId != null) TextButton({ onMove(null) }) { Text(stringResource(R.string.leave_group)) }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }
    )
}

/** The name and color of a new or existing group. */
@Composable
private fun EditDialog(
    title: Int, name: String, color: Int, onSave: (String, Int) -> Unit, onClose: () -> Unit, more: @Composable () -> Unit = {}
) {
    var newName by remember { mutableStateOf(name) }
    var newColor by remember { mutableIntStateOf(color.mod(groupColors.size)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    newName, { newName = it.take(40) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.group_name)) }, singleLine = true, shape = RoundedCornerShape(16.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    groupColors.forEachIndexed { index, value ->
                        val description = stringResource(R.string.color_number, index + 1)
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .selectable(index == newColor, role = Role.RadioButton) { newColor = index }
                                .then(
                                    if (index == newColor) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .padding(6.dp)
                                .background(value, CircleShape)
                                .semantics { contentDescription = description }
                        )
                    }
                }
                more()
            }
        },
        confirmButton = { TextButton({ onSave(newName.trim(), newColor) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }
    )
}
