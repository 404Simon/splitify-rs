package com.splitify.app.ui.group.more

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.dto.CreateMarkerRequest
import com.splitify.app.data.maps.MapMarkerRepository
import com.splitify.app.data.invites.InviteRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.AppTopBar
import com.splitify.app.ui.components.ConfirmDialog
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.theme.splitify
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private const val DefaultEmoji = "📍"

@Immutable
private data class PlaceUi(
    val id: Long,
    val emoji: String,
    val name: String,
    val address: String?,
    val description: String?,
    val coordinates: String,
    val creator: String,
    val canManage: Boolean,
    val latitude: Double,
    val longitude: Double,
)

@Immutable
private data class PlacesUiState(
    val loading: Boolean = true,
    val places: List<PlaceUi> = emptyList(),
    val countLabel: String? = null,
)

@Immutable
private data class SaveOp(val busy: Boolean = false, val error: String? = null)

/** Raw form values; kept as strings so the sheet can be prefilled and saved. */
@Immutable
private data class PlaceForm(
    val name: String = "",
    val description: String = "",
    val address: String = "",
    val emoji: String = DefaultEmoji,
    val latitude: String = "",
    val longitude: String = "",
)

private class PlacesViewModel(
    private val groupId: Long,
    private val repository: MapMarkerRepository,
    inviteRepository: InviteRepository,
    session: SessionManager,
) : ViewModel() {

    val state: StateFlow<PlacesUiState> = combine(
        repository.observeMarkers(groupId),
        inviteRepository.observeCreatorId(groupId),
        session.user,
    ) { markers, groupCreatorId, user ->
        val me = user?.id
        PlacesUiState(
            loading = false,
            places = markers.map { marker ->
                PlaceUi(
                    id = marker.id,
                    emoji = marker.emoji.ifBlank { DefaultEmoji },
                    name = marker.name,
                    address = marker.address?.takeIf { it.isNotBlank() },
                    description = marker.description?.takeIf { it.isNotBlank() },
                    coordinates = String.format(Locale.getDefault(), "%.4f, %.4f", marker.latitude, marker.longitude),
                    creator = if (marker.createdBy == me) "Added by you" else "Added by ${marker.creatorUsername}",
                    canManage = me != null && (marker.createdBy == me || groupCreatorId == me),
                    latitude = marker.latitude,
                    longitude = marker.longitude,
                )
            },
            countLabel = when (markers.size) {
                0 -> null
                1 -> "1 saved place"
                else -> "${markers.size} saved places"
            },
        )
    }.stateInUi(viewModelScope, PlacesUiState())

    private val _saveOp = MutableStateFlow(SaveOp())
    val saveOp: StateFlow<SaveOp> = _saveOp.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun resetSave() {
        if (!_saveOp.value.busy) _saveOp.value = SaveOp()
    }

    fun save(editingId: Long?, form: PlaceForm, onSaved: () -> Unit) {
        if (_saveOp.value.busy) return
        val name = form.name.trim()
        val latitude = parseCoordinate(form.latitude, 90.0)
        val longitude = parseCoordinate(form.longitude, 180.0)
        val validation = when {
            name.isEmpty() -> "Enter a place name."
            latitude == null -> "Enter a latitude between -90 and 90."
            longitude == null -> "Enter a longitude between -180 and 180."
            else -> null
        }
        if (validation != null || latitude == null || longitude == null) {
            _saveOp.value = SaveOp(error = validation)
            return
        }
        val request = CreateMarkerRequest(
            name = name,
            description = form.description.trim().ifEmpty { null },
            address = form.address.trim().ifEmpty { null },
            emoji = form.emoji.trim().ifEmpty { DefaultEmoji },
            latitude = latitude,
            longitude = longitude,
        )
        _saveOp.value = SaveOp(busy = true)
        viewModelScope.launch {
            val result = if (editingId != null) {
                repository.updateMarker(groupId, editingId, request)
            } else {
                repository.createMarker(groupId, request).map { }
            }
            result
                .onSuccess {
                    _saveOp.value = SaveOp()
                    onSaved()
                }
                .onFailure { _saveOp.value = SaveOp(error = "Could not save the place. Please try again.") }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.deleteMarker(groupId, id)
                .onFailure { _messages.send("Could not delete the place. Please try again.") }
        }
    }
}

private fun parseCoordinate(value: String, limit: Double): Double? =
    value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in -limit..limit }

/** Sentinel for "create" in the saveable editing-id state. */
private const val NewPlace = Long.MIN_VALUE

@Composable
fun PlacesScreen(groupId: Long, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "places-$groupId") {
        PlacesViewModel(groupId, it.mapMarkerRepository, it.inviteRepository, it.session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // null = no sheet; NewPlace = create; otherwise the marker being edited.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    val openCreate = remember(viewModel) {
        {
            viewModel.resetSave()
            editing = NewPlace
        }
    }
    val openEdit: (Long) -> Unit = remember(viewModel) {
        { id ->
            viewModel.resetSave()
            editing = id
        }
    }
    val openInMaps: (PlaceUi) -> Unit = remember(context, scope) {
        { place ->
            if (!openInMapsApp(context, place)) {
                scope.launch { snackbar.showSnackbar("No maps app found") }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Places",
                subtitle = state.countLabel,
                onBack = onBack,
                actions = { SyncIndicator() },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!state.loading && state.places.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = openCreate,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Add place") },
                )
            }
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.places.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Outlined.Place,
                    title = "No places yet",
                    message = "Save spots the group wants to visit, like restaurants, sights or the holiday flat.",
                    action = {
                        PrimaryButton(text = "Add place", onClick = openCreate, icon = Icons.Rounded.Add)
                    },
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.places, key = { it.id }, contentType = { "place" }) { place ->
                    PlaceCard(
                        place = place,
                        onOpen = openInMaps,
                        onEdit = openEdit,
                        onDelete = { deleteId = place.id },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    editing?.let { id ->
        val existing = if (id == NewPlace) null else state.places.firstOrNull { it.id == id }
        if (id != NewPlace && existing == null) {
            // The place vanished (deleted elsewhere); there is nothing left to edit.
            LaunchedEffect(id) { editing = null }
            return@let
        }
        PlaceSheet(
            viewModel = viewModel,
            editingId = existing?.id,
            initial = existing?.let {
                PlaceForm(
                    name = it.name,
                    description = it.description.orEmpty(),
                    address = it.address.orEmpty(),
                    emoji = it.emoji,
                    latitude = it.latitude.toString(),
                    longitude = it.longitude.toString(),
                )
            } ?: PlaceForm(),
            onDismiss = { editing = null },
        )
    }

    deleteId?.let { id ->
        val name = state.places.firstOrNull { it.id == id }?.name ?: "this place"
        ConfirmDialog(
            title = "Delete place?",
            message = "\"$name\" will be removed for everyone in the group. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                deleteId = null
                viewModel.delete(id)
            },
            onDismiss = { deleteId = null },
        )
    }
}

@Composable
private fun PlaceCard(
    place: PlaceUi,
    onOpen: (PlaceUi) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier.fillMaxWidth(), onClick = { onOpen(place) }) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.splitify.warningContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = place.emoji, fontSize = 26.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (place.address != null) {
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (place.description != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = place.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${place.creator} · ${place.coordinates}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (place.canManage) {
                PlaceMenu(onEdit = { onEdit(place.id) }, onDelete = onDelete)
            }
        }
    }
}

@Composable
private fun PlaceMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Place options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Edit") },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun PlaceSheet(
    viewModel: PlacesViewModel,
    editingId: Long?,
    initial: PlaceForm,
    onDismiss: () -> Unit,
) {
    val op by viewModel.saveOp.collectAsStateWithLifecycle()
    var name by rememberSaveable(editingId) { mutableStateOf(initial.name) }
    var emoji by rememberSaveable(editingId) { mutableStateOf(initial.emoji) }
    var address by rememberSaveable(editingId) { mutableStateOf(initial.address) }
    var description by rememberSaveable(editingId) { mutableStateOf(initial.description) }
    var latitude by rememberSaveable(editingId) { mutableStateOf(initial.latitude) }
    var longitude by rememberSaveable(editingId) { mutableStateOf(initial.longitude) }

    val submit = {
        viewModel.save(
            editingId = editingId,
            form = PlaceForm(name, description, address, emoji, latitude, longitude),
            onSaved = onDismiss,
        )
    }
    val latInvalid = latitude.isNotBlank() && parseCoordinate(latitude, 90.0) == null
    val lngInvalid = longitude.isNotBlank() && parseCoordinate(longitude, 180.0) == null

    FormSheet(
        title = if (editingId == null) "Add place" else "Edit place",
        onDismiss = { if (!op.busy) onDismiss() },
        primaryLabel = if (editingId == null) "Add place" else "Save changes",
        onPrimary = submit,
        primaryEnabled = name.isNotBlank() && latitude.isNotBlank() && longitude.isNotBlank() && !latInvalid && !lngInvalid,
        loading = op.busy,
        error = op.error,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTextField(
                value = emoji,
                onValueChange = { emoji = it.take(8) },
                label = "Emoji",
                modifier = Modifier.width(96.dp),
                capitalization = KeyboardCapitalization.None,
            )
            AppTextField(
                value = name,
                onValueChange = { name = it },
                label = "Name",
                placeholder = "e.g. Harbour café",
                modifier = Modifier.weight(1f),
            )
        }
        AppTextField(
            value = address,
            onValueChange = { address = it },
            label = "Address (optional)",
        )
        AppTextField(
            value = description,
            onValueChange = { description = it },
            label = "Note (optional)",
            singleLine = false,
            minLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(
                value = latitude,
                onValueChange = { latitude = it.replace(',', '.') },
                label = "Latitude",
                placeholder = "48.8584",
                // Decimal pads on many keyboards have no minus sign, which would make
                // western/southern coordinates impossible to type.
                keyboardType = KeyboardType.Ascii,
                isError = latInvalid,
                supportingText = if (latInvalid) "-90 to 90" else null,
                modifier = Modifier.weight(1f),
            )
            AppTextField(
                value = longitude,
                onValueChange = { longitude = it.replace(',', '.') },
                label = "Longitude",
                placeholder = "2.2945",
                // Decimal pads on many keyboards have no minus sign, which would make
                // western/southern coordinates impossible to type.
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
                onImeAction = submit,
                isError = lngInvalid,
                supportingText = if (lngInvalid) "-180 to 180" else null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Opens the place in a maps app; returns false when nothing can handle it. */
private fun openInMapsApp(context: Context, place: PlaceUi): Boolean {
    val coordinates = "${place.latitude},${place.longitude}"
    val geo = Uri.parse("geo:$coordinates?q=$coordinates(${Uri.encode(place.name)})")
    val web = Uri.parse("https://www.google.com/maps/search/?api=1&query=$coordinates")
    for (uri in listOf(geo, web)) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the next option.
        }
    }
    return false
}
