package com.splitify.app.ui.group.more

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.dto.CreateRecurringDebtRequest
import com.splitify.app.data.dto.GeneratedInstanceDto
import com.splitify.app.data.dto.GroupMemberDto
import com.splitify.app.data.dto.RecurringDebtDto
import com.splitify.app.data.dto.RecurringDebtMemberDto
import com.splitify.app.data.dto.UpdateRecurringDebtRequest
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.data.network.userMessage
import com.splitify.app.data.recurring.RecurringDebtRepository
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.Money
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.format.formatDate
import com.splitify.app.ui.format.formatMoney
import com.splitify.app.ui.format.formatShortDate
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal val RecurringFrequencies = listOf(
    "daily" to "Daily",
    "weekly" to "Weekly",
    "monthly" to "Monthly",
    "yearly" to "Yearly",
)

private val AmountPattern = Regex("""^\d+(\.\d{1,2})?$""")

enum class RecurringStatus { Active, Paused, Ended }

@Immutable
data class RecurringShareRow(val userId: Long, val name: String, val share: Money)

@Immutable
data class RecurringInstanceRow(val key: Long, val name: String, val date: String, val amount: Money)

/** Values a form needs to start editing this schedule. */
@Immutable
data class RecurringFormSeed(
    val name: String,
    val amount: String,
    val frequency: String,
    val startDate: String,
    val endDate: String?,
    val isActive: Boolean,
    val memberIds: List<Long>,
)

@Immutable
data class RecurringRow(
    val id: Long,
    val name: String,
    val amount: Money,
    val perUnit: String,
    val subtitle: String,
    val status: RecurringStatus,
    val isActive: Boolean,
    val canManage: Boolean,
    val creatorName: String,
    val frequencyLabel: String,
    val startLabel: String,
    val endLabel: String?,
    val nextLabel: String?,
    val splitLabel: String,
    val shares: List<RecurringShareRow>,
    val instances: List<RecurringInstanceRow>,
    val seed: RecurringFormSeed,
)

@Immutable
data class RecurringUiState(
    val loading: Boolean = true,
    val active: List<RecurringRow> = emptyList(),
    val inactive: List<RecurringRow> = emptyList(),
    val members: List<PersonRef> = emptyList(),
    val subtitle: String? = null,
) {
    fun find(id: Long): RecurringRow? = active.firstOrNull { it.id == id } ?: inactive.firstOrNull { it.id == id }
}

@Immutable
data class RecurringOpState(
    val saving: Boolean = false,
    val formError: String? = null,
    val toggling: Set<Long> = emptySet(),
    val generating: Set<Long> = emptySet(),
)

sealed interface RecurringEvent {
    data object Saved : RecurringEvent
    data class Message(val text: String) : RecurringEvent
}

class RecurringViewModel(
    private val groupId: Long,
    private val repository: RecurringDebtRepository,
    groupRepository: GroupRepository,
    currentUserId: Flow<Long?>,
) : ViewModel() {

    private data class Raw(
        val debts: List<RecurringDebtDto>,
        val shares: Map<Long, List<RecurringDebtMemberDto>>,
        val memberIds: Map<Long, List<Long>>,
        val instances: Map<Long, List<GeneratedInstanceDto>>,
    )

    private val raw = combine(
        repository.observeDebts(groupId),
        repository.observeShares(groupId),
        repository.observeMemberIds(groupId),
        repository.observeInstances(groupId),
        ::Raw,
    )

    val state: StateFlow<RecurringUiState> =
        combine(raw, groupRepository.observeMembers(groupId), currentUserId) { r, members, me ->
            toUi(r, members, me)
        }.stateInUi(viewModelScope, RecurringUiState())

    private val _ops = MutableStateFlow(RecurringOpState())
    val ops: StateFlow<RecurringOpState> = _ops.asStateFlow()

    private val _events = Channel<RecurringEvent>(Channel.BUFFERED)
    val events: Flow<RecurringEvent> = _events.receiveAsFlow()

    fun clearFormError() = _ops.update { it.copy(formError = null) }

    /** [editingId] null creates; otherwise updates (start date is ignored then). */
    fun save(
        editingId: Long?,
        name: String,
        amount: String,
        frequency: String,
        startDate: String?,
        endDate: String?,
        isActive: Boolean,
        memberIds: List<Long>,
    ) {
        if (_ops.value.saving) return
        val trimmedName = name.trim()
        val trimmedAmount = amount.trim()
        val start = startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val end = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val error = when {
            trimmedName.isEmpty() -> "Enter a name."
            !AmountPattern.matches(trimmedAmount) -> "Enter a valid amount with up to 2 decimals."
            frequency !in RecurringFrequencies.map { it.first } -> "Choose a frequency."
            start == null -> "Choose a start date."
            endDate != null && end == null -> "Choose a valid end date."
            end != null && !end.isAfter(start) -> "End date must be after the start date."
            memberIds.isEmpty() -> "Select at least one member."
            else -> null
        }
        if (error != null) {
            _ops.update { it.copy(formError = error) }
            return
        }
        _ops.update { it.copy(saving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editingId != null) {
                repository.updateRecurringDebt(
                    groupId,
                    editingId,
                    UpdateRecurringDebtRequest(
                        name = trimmedName,
                        amount = trimmedAmount,
                        frequency = frequency,
                        endDate = endDate,
                        isActive = isActive,
                        memberIds = memberIds,
                    ),
                )
            } else {
                repository.createRecurringDebt(
                    groupId,
                    CreateRecurringDebtRequest(
                        name = trimmedName,
                        amount = trimmedAmount,
                        frequency = frequency,
                        startDate = startDate!!,
                        endDate = endDate,
                        memberIds = memberIds,
                    ),
                ).map { }
            }
            result
                .onSuccess {
                    _ops.update { it.copy(saving = false, formError = null) }
                    _events.send(RecurringEvent.Saved)
                }
                .onFailure { e -> _ops.update { it.copy(saving = false, formError = e.userMessage()) } }
        }
    }

    fun toggle(id: Long) {
        if (id in _ops.value.toggling) return
        _ops.update { it.copy(toggling = it.toggling + id) }
        viewModelScope.launch {
            val result = repository.toggleRecurringDebt(groupId, id)
            _ops.update { it.copy(toggling = it.toggling - id) }
            result.onFailure { _events.send(RecurringEvent.Message(it.userMessage())) }
        }
    }

    fun generate(id: Long) {
        if (id in _ops.value.generating) return
        _ops.update { it.copy(generating = it.generating + id) }
        viewModelScope.launch {
            val result = repository.generateRecurringDebt(groupId, id)
            _ops.update { it.copy(generating = it.generating - id) }
            result
                .onSuccess {
                    _events.send(RecurringEvent.Message("Generation queued. It will appear after the next sync."))
                }
                .onFailure { _events.send(RecurringEvent.Message(it.userMessage())) }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.deleteRecurringDebt(groupId, id)
                .onFailure { _events.send(RecurringEvent.Message(it.userMessage())) }
        }
    }

    private fun toUi(r: Raw, members: List<GroupMemberDto>, me: Long?): RecurringUiState {
        val names = members.associate { it.id to it.username }
        val rows = r.debts.map { debt -> toRow(debt, r, names, me) }
        val active = rows.filter { it.status == RecurringStatus.Active }
        val inactive = rows.filter { it.status != RecurringStatus.Active }
        val subtitle = when {
            rows.isEmpty() -> null
            inactive.isEmpty() -> "${active.size} active"
            else -> "${active.size} active · ${inactive.size} paused or ended"
        }
        return RecurringUiState(
            loading = false,
            active = active,
            inactive = inactive,
            members = members.map { PersonRef(it.id, it.username) },
            subtitle = subtitle,
        )
    }

    private fun toRow(
        debt: RecurringDebtDto,
        r: Raw,
        names: Map<Long, String>,
        me: Long?,
    ): RecurringRow {
        val status = when {
            !debt.isActive -> RecurringStatus.Paused
            debt.status == "Active" -> RecurringStatus.Active
            else -> RecurringStatus.Ended
        }
        val frequencyLabel = RecurringFrequencies.firstOrNull { it.first == debt.frequency }?.second
            ?: debt.frequency.replaceFirstChar { it.uppercase() }
        val shareDtos = r.shares[debt.id].orEmpty()
        val memberIds = r.memberIds[debt.id].orEmpty().ifEmpty { shareDtos.map { it.userId } }
        val shares = shareDtos.map {
            RecurringShareRow(
                userId = it.userId,
                name = it.username.ifBlank { names[it.userId] ?: "Member" },
                share = Money(formatMoney(it.shareAmount)),
            )
        }
        val instances = r.instances[debt.id].orEmpty()
            .sortedByDescending { it.createdAt }
            .take(5)
            .map {
                RecurringInstanceRow(
                    key = it.sharedDebtId,
                    name = it.debtName,
                    date = formatDate(it.createdAt) ?: it.createdAt.take(10),
                    amount = Money(formatMoney(it.amount)),
                )
            }
        val endShort = debt.endDate?.let { formatShortDate(it) ?: it }
        val subtitle = when (status) {
            RecurringStatus.Active -> "$frequencyLabel · next ${formatShortDate(debt.nextGenerationDate) ?: debt.nextGenerationDate}"
            RecurringStatus.Paused -> "$frequencyLabel · Paused"
            RecurringStatus.Ended -> if (endShort != null) "$frequencyLabel · ended $endShort" else "$frequencyLabel · Ended"
        }
        val count = memberIds.size
        return RecurringRow(
            id = debt.id,
            name = debt.name,
            amount = Money(formatMoney(debt.amount)),
            perUnit = "per " + when (debt.frequency) {
                "daily" -> "day"
                "weekly" -> "week"
                "monthly" -> "month"
                "yearly" -> "year"
                else -> debt.frequency
            },
            subtitle = subtitle,
            status = status,
            isActive = debt.isActive,
            canManage = debt.isCreator || (me != null && debt.createdBy == me),
            creatorName = debt.creatorUsername.ifBlank { names[debt.createdBy] ?: "a member" },
            frequencyLabel = frequencyLabel,
            startLabel = formatDate(debt.startDate) ?: debt.startDate,
            endLabel = debt.endDate?.let { formatDate(it) ?: it },
            nextLabel = if (status == RecurringStatus.Active) {
                formatDate(debt.nextGenerationDate) ?: debt.nextGenerationDate
            } else {
                null
            },
            splitLabel = when (count) {
                0 -> "No members"
                1 -> "1 member"
                else -> "Split between $count members"
            },
            shares = shares,
            instances = instances,
            seed = RecurringFormSeed(
                name = debt.name,
                amount = debt.amount,
                frequency = debt.frequency,
                startDate = debt.startDate.take(10),
                endDate = debt.endDate?.take(10),
                isActive = debt.isActive,
                memberIds = memberIds,
            ),
        )
    }
}
