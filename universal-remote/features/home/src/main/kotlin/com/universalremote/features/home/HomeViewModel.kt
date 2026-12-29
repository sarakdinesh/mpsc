package com.universalremote.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.catalog.BrandHitRow
import com.universalremote.core.database.catalog.CatalogRepository
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.DeviceSummary
import com.universalremote.core.hardware.BuiltInIrTransmitter
import com.universalremote.core.model.DeviceCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

enum class ConnectionStatus { BUILT_IN, BRIDGE, NONE }

data class HomeState(
    val loaded: Boolean = false,
    val query: String = "",
    val connection: ConnectionStatus = ConnectionStatus.NONE,
    val recent: List<DeviceSummary> = emptyList(),
    /** Devices by room; those without a room come last under an empty name. */
    val rooms: List<Pair<String, List<DeviceSummary>>> = emptyList(),
    val categories: List<DeviceCategory> = emptyList(),
    val matchingDevices: List<DeviceSummary> = emptyList(),
    val catalogHits: List<BrandHitRow> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    devices: DeviceRepository,
    catalog: CatalogRepository,
    builtIn: BuiltInIrTransmitter,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val state = combine(
        devices.devices,
        devices.bridges,
        query,
        query.mapLatest { catalog.search(it) },
        flow { emit(catalog.categories().map { it.category }) },
    ) { all, bridges, query, hits, categories ->
        HomeState(
            loaded = true,
            query = query,
            connection = when {
                builtIn.isAvailable -> ConnectionStatus.BUILT_IN
                bridges.isNotEmpty() -> ConnectionStatus.BRIDGE
                else -> ConnectionStatus.NONE
            },
            // With only a few remotes, everything is already on screen.
            recent = if (all.size < MIN_DEVICES_FOR_RECENT) emptyList() else {
                all.filter { it.lastUsedAt != null }.sortedByDescending { it.lastUsedAt }.take(2)
            },
            rooms = all.groupBy { it.room }.toList().sortedWith(compareBy({ it.first.isEmpty() }, { it.first.lowercase() })),
            categories = categories,
            matchingDevices = all.filter { d ->
                listOf(d.name, d.brand, d.room, d.category.displayName).any { it.contains(query.trim(), ignoreCase = true) }
            },
            catalogHits = hits,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState(connection = ConnectionStatus.BUILT_IN))

    fun search(text: String) {
        query.value = text
    }

    private companion object {
        const val MIN_DEVICES_FOR_RECENT = 5
    }
}
