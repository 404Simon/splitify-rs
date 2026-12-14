package com.splitify.app.ui.group.lists

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.dto.ShoppingListActivityDto
import com.splitify.app.data.dto.ShoppingListItemDto
import com.splitify.app.data.dto.ShoppingListSummaryDto
import com.splitify.app.data.network.userMessage
import com.splitify.app.data.shoppinglists.ShoppingListRepository
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.format.relativeDate
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// Overview (Lists tab)
// ---------------------------------------------------------------------------

@Immutable
data class ListCardUi(
    val id: Long,
    val name: String,
    val progressLabel: String,
    val progress: Float,
    val complete: Boolean,
    val creatorName: String,
    val creatorLabel: String,
    val creatorId: Long,
)

@Immutable
data class ListsUi(
    val loading: Boolean,
    val lists: List<ListCardUi>,
)

class ListsViewModel(
    private val groupId: Long,
    private val repository: ShoppingListRepository,
    session: SessionManager,
) : ViewModel() {

    val state: StateFlow<ListsUi> =
        combine(repository.observeLists(groupId), session.user.map { it?.id }) { lists, me ->
            ListsUi(loading = false, lists = lists.map { it.toCard(me) })
        }.stateInUi(viewModelScope, ListsUi(loading = true, lists = emptyList()))

    fun createList(name: String, onResult: (Long?, String?) -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onResult(null, "Enter a list name.")
            return
        }
        viewModelScope.launch {
            repository.createList(groupId, trimmed)
                .onSuccess { onResult(it, null) }
                .onFailure { onResult(null, it.userMessage()) }
        }
    }
}

private fun ShoppingListSummaryDto.toCard(me: Long?): ListCardUi {
    val total = totalItems
    val done = completedItems
    return ListCardUi(
        id = id,
        name = name,
        progressLabel = when {
            total == 0L -> "No items yet"
            done == total -> "All $total done"
            else -> "$done of $total done"
        },
        progress = if (total > 0) done.toFloat() / total.toFloat() else 0f,
        complete = total > 0 && done == total,
        creatorName = creatorUsername.ifBlank { "?" },
        creatorLabel = when {
            me != null && createdBy == me -> "Created by you"
            creatorUsername.isNotBlank() -> "Created by $creatorUsername"
            else -> "Shared list"
        },
        creatorId = createdBy,
    )
}

// ---------------------------------------------------------------------------
// Detail (ShoppingListScreen)
// ---------------------------------------------------------------------------

@Immutable
data class ItemUi(
    val id: Long,
    val key: String,
    val name: String,
    val quantity: String?,
    val category: String?,
    val done: Boolean,
    val doneBy: String?,
)

@Immutable
data class ItemSection(
    val key: String,
    val title: String?,
    val items: List<ItemUi>,
)

@Immutable
data class ListDetailUi(
    val loading: Boolean,
    val missing: Boolean,
    val name: String,
    val subtitle: String,
    val canDelete: Boolean,
    val totalItems: Int,
    val openSections: List<ItemSection>,
    val done: List<ItemUi>,
    val categories: List<String>,
) {
    companion object {
        val Loading = ListDetailUi(
            loading = true,
            missing = false,
            name = "",
            subtitle = "",
            canDelete = false,
            totalItems = 0,
            openSections = emptyList(),
            done = emptyList(),
            categories = emptyList(),
        )
    }
}

@Immutable
data class ActivityUi(
    val key: String,
    val userId: Long,
    val username: String,
    val text: String,
    val time: String,
)

/** A message for the snackbar; [undo] is set for reversible deletions. */
@Immutable
data class ListMessage(
    val id: Long,
    val text: String,
    val undo: ItemUi? = null,
)

class ShoppingListViewModel(
    private val groupId: Long,
    private val listId: Long,
    private val repository: ShoppingListRepository,
    session: SessionManager,
) : ViewModel() {

    private val me = session.user.map { it?.id }

    val state: StateFlow<ListDetailUi> = combine(
        repository.observeList(groupId, listId),
        repository.observeItems(groupId, listId),
        me,
    ) { list, items, me ->
        if (list == null) {
            ListDetailUi.Loading.copy(loading = false, missing = true)
        } else {
            buildDetail(list.name, list.createdBy, items, me)
        }
    }.stateInUi(viewModelScope, ListDetailUi.Loading)

    val activity: StateFlow<List<ActivityUi>> = combine(
        repository.observeActivity(groupId, listId),
        me,
    ) { entries, me ->
        val now = Instant.now()
        entries.map { it.toUi(me, now) }
    }.stateInUi(viewModelScope, emptyList())

    private val _message = MutableStateFlow<ListMessage?>(null)
    val message: StateFlow<ListMessage?> = _message.asStateFlow()

    private val inFlightToggles = mutableSetOf<Long>()
    private var messageSeq = 0L

    fun consumeMessage(id: Long) {
        if (_message.value?.id == id) _message.value = null
    }

    private fun post(text: String, undo: ItemUi? = null) {
        _message.value = ListMessage(++messageSeq, text, undo)
    }

    fun toggle(itemId: Long) {
        if (!inFlightToggles.add(itemId)) return
        viewModelScope.launch {
            try {
                repository.toggleItem(groupId, listId, itemId)
                    .onFailure { post(it.userMessage()) }
            } finally {
                inFlightToggles.remove(itemId)
            }
        }
    }

    /** Quick add: returns false (without calling the repo) when the name is blank. */
    fun quickAdd(name: String, quantity: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        viewModelScope.launch {
            repository.addItem(groupId, listId, trimmed, quantity.trim().ifEmpty { null }, null)
                .onFailure { post(it.userMessage()) }
        }
        return true
    }

    fun updateItem(
        itemId: Long,
        name: String,
        quantity: String,
        category: String,
        onResult: (String?) -> Unit,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onResult("Enter an item name.")
            return
        }
        viewModelScope.launch {
            repository.updateItem(
                groupId = groupId,
                listId = listId,
                itemId = itemId,
                name = trimmed,
                quantity = quantity.trim().ifEmpty { null },
                category = category.trim().ifEmpty { null },
            ).onSuccess { onResult(null) }
                .onFailure { onResult(it.userMessage()) }
        }
    }

    fun deleteItem(item: ItemUi) {
        viewModelScope.launch {
            repository.deleteItem(groupId, listId, item.id)
                .onSuccess { post("Removed ${item.name}", undo = item) }
                .onFailure { post(it.userMessage()) }
        }
    }

    fun undoDelete(item: ItemUi) {
        viewModelScope.launch {
            repository.addItem(groupId, listId, item.name, item.quantity, item.category)
                .onFailure { post(it.userMessage()) }
        }
    }

    fun rename(name: String, onResult: (String?) -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onResult("Enter a list name.")
            return
        }
        viewModelScope.launch {
            repository.updateList(groupId, listId, trimmed)
                .onSuccess { onResult(null) }
                .onFailure { onResult(it.userMessage()) }
        }
    }

    fun deleteList(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteList(groupId, listId)
                .onSuccess { onDeleted() }
                .onFailure { post(it.userMessage()) }
        }
    }
}

private const val OTHER = "Other"

private fun buildDetail(
    name: String,
    createdBy: Long,
    items: List<ShoppingListItemDto>,
    me: Long?,
): ListDetailUi {
    val (doneDtos, openDtos) = items.partition { it.isCompleted }
    val open = openDtos.map { it.toUi(me) }
    val done = doneDtos
        .sortedByDescending { it.completedAt.orEmpty() }
        .map { it.toUi(me) }

    val sections = if (open.any { it.category != null }) {
        // Group case-insensitively ("Dairy" and "dairy" are one section); keys are
        // prefixed so a category can never collide with the fixed "header-*" keys.
        open.groupBy { (it.category ?: OTHER).lowercase(Locale.getDefault()) }
            .values
            .map { list -> (list.first().category ?: OTHER) to list }
            .sortedWith(
                compareBy<Pair<String, List<ItemUi>>> { it.first == OTHER }
                    .thenBy { it.first.lowercase(Locale.getDefault()) },
            )
            .map { (category, list) -> ItemSection("cat-${category.lowercase(Locale.getDefault())}", category, list) }
    } else if (open.isNotEmpty()) {
        listOf(ItemSection("header-all", null, open))
    } else {
        emptyList()
    }

    val total = items.size
    return ListDetailUi(
        loading = false,
        missing = false,
        name = name,
        subtitle = when {
            total == 0 -> "No items yet"
            done.size == total -> "All $total done"
            else -> "${done.size} of $total done"
        },
        canDelete = me != null && me == createdBy,
        totalItems = total,
        openSections = sections,
        done = done,
        categories = items.mapNotNull { it.category }
            .distinctBy { it.lowercase(Locale.getDefault()) }
            .sortedBy { it.lowercase(Locale.getDefault()) },
    )
}

private fun ShoppingListItemDto.toUi(me: Long?): ItemUi = ItemUi(
    id = id,
    key = "item-$id",
    name = name,
    quantity = quantity?.trim()?.takeIf { it.isNotEmpty() },
    category = category?.trim()?.takeIf { it.isNotEmpty() },
    done = isCompleted,
    doneBy = if (!isCompleted) {
        null
    } else if (me != null && completedBy == me) {
        "by you"
    } else {
        completedByUsername?.takeIf { it.isNotBlank() }?.let { "by $it" }
    },
)

private fun ShoppingListActivityDto.toUi(me: Long?, now: Instant): ActivityUi {
    val who = if (me != null && userId == me) "You" else username
    val verb = when (action) {
        "added_item" -> "added"
        "completed_item" -> "checked"
        "uncompleted_item" -> "unchecked"
        "deleted_item" -> "removed"
        else -> action.replace('_', ' ')
    }
    return ActivityUi(
        key = "activity-$id",
        userId = userId,
        username = username,
        text = "$who $verb $itemName",
        time = relativeTime(createdAt, now),
    )
}

/** "Just now", "5 min ago", "3 h ago", else a day-level relative date. */
private fun relativeTime(raw: String, now: Instant): String {
    val instant = parseInstant(raw) ?: return relativeDate(raw).orEmpty()
    val minutes = Duration.between(instant, now).toMinutes()
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> relativeDate(raw).orEmpty()
    }
}

private fun parseInstant(raw: String): Instant? {
    val value = raw.trim()
    return runCatching { Instant.parse(value) }.getOrNull()
        ?: runCatching {
            // SQLite `CURRENT_TIMESTAMP` style, stored in UTC.
            LocalDateTime.parse(value.replace(' ', 'T').take(19)).toInstant(ZoneOffset.UTC)
        }.getOrNull()
}
