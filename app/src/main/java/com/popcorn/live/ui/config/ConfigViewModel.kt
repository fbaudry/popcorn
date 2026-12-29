package com.popcorn.live.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.config.XtreamConnectionConfigRepository
import com.popcorn.live.xtream.XtreamConnectionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Subscription { King365, XtreamCodes }

class ConfigViewModel(
    private val configRepository: XtreamConnectionConfigRepository,
    private val saveConfig: suspend (XtreamConnectionConfig, onCommitStarted: () -> Unit) -> Unit,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val discoverKing365: (suspend () -> List<String>)? = null,
) : ViewModel() {
    private val draft = MutableStateFlow(configRepository.config.value ?: XtreamConnectionConfig("", "", ""))
    private val subscription = MutableStateFlow<Subscription?>(null)
    private val saveAttempt = MutableStateFlow<SaveAttempt?>(null)
    private val isEditing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var nextAttemptId = 0L
    private var saveJob: Job? = null

    val uiState = combine(
        draft,
        saveAttempt,
        isEditing,
        errorMessage,
        subscription,
    ) { draft, attempt, isEditing, errorMessage, service ->
        ConfigUiState(
            subscription = service,
            king365Available = discoverKing365 != null,
            baseUrl = draft.baseUrl,
            username = draft.username,
            password = draft.password,
            isSaving = attempt != null,
            isCommitting = attempt?.isCommitting == true,
            isEditing = isEditing,
            errorMessage = errorMessage,
            canSave = draft.normalized().isCompleteFor(service) && attempt == null,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConfigUiState())

    internal fun clearDraft() {
        subscription.value = null
        draft.value = XtreamConnectionConfig("", "", "")
        errorMessage.value = null
        isEditing.value = false
    }

    fun chooseSubscription(service: Subscription) {
        if (saveAttempt.value != null || isEditing.value) return
        draft.value = XtreamConnectionConfig("", "", "")
        errorMessage.value = null
        subscription.value = service
    }

    fun edit() {
        val savedConfig = configRepository.config.value ?: return
        if (saveAttempt.value != null) return
        draft.value = savedConfig
        subscription.value = Subscription.XtreamCodes
        errorMessage.value = null
        isEditing.value = true
    }

    fun cancelEdit() {
        val attempt = saveAttempt.value
        if (attempt != null) {
            if (attempt.isCommitting || !saveAttempt.compareAndSet(attempt, null)) return
            saveJob?.cancel()
            saveJob = null
        } else if (!isEditing.value) {
            clearDraft()
            return
        }
        configRepository.config.value?.let { draft.value = it }
        errorMessage.value = null
        isEditing.value = false
    }

    fun onBaseUrlChanged(value: String) {
        if (subscription.value != Subscription.XtreamCodes) return
        updateDraft { config -> config.copy(baseUrl = value) }
    }

    fun onUsernameChanged(value: String) {
        updateDraft { config -> config.copy(username = value) }
    }

    fun onPasswordChanged(value: String) {
        updateDraft { config -> config.copy(password = value) }
    }

    fun save() {
        if (saveAttempt.value != null) return
        val service = subscription.value ?: return
        if (service == Subscription.King365 && discoverKing365 == null) return
        val input = draft.value.normalized()
        if (!input.isCompleteFor(service)) {
            errorMessage.value = if (service == Subscription.King365) {
                "Renseigne ton identifiant et ton mot de passe."
            } else {
                "Renseigne l’URL, l’identifiant et le mot de passe Xtream."
            }
            return
        }

        val checking = SaveAttempt(++nextAttemptId)
        val committing = checking.copy(isCommitting = true)
        saveAttempt.value = checking
        errorMessage.value = null
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                withContext(dispatcher) {
                    val portals = when (service) {
                        Subscription.King365 -> king365Portals()
                        Subscription.XtreamCodes -> listOf(input.baseUrl)
                    }
                    for ((index, portal) in portals.withIndex()) {
                        currentCoroutineContext().ensureActive()
                        try {
                            saveConfig(input.copy(baseUrl = portal)) {
                                if (!saveAttempt.compareAndSet(checking, committing)) throw CancellationException()
                            }
                            break
                        } catch (failure: XtreamConnectionException) {
                            if (!failure.canTryNextPortal || index == portals.lastIndex || saveAttempt.value != checking) {
                                throw failure
                            }
                        }
                    }
                }
                if (saveAttempt.value?.id == checking.id) isEditing.value = false
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: XtreamConnectionException) {
                if (saveAttempt.value?.id == checking.id) errorMessage.value = failure.message
            } catch (_: Exception) {
                if (saveAttempt.value?.id == checking.id) {
                    errorMessage.value = "Impossible d’enregistrer la configuration Xtream."
                }
            } finally {
                if (saveAttempt.value?.id == checking.id) {
                    saveAttempt.value = null
                    saveJob = null
                }
            }
        }
        saveJob = job
        job.start()
    }

    private fun XtreamConnectionConfig.isCompleteFor(service: Subscription?): Boolean = when (service) {
        Subscription.King365 -> discoverKing365 != null && username.isNotBlank() && password.isNotBlank()
        Subscription.XtreamCodes -> isValid
        null -> false
    }

    private suspend fun king365Portals(): List<String> {
        val portals = try {
            discoverKing365?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (portals.isNullOrEmpty()) {
            throw XtreamConnectionException("Serveur King365 indisponible. Réessaie plus tard.")
        }
        return portals
    }

    private fun updateDraft(block: (XtreamConnectionConfig) -> XtreamConnectionConfig) {
        if (saveAttempt.value != null) return
        draft.value = block(draft.value)
        errorMessage.value = null
    }

    private data class SaveAttempt(val id: Long, val isCommitting: Boolean = false)
}

data class ConfigUiState(
    val subscription: Subscription? = null,
    val king365Available: Boolean = false,
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isSaving: Boolean = false,
    val isCommitting: Boolean = false,
    val isEditing: Boolean = false,
    val errorMessage: String? = null,
    val canSave: Boolean = false,
)
