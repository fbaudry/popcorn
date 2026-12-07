package com.popcorn.live.ui.config

import com.popcorn.live.config.XtreamConnectionConfig
import com.popcorn.live.config.XtreamConnectionConfigRepository
import com.popcorn.live.xtream.XtreamConnectionException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConfigViewModelTest {
    @Test
    fun missingConfigDisablesSave() = runTest {
        withMainDispatcher { dispatcher ->
            val repository = FakeXtreamConnectionConfigRepository()
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = repository::saveAfterCheck,
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.canSave)
        }
    }

    @Test
    fun existingConfigPrefillsDraft() = runTest {
        withMainDispatcher { dispatcher ->
            val repository = FakeXtreamConnectionConfigRepository(
                initialConfig = XtreamConnectionConfig(
                    baseUrl = "https://iptv.example.com",
                    username = "Mike",
                    password = "1234",
                ),
            )
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = repository::saveAfterCheck,
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertEquals("https://iptv.example.com", viewModel.uiState.value.baseUrl)
            assertEquals("Mike", viewModel.uiState.value.username)
            assertEquals("1234", viewModel.uiState.value.password)
        }
    }

    @Test
    fun savePersistsNormalizedConnectionConfig() = runTest {
        withMainDispatcher { dispatcher ->
            val repository = FakeXtreamConnectionConfigRepository()
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = repository::saveAfterCheck,
                dispatcher = dispatcher,
            )

            viewModel.onBaseUrlChanged(" https://iptv.example.com:8080/// ")
            viewModel.onUsernameChanged(" Mike ")
            viewModel.onPasswordChanged(" 1234 ")
            viewModel.save()
            advanceUntilIdle()

            assertEquals(
                XtreamConnectionConfig(
                    baseUrl = "https://iptv.example.com:8080",
                    username = "Mike",
                    password = "1234",
                ),
                repository.savedConfig,
            )
        }
    }

    @Test
    fun failedEditLeavesDraftAvailableAndCancelRestoresSavedConnection() = runTest {
        withMainDispatcher { dispatcher ->
            val original = XtreamConnectionConfig("https://iptv.example.com", "Mike", "1234")
            val repository = FakeXtreamConnectionConfigRepository(original)
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = { _, _ ->
                    throw XtreamConnectionException("Identifiant ou mot de passe Xtream refusé.")
                },
                dispatcher = dispatcher,
            )

            viewModel.edit()
            viewModel.onPasswordChanged("wrong")
            viewModel.save()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isEditing)
            assertTrue(viewModel.uiState.value.canSave)
            assertEquals("Identifiant ou mot de passe Xtream refusé.", viewModel.uiState.value.errorMessage)
            assertEquals("wrong", viewModel.uiState.value.password)
            assertEquals(original, repository.config.value)

            viewModel.cancelEdit()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isEditing)
            assertNull(viewModel.uiState.value.errorMessage)
            assertEquals(original.password, viewModel.uiState.value.password)
        }
    }

    @Test
    fun cancelledCheckCannotCommitAfterANewCheckStarts() = runTest {
        withMainDispatcher { dispatcher ->
            val original = XtreamConnectionConfig("https://iptv.example.com", "Mike", "original")
            val repository = FakeXtreamConnectionConfigRepository(original)
            val firstResponse = CompletableDeferred<Unit>()
            val secondResponse = CompletableDeferred<Unit>()
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = { config, onCommitStarted ->
                    if (config.password == "delayed") {
                        withContext(NonCancellable) {
                            firstResponse.await()
                            repository.saveAfterCheck(config, onCommitStarted)
                        }
                    } else {
                        secondResponse.await()
                        repository.saveAfterCheck(config, onCommitStarted)
                    }
                },
                dispatcher = dispatcher,
            )

            viewModel.edit()
            viewModel.onPasswordChanged("delayed")
            viewModel.save()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSaving)
            assertFalse(viewModel.uiState.value.isCommitting)

            viewModel.cancelEdit()
            runCurrent()
            assertFalse(viewModel.uiState.value.isSaving)
            assertFalse(viewModel.uiState.value.isEditing)
            assertEquals(original.password, viewModel.uiState.value.password)

            viewModel.edit()
            viewModel.onPasswordChanged("replacement")
            viewModel.save()
            runCurrent()
            firstResponse.complete(Unit)
            runCurrent()

            assertEquals(original, repository.config.value)
            assertNull(repository.savedConfig)
            assertTrue(viewModel.uiState.value.isSaving)
            assertTrue(viewModel.uiState.value.isEditing)
            assertNull(viewModel.uiState.value.errorMessage)

            secondResponse.complete(Unit)
            advanceUntilIdle()

            assertEquals(original.copy(password = "replacement"), repository.config.value)
            assertFalse(viewModel.uiState.value.isSaving)
            assertFalse(viewModel.uiState.value.isEditing)
        }
    }

    @Test
    fun cancellingInitialCheckKeepsTheDraftAvailable() = runTest {
        withMainDispatcher { dispatcher ->
            val repository = FakeXtreamConnectionConfigRepository()
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = { _, _ -> CompletableDeferred<Unit>().await() },
                dispatcher = dispatcher,
            )

            viewModel.onBaseUrlChanged("https://iptv.example.com")
            viewModel.onUsernameChanged("Mike")
            viewModel.onPasswordChanged("1234")
            viewModel.save()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSaving)

            viewModel.cancelEdit()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSaving)
            assertTrue(viewModel.uiState.value.canSave)
            assertEquals("https://iptv.example.com", viewModel.uiState.value.baseUrl)
            assertEquals("Mike", viewModel.uiState.value.username)
            assertEquals("1234", viewModel.uiState.value.password)
            assertNull(viewModel.uiState.value.errorMessage)
            assertNull(repository.config.value)
        }
    }

    @Test
    fun cancellingAnEditDuringCommitDoesNotInterruptSaving() = runTest {
        withMainDispatcher { dispatcher ->
            val original = XtreamConnectionConfig("https://iptv.example.com", "Mike", "original")
            val repository = FakeXtreamConnectionConfigRepository(original)
            val finishCommit = CompletableDeferred<Unit>()
            val viewModel = ConfigViewModel(
                configRepository = repository,
                saveConfig = { config, onCommitStarted ->
                    onCommitStarted()
                    finishCommit.await()
                    repository.save(config)
                },
                dispatcher = dispatcher,
            )

            viewModel.edit()
            viewModel.onPasswordChanged("replacement")
            viewModel.save()
            runCurrent()
            viewModel.cancelEdit()
            runCurrent()

            assertTrue(viewModel.uiState.value.isCommitting)
            assertTrue(viewModel.uiState.value.isSaving)
            assertTrue(viewModel.uiState.value.isEditing)
            assertEquals(original, repository.config.value)

            finishCommit.complete(Unit)
            advanceUntilIdle()

            assertEquals(original.copy(password = "replacement"), repository.config.value)
            assertFalse(viewModel.uiState.value.isCommitting)
            assertFalse(viewModel.uiState.value.isSaving)
            assertFalse(viewModel.uiState.value.isEditing)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.withMainDispatcher(
    block: suspend TestScope.(TestDispatcher) -> Unit,
) {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
        block(dispatcher)
    } finally {
        Dispatchers.resetMain()
    }
}

private class FakeXtreamConnectionConfigRepository(
    initialConfig: XtreamConnectionConfig? = null,
) : XtreamConnectionConfigRepository {
    private val mutableConfig = MutableStateFlow(initialConfig)
    var savedConfig: XtreamConnectionConfig? = null
        private set

    override val config = mutableConfig

    suspend fun saveAfterCheck(config: XtreamConnectionConfig, onCommitStarted: () -> Unit) {
        onCommitStarted()
        save(config)
    }

    override suspend fun save(config: XtreamConnectionConfig) {
        val normalizedConfig = config.normalized()
        savedConfig = normalizedConfig
        mutableConfig.value = normalizedConfig
    }
}
