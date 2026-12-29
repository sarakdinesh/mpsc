package com.universalremote.features.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.universalremote.core.database.catalog.BrandHitRow
import com.universalremote.core.database.user.DeviceSummary
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.ui.IconBadge
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.SectionTitle
import com.universalremote.core.ui.icon

@Composable
fun HomeRoute(
    onOpenRemote: (Long) -> Unit,
    onAdd: (DeviceCategory?, Int?) -> Unit,
    onConnections: () -> Unit,
    onSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(state, viewModel::search, onOpenRemote, onAdd, onConnections, onSettings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    onSearch: (String) -> Unit,
    onOpenRemote: (Long) -> Unit,
    onAdd: (DeviceCategory?, Int?) -> Unit,
    onConnections: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(Icons.Rounded.SettingsRemote, Modifier.size(40.dp))
                        Text("Universal Remote", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { onAdd(null, null) }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text("Add remote", Modifier.padding(start = 12.dp))
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            wide("search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onSearch,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search remotes, brands or models") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (state.query.isEmpty()) null else {
                        { IconButton(onClick = { onSearch("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") } }
                    },
                    singleLine = true,
                    shape = CircleShape,
                )
            }
            if (state.query.isNotBlank()) {
                searchResults(state, onOpenRemote, onAdd)
            } else {
                overview(state, onOpenRemote, onAdd, onConnections)
            }
        }
    }
}

private fun LazyGridScope.overview(
    state: HomeState,
    onOpenRemote: (Long) -> Unit,
    onAdd: (DeviceCategory?, Int?) -> Unit,
    onConnections: () -> Unit,
) {
    wide("connection") { ConnectionCard(state.connection, onConnections) }

    if (state.recent.isNotEmpty()) {
        wide("recent title") { SectionTitle("Recently used", Modifier.padding(top = 12.dp)) }
        items(state.recent, key = { "recent ${it.id}" }) { DeviceCard(it, showRoom = true) { onOpenRemote(it.id) } }
    }
    state.rooms.forEach { (room, devices) ->
        wide("room $room") { SectionTitle(room.ifEmpty { "My remotes" }, Modifier.padding(top = 12.dp)) }
        items(devices, key = { "device ${it.id}" }) { DeviceCard(it, showRoom = false) { onOpenRemote(it.id) } }
    }
    if (state.loaded && state.rooms.isEmpty()) {
        wide("empty") {
            Text(
                "Pick what you want to control to set up your first remote.",
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    wide("categories title") { SectionTitle("Add by type", Modifier.padding(top = 12.dp)) }
    items(state.categories, key = { "category ${it.name}" }) { category ->
        Surface(
            onClick = { onAdd(category, null) },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(category.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(category.displayName, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

private fun LazyGridScope.searchResults(
    state: HomeState,
    onOpenRemote: (Long) -> Unit,
    onAdd: (DeviceCategory?, Int?) -> Unit,
) {
    if (state.matchingDevices.isNotEmpty()) {
        wide("matches title") { SectionTitle("My remotes") }
        items(state.matchingDevices, key = { "match ${it.id}" }) { DeviceCard(it, showRoom = true) { onOpenRemote(it.id) } }
    }
    if (state.catalogHits.isNotEmpty()) {
        wide("hits title") { SectionTitle("Add a new remote") }
        state.catalogHits.forEach { hit -> wide("hit ${hit.id} ${hit.category}") { CatalogHit(hit) { onAdd(hit.category, hit.id) } } }
    }
    if (state.matchingDevices.isEmpty() && state.catalogHits.isEmpty()) {
        wide("no results") {
            Text(
                "No match. If your brand isn't listed, choose Add remote and try codes from other brands.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun CatalogHit(hit: BrandHitRow, onClick: () -> Unit) = InfoRow(
    title = "${hit.name} ${hit.category.displayName}",
    subtitle = if (hit.profiles == 1) "1 remote" else "${hit.profiles} remotes",
    icon = hit.category.icon,
    onClick = onClick,
)

@Composable
private fun ConnectionCard(status: ConnectionStatus, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ready = status != ConnectionStatus.NONE
    InfoRow(
        title = when (status) {
            ConnectionStatus.BUILT_IN -> "Phone IR blaster ready"
            ConnectionStatus.BRIDGE -> "Using a Wi-Fi IR bridge"
            ConnectionStatus.NONE -> "This phone can't send infrared"
        },
        subtitle = if (ready) "See everything this phone can connect to" else "Android TVs work over Wi-Fi. Other devices need a Wi-Fi IR bridge.",
        icon = when (status) {
            ConnectionStatus.BUILT_IN -> Icons.Rounded.CheckCircle
            ConnectionStatus.BRIDGE -> Icons.Rounded.Sensors
            ConnectionStatus.NONE -> Icons.Rounded.WarningAmber
        },
        iconContainer = if (ready) colors.primaryContainer else colors.tertiaryContainer,
        iconContent = if (ready) colors.onPrimaryContainer else colors.onTertiaryContainer,
        onClick = onClick,
    )
}

@Composable
private fun DeviceCard(device: DeviceSummary, showRoom: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(device.category.icon)
            Column {
                Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = if (showRoom) device.room.ifEmpty { device.category.displayName } else device.category.displayName
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
