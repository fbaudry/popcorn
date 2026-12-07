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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConfigViewModel(
    private val configRepository: XtreamConnectionConfigRepository,
    private val saveConfig: suspend (XtreamConnectionConfig, onCommitStarted: () -> Unit) -> Unit,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val draft = MutableStateFlow(configRepository.config.value ?: XtreamConnectionConfig("", "", ""))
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
    ) { draft, attempt, isEditing, errorMessage ->
        ConfigUiState(
            baseUrl = draft.baseUrl,
            username = draft.username,
            password = draft.password,
            isSaving = attempt != null,
            isCommitting = attempt?.isCommitting == true,
            isEditing = isEditing,
            errorMessage = errorMessage,
            canSave = draft.normalized().isValid && attempt == null,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConfigUiState())

    fun edit() {
        val savedConfig = configRepository.config.value ?: return
        if (saveAttempt.value != null) return
        draft.value = savedConfig
        errorMessage.value = null
        isEditing.value = true
    }

    fun cancelEdit() {
        val attempt = saveAttempt.value
        if (attempt != null) {
            if (attempt.isCommitting || !saveAttempt.compareAndSet(attempt, null)) return
            saveJob?.cancel()
            saveJob = null
        }
        configRepository.config.value?.let { draft.value = it }
        errorMessage.value = null
        isEditing.value = false
    }

    fun onBaseUrlChanged(value: String) {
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
        val config = draft.value.normalized()
        if (!config.isValid) {
            errorMessage.value = "Renseigne l'URL, l'identifiant et le mot de passe Xtream."
            return
        }

        val checking = SaveAttempt(++nextAttemptId)
        val committing = checking.copy(isCommitting = true)
        saveAttempt.value = checking
        errorMessage.value = null
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                withContext(dispatcher) {
                    saveConfig(config) {
                        if (!saveAttempt.compareAndSet(checking, committing)) throw CancellationException()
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

    private fun updateDraft(block: (XtreamConnectionConfig) -> XtreamConnectionConfig) {
        if (saveAttempt.value != null) return
        draft.value = block(draft.value)
        errorMessage.value = null
    }

    private data class SaveAttempt(val id: Long, val isCommitting: Boolean = false)
}

data class ConfigUiState(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isSaving: Boolean = false,
    val isCommitting: Boolean = false,
    val isEditing: Boolean = false,
    val errorMessage: String? = null,
    val canSave: Boolean = false,
)
