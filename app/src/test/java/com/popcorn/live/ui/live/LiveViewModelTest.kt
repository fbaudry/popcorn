package com.popcorn.live.ui.live

import com.popcorn.live.catalog.CatalogMetadata
import com.popcorn.live.catalog.LiveCatalogRepository
import com.popcorn.live.catalog.LiveCatalogStore
import com.popcorn.live.catalog.LiveCategory
import com.popcorn.live.catalog.LiveChannel
import com.popcorn.live.catalog.LiveProgrammeRepository
import com.popcorn.live.test.fakeUserLibraryRepository
import com.popcorn.live.ui.navigation.CatalogMenuIds
import com.popcorn.live.user.LibraryItemKind
import com.popcorn.live.xtream.XtreamAccountResponseDto
import com.popcorn.live.xtream.XtreamApi
import com.popcorn.live.xtream.XtreamEpgResponseDto
import com.popcorn.live.xtream.XtreamLiveCategoryDto
import com.popcorn.live.xtream.XtreamLiveStreamDto
import com.popcorn.live.xtream.XtreamMediaCategoryDto
import com.popcorn.live.xtream.XtreamSeriesDto
import com.popcorn.live.xtream.XtreamSeriesInfoResponseDto
import com.popcorn.live.xtream.XtreamVodInfoResponseDto
import com.popcorn.live.xtream.XtreamVodStreamDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModelTest {
    @Test
    fun firstPlayableChannelSkipsProviderSectionLabels() {
        val state = LiveUiState(
            visibleChannels = listOf(
                LiveChannel(1, "▬▬ FRANCE ▬▬", "fr", null, "live", null, 0),
                LiveChannel(2, "TF1", "fr", null, "live", null, 1),
                LiveChannel(3, "France 2", "fr", null, "live", null, 2),
            ),
        )

        assertEquals(2, state.firstPlayableChannelId)
    }

    @Test
    fun providerSectionLabelsCannotBePlayedOrReturnedBySearch() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    listOf(LiveCategory("fr", "France", 0)),
                    listOf(
                        LiveChannel(1, "▬▬ FRANCE ▬▬", "fr", "logo", "live", null, 0),
                        LiveChannel(2, "France 2", "fr", null, "live", null, 1),
                        LiveChannel(3, "▬▬ SPORTS ▬▬", "fr", null, "live", null, 2),
                        LiveChannel(4, "Sport", "fr", null, "live", null, 3),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    lastPlayback = mapOf(LibraryItemKind.Live to "1"),
                ),
                dispatcher = dispatcher,
            )
            advanceUntilIdle()

            assertEquals(listOf(2, 4), viewModel.uiState.value.visibleChannels.map { it.streamId })
            assertEquals(listOf(2, 4), viewModel.uiState.value.allChannels.map { it.streamId })
            assertNull(viewModel.uiState.value.lastLiveChannel)
            viewModel.onMenuItemSelected(CatalogMenuIds.ALL)
            advanceUntilIdle()
            assertEquals(listOf(2, 4), viewModel.uiState.value.visibleChannels.map { it.streamId })
            val matches = viewModel.searchResults("France", CatalogMenuIds.ALL).first()
            assertEquals(listOf(2), matches.items.map { it.streamId })
        }
    }

    @Test
    fun repeatedPlayerRefreshKeepsTheSameProgrammeRequest() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(LiveCategory("news", "News", 0))
            val channels = listOf(LiveChannel(1, "One", "news", null, "live", null, 0))
            val response = CompletableDeferred<XtreamEpgResponseDto>()
            var requests = 0
            val api = object : XtreamApi by MirroringXtreamApi(categories, channels) {
                override suspend fun epg(streamId: Int): XtreamEpgResponseDto {
                    requests++
                    return response.await()
                }
            }
            val viewModel = LiveViewModel(
                repository = repositoryWith(categories, channels),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
                programmeRepository = LiveProgrammeRepository(api, dispatcher),
            )
            viewModel.loadProgrammes(1)
            advanceTimeBy(181)
            runCurrent()
            assertTrue(viewModel.programmeGuides.value[1]?.isLoading == true)

            viewModel.loadProgrammes(1)
            advanceTimeBy(181)
            runCurrent()
            assertEquals(1, requests)

            response.complete(XtreamEpgResponseDto())
            advanceUntilIdle()
            assertFalse(viewModel.programmeGuides.value.getValue(1).isLoading)
            assertNotNull(viewModel.programmeGuides.value.getValue(1).refreshedAtMillis)
            assertNull(viewModel.programmeGuides.value.getValue(1).errorMessage)
        }
    }

    @Test
    fun newProgrammeWindowReplacesQueuedWorkWithoutRestartingAnInFlightChannel() = runTest {
        withMainDispatcher { dispatcher ->
            val response = CompletableDeferred<XtreamEpgResponseDto>()
            val dispatched = mutableListOf<Int>()
            val api = object : XtreamApi by MirroringXtreamApi(emptyList(), emptyList()) {
                override suspend fun epg(streamId: Int): XtreamEpgResponseDto {
                    dispatched += streamId
                    return response.await()
                }
            }
            val viewModel = LiveViewModel(
                repository = repositoryWith(emptyList(), emptyList()),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
                programmeRepository = LiveProgrammeRepository(api, dispatcher),
            )

            viewModel.loadProgrammeWindow(listOf(1, 2, 3, 4, 5, 6))
            advanceTimeBy(181)
            assertEquals(listOf(1, 2, 3), dispatched)

            // All twelve visible channels must get a guide, including the bottom-right card.
            viewModel.loadProgrammeWindow(listOf(3, 7, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17))
            viewModel.loadProgrammes(3)
            advanceTimeBy(181)
            assertEquals(listOf(1, 2, 3), dispatched)

            response.complete(XtreamEpgResponseDto())
            advanceUntilIdle()

            assertEquals(listOf(1, 2, 3, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17), dispatched)
            assertNotNull(viewModel.programmeGuides.value.getValue(17).refreshedAtMillis)
        }
    }

    @Test
    fun searchPreviewRespectsScopeWithoutChangingTheCatalogue() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    listOf(LiveCategory("news", "Infos", 0), LiveCategory("sport", "Sport", 1)),
                    listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "Eurosport", "sport", null, "live", null, 1),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            val news = CatalogMenuIds.category("news")
            viewModel.onMenuItemSelected(news)
            advanceUntilIdle()

            assertTrue(viewModel.searchResults("eurosport", news).first().items.isEmpty())
            assertEquals(listOf(2), viewModel.searchResults("eurosport", CatalogMenuIds.ALL).first().items.map { it.streamId })
            assertEquals(news, viewModel.uiState.value.selectedMenuItemId)
            assertEquals("", viewModel.uiState.value.searchQuery)
        }
    }

    @Test
    fun fullCatalogIsVisibleOnStartupWithoutFavorites() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(
                LiveCategory("news", "News", 0),
                LiveCategory("sports", "Sports", 1),
            )
            val channels = listOf(
                LiveChannel(1, "France 24", "news", null, "live", null, 0),
                LiveChannel(2, "Eurosport", "sports", null, "live", null, 1),
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = categories,
                    channels = channels,
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    lastPlayback = mapOf(LibraryItemKind.Live to "2"),
                ),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(
                listOf(
                    CatalogMenuIds.ALL, CatalogMenuIds.FAVORITES,
                    CatalogMenuIds.category("news"), CatalogMenuIds.category("sports"),
                ),
                viewModel.uiState.value.menuItems.map { it.id },
            )
            assertNull(viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf("France 24", "Eurosport"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(channels[1].copy(popcornCategory = "Sport"), viewModel.uiState.value.lastLiveChannel)

            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()

            assertEquals("news", viewModel.uiState.value.selectedCategoryId)
            assertEquals(listOf("France 24"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(channels[1].copy(popcornCategory = "Sport"), viewModel.uiState.value.lastLiveChannel)
        }
    }

    @Test
    fun switchingCategorySourceKeepsFavoritesQualitiesAndUnclassifiedChannels() = runTest {
        withMainDispatcher { dispatcher ->
            val useThemes = MutableStateFlow(false)
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("sport", "FR| Sport", 0),
                        LiveCategory("fr", "FR| France", 1),
                        LiveCategory("loops", "FR| Ciné Collection", 2),
                    ),
                    channels = listOf(
                        LiveChannel(1, "Automoto", "sport", null, "live", null, 0),
                        LiveChannel(2, "France 2 SD", "fr", null, "live", null, 1),
                        LiveChannel(3, "France 2 HD", "fr", null, "live", null, 2),
                        LiveChannel(4, "Station inconnue", "fr", null, "live", null, 3),
                        LiveChannel(5, "Automoto", "loops", null, "created_live", null, 4),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
                popcornCategories = useThemes,
            )
            advanceUntilIdle()
            val state = viewModel.uiState
            val original = state.value.menuItems
            val all = state.value.allChannels
            assertEquals(setOf(1, 3, 4, 5), all.map { it.streamId }.toSet())
            viewModel.onMenuItemSelected(CatalogMenuIds.category("sport"))
            advanceUntilIdle()
            assertEquals(listOf(1), state.value.visibleChannels.map { it.streamId })

            useThemes.value = true
            advanceUntilIdle()
            assertEquals(CatalogMenuIds.ALL, state.value.selectedMenuItemId)
            assertEquals(all, state.value.visibleChannels)
            assertEquals(
                listOf("Toutes les chaînes", "Favoris", "Généralistes", "Sport", "Collections"),
                state.value.menuItems.map { it.title },
            )
            viewModel.onMenuItemSelected(CatalogMenuIds.theme("Généralistes"))
            advanceUntilIdle()
            assertEquals(3, state.value.visibleChannels.single().streamId)
            assertEquals(listOf(3, 2), state.value.variantsByChannelId.getValue(3).map { it.channel.streamId })
            viewModel.toggleFavorite(state.value.visibleChannels.single())
            assertEquals(listOf(5), viewModel.searchResults("Automoto", CatalogMenuIds.theme("Collections")).first().items.map { it.streamId })
            assertTrue(viewModel.searchResults("France", CatalogMenuIds.theme("Sport")).first().items.isEmpty())
            viewModel.selectFavorites()
            useThemes.value = false
            advanceUntilIdle()
            assertEquals(original, state.value.menuItems)
            assertEquals(CatalogMenuIds.FAVORITES, state.value.selectedMenuItemId)
            assertEquals(3, state.value.visibleChannels.single().streamId)
        }
    }

    @Test
    fun allChannelsKeepsProviderOrderWithOneTilePerStationAcrossCountries() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("be", "BE| Belgique", 0),
                        LiveCategory("sd", "|FR| France HEVC SD", 1),
                        LiveCategory("hd", "|FR| France HD", 2),
                    ),
                    channels = listOf(
                        LiveChannel(4, "Réseau A", "be", null, "live", null, 0),
                        LiveChannel(1, "Réseau A", "sd", null, "live", null, 1),
                        LiveChannel(2, "Média B", "sd", null, "live", null, 2),
                        LiveChannel(3, "Réseau A", "hd", null, "live", null, 3),
                        LiveChannel(5, "Réseau A H.265", "sd", null, "live", null, 4),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertEquals(
                listOf("Toutes les chaînes", "Favoris", "BE| Belgique", "|FR| France HEVC SD", "|FR| France HD"),
                viewModel.uiState.value.menuItems.map { it.title },
            )
            assertEquals(listOf(4, 3, 2), viewModel.uiState.value.visibleChannels.map { it.streamId })
            viewModel.onMenuItemSelected(CatalogMenuIds.category("sd"))
            advanceUntilIdle()

            val sd = viewModel.uiState.value
            assertEquals(listOf(1, 2), sd.visibleChannels.map { it.streamId })
            assertEquals(listOf(3, 1, 5), sd.sourcesByStreamId.getValue(1).map { it.channel.streamId })
            viewModel.toggleFavorite(sd.visibleChannels.first())
            viewModel.onMenuItemSelected(CatalogMenuIds.category("hd"))
            advanceUntilIdle()

            assertEquals(listOf(3), viewModel.uiState.value.visibleChannels.map { it.streamId })
            assertEquals(1, viewModel.uiState.value.favoriteSourceId(3))
            viewModel.selectFavorites()
            advanceUntilIdle()
            assertEquals(listOf(1), viewModel.uiState.value.visibleChannels.map { it.streamId })

            viewModel.onMenuItemSelected(CatalogMenuIds.ALL)
            advanceUntilIdle()

            val all = viewModel.uiState.value
            assertEquals(listOf(4, 3, 2), all.visibleChannels.map { it.streamId })
            assertEquals(listOf(3, 1, 5), all.variantsByChannelId.getValue(3).map { it.channel.streamId })
            assertEquals(listOf("HD", "SD", "HEVC"), all.sourcesByStreamId.getValue(3).map { it.qualityLabel })
        }
    }

    @Test
    fun profileCountryUnitesBouquetsWithoutLosingTheirIdsThemesOrFavoriteSources() = runTest {
        withMainDispatcher { dispatcher ->
            val useThemes = MutableStateFlow(false)
            val categories = listOf(
                LiveCategory("BE", "France", 0),
                LiveCategory("fr:01", "Belgique", 1),
                LiveCategory("other", "Belgique", 2),
            )
            val channels = listOf(
                LiveChannel(1, "Réseau HD", "BE", null, "live", null, 0),
                LiveChannel(2, "Réseau SD", "fr:01", null, "live", null, 1),
                LiveChannel(3, "Sports", "fr:01", null, "live", null, 2, popcornCategory = "Sport"),
                LiveChannel(4, "Réseau HD", "other", null, "live", null, 3),
                LiveChannel(5, "Première", "other", null, "live", null, 4, popcornCategory = "Généralistes"),
            )
            val viewModel = LiveViewModel(
                repositoryWith(categories, channels, CatalogMetadata(System.currentTimeMillis())),
                fakeUserLibraryRepository(favorites = mapOf(LibraryItemKind.Live to setOf("2"))),
                dispatcher,
                popcornCategories = useThemes,
            )
            viewModel.setViewerCountry("Belgique")
            advanceUntilIdle()
            val state = viewModel.uiState
            val country = state.value.menuItems[2]
            assertEquals(CatalogMenuIds.FAVORITES, state.value.selectedMenuItemId)
            assertEquals(listOf(2), state.value.visibleChannels.map { it.streamId })
            assertEquals(listOf(5, 4, 3), state.value.nationalChannels.map { it.streamId })
            assertEquals(
                listOf("Toutes les chaînes", "Favoris", "Belgique", "France", "Belgique · 1", "Belgique · 2"),
                state.value.menuItems.map { it.title },
            )
            assertEquals(categories.map { it.id }, state.value.menuItems.mapNotNull { it.categoryId })
            viewModel.onMenuItemSelected(country.id)
            advanceUntilIdle()
            assertEquals(listOf(4, 3, 5), state.value.visibleChannels.map { it.streamId })
            assertEquals(2, state.value.favoriteSourceId(4))
            assertEquals(4, state.value.guideStationId(2))
            assertEquals(1, state.value.guideStationId(1))
            fun programmeIds(menu: String) = channels.filter { state.value.matchesLiveMenu(menu, it) }.map { it.streamId }
            assertEquals(listOf(2, 3, 4, 5), programmeIds(country.id))
            assertEquals(listOf(2, 4), programmeIds(CatalogMenuIds.FAVORITES))
            assertEquals(listOf(2, 3), programmeIds(CatalogMenuIds.category("fr:01")))
            assertEquals(listOf(3), programmeIds(CatalogMenuIds.theme("Sport")))
            assertEquals(listOf(1, 2, 3, 4, 5), programmeIds(CatalogMenuIds.ALL))
            assertEquals(listOf(4, 2), state.value.sourcesByStreamId.getValue(4).map { it.channel.streamId })
            assertEquals(listOf(4), viewModel.searchResults("Réseau", country.id).first().items.map { it.streamId })

            viewModel.onMenuItemSelected(CatalogMenuIds.category("fr:01"))
            advanceUntilIdle()
            assertEquals(listOf(2, 3), state.value.visibleChannels.map { it.streamId })
            viewModel.onMenuItemSelected(country.id)
            useThemes.value = true
            advanceUntilIdle()
            assertEquals(country.id, state.value.selectedMenuItemId)
            assertEquals(listOf("Belgique", "Généralistes", "Sport"), state.value.menuItems.drop(2).map { it.title })
            viewModel.setViewerCountry("FR")
            advanceUntilIdle()
            assertEquals(CatalogMenuIds.ALL, state.value.selectedMenuItemId)
            assertEquals(CatalogMenuIds.category("BE"), state.value.menuItems[2].id)
            assertEquals(listOf(1), state.value.nationalChannels.map { it.streamId })
            assertEquals(listOf(1, 4, 3, 5), state.value.allChannels.map { it.streamId })
        }
    }

    @Test
    fun missingOrAmbiguousCountryKeepsOriginalOrderAndSingleMatchMovesOnlyItsOwnFilter() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(
                LiveCategory("CH", "01", 0),
                LiveCategory("BE", "France / Belgique", 1),
                LiveCategory("3", "", 2),
                LiveCategory("country:FR", "TV · Suisse", 3),
            )
            val viewModel = LiveViewModel(
                repositoryWith(
                    categories, categories.mapIndexed { i, c ->
                        LiveChannel(i + 1, "Réseau", c.id, null, "live", null, i, popcornLanguage = "fra")
                    },
                    CatalogMetadata(System.currentTimeMillis()),
                ),
                fakeUserLibraryRepository(), dispatcher,
            )
            val state = viewModel.uiState
            for (missing in listOf(null, "Autre pays", "France", "BE", "Luxembourg")) {
                viewModel.setViewerCountry(missing)
                advanceUntilIdle()
                assertEquals(categories.map { it.id }, state.value.menuItems.mapNotNull { it.categoryId })
                assertTrue(state.value.nationalChannels.isEmpty())
                assertEquals(listOf(1, 2, 3, 4), state.value.allChannels.map { it.streamId })
            }
            viewModel.onMenuItemSelected(CatalogMenuIds.category("3"))
            viewModel.setViewerCountry("Suisse")
            advanceUntilIdle()
            assertEquals("3", state.value.selectedCategoryId)
            assertEquals(listOf(3), state.value.visibleChannels.map { it.streamId })
            assertEquals(listOf("country:FR", "CH", "BE", "3"), state.value.menuItems.mapNotNull { it.categoryId })
            assertEquals(listOf(4), state.value.nationalChannels.map { it.streamId })
            viewModel.setViewerCountry(null)
            advanceUntilIdle()
            assertEquals(categories.map { it.id }, state.value.menuItems.mapNotNull { it.categoryId })
            assertEquals("3", state.value.selectedCategoryId)
        }
    }

    @Test
    fun menuUsesTheCatalogOrderAndFallsBackToAllWhenTheSelectedCategoryDisappears() = runTest {
        withMainDispatcher { dispatcher ->
            val categories = listOf(
                LiveCategory("42", "FR| INFORMATION", 0),
                LiveCategory("17", "Vide", 1),
                LiveCategory("8", "FR| ENFANTS FHD HD", 2),
                LiveCategory("18", "Séparateur", 3),
            )
            val channels = listOf(
                LiveChannel(1, "Gulli HD", "8", null, "live", null, 0),
                LiveChannel(2, "France 24", "42", null, "live", null, 1),
                LiveChannel(3, "▬▬ TV ▬▬", "18", null, "live", null, 2),
            )
            val store = FakeLiveCatalogStore(categories, channels, CatalogMetadata(System.currentTimeMillis()))
            val viewModel = LiveViewModel(
                repository = LiveCatalogRepository(MirroringXtreamApi(categories, channels), store),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            viewModel.onMenuItemSelected(CatalogMenuIds.category("42"))
            advanceUntilIdle()

            assertEquals(
                listOf("Toutes les chaînes", "Favoris", "FR| INFORMATION", "FR| ENFANTS FHD HD"),
                viewModel.uiState.value.menuItems.map { it.title },
            )
            assertEquals(listOf(2), viewModel.uiState.value.visibleChannels.map { it.streamId })
            viewModel.onMenuItemSelected(CatalogMenuIds.category("8"))
            advanceUntilIdle()
            assertEquals(listOf(1), viewModel.uiState.value.visibleChannels.map { it.streamId })

            store.replaceCatalog(categories.take(1), listOf(channels[1]), System.currentTimeMillis())
            advanceUntilIdle()
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(listOf(2), viewModel.uiState.value.visibleChannels.map { it.streamId })
        }
    }

    @Test
    fun globalSearchAndZappingKeepOneChannelPerGroupAndAllSourcesAccessible() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("fr", "France", 0), LiveCategory("other", "Infos", 1)),
                    channels = listOf(
                        LiveChannel(7, "BE| TF1 HD", "other", "logo", "live", null, 0),
                        LiveChannel(1, "TF1 FHD", "fr", "logo", "live", null, 1),
                        LiveChannel(2, "TF1 Séries Films HD", "fr", "logo", "live", null, 1),
                        LiveChannel(3, "TF1 HD", "fr", "logo", "live", null, 2),
                        LiveChannel(4, "TF1 SD", "fr", "logo", "live", null, 3),
                        LiveChannel(5, "TF1 Séries Films SD", "fr", "logo", "live", null, 4),
                        LiveChannel(6, "Actualités", "other", "logo", "live", null, 5),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            viewModel.onMenuItemSelected(CatalogMenuIds.FAVORITES)
            advanceUntilIdle()

            val results = viewModel.searchResults("tf1", CatalogMenuIds.ALL).first()
            assertEquals(
                listOf(3 to "TF1", 7 to "BE| TF1 HD", 2 to "TF1 Séries Films"),
                results.items.map { it.streamId to it.name },
            )
            val state = viewModel.uiState.value
            assertEquals(listOf(7, 3, 2, 6), state.allChannels.map { it.streamId })
            assertEquals(listOf(3, 1, 4), state.sourcesByStreamId.getValue(4).map { it.channel.streamId })
            assertEquals(listOf(2, 5), state.sourcesByStreamId.getValue(2).map { it.channel.streamId })
            assertTrue(state.visibleChannels.isEmpty())
        }
    }

    @Test
    fun searchKeepsSelectedCategoryUntilExplicitlyExpanded() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("news", "News", 0),
                        LiveCategory("sports", "Sports", 1),
                    ),
                    channels = listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "Eurosport", "sports", null, "live", null, 1),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()
            viewModel.onSearchChanged("euro")
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())
            assertEquals("news", viewModel.uiState.value.selectedCategoryId)

            viewModel.searchEverywhere()
            advanceUntilIdle()

            assertEquals(listOf("Eurosport"), viewModel.uiState.value.visibleChannels.map { it.name })
            assertEquals(CatalogMenuIds.ALL, viewModel.uiState.value.selectedMenuItemId)
            assertEquals(listOf("Eurosport"), viewModel.uiState.value.searchSuggestions)
            assertEquals("euro", viewModel.uiState.value.searchQuery)

            viewModel.onMenuItemSelected(CatalogMenuIds.category("news"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())

            viewModel.onSearchChanged("")
            advanceUntilIdle()

            assertEquals(listOf("France 24"), viewModel.uiState.value.visibleChannels.map { it.name })
        }
    }

    @Test
    fun searchSuggestionsComeFromCachedCatalog() = runTest {
        withMainDispatcher { dispatcher ->
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(
                        LiveCategory("news", "News", 0),
                        LiveCategory("sports", "Sports", 1),
                    ),
                    channels = listOf(
                        LiveChannel(1, "France 24", "news", null, "live", null, 0),
                        LiveChannel(2, "France 3", "news", null, "live", null, 1),
                        LiveChannel(3, "Eurosport", "sports", null, "live", null, 2),
                    ),
                ),
                userLibraryRepository = fakeUserLibraryRepository(
                    favorites = mapOf(LibraryItemKind.Live to setOf("1", "2", "3")),
                ),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.onSearchChanged("france")
            advanceUntilIdle()

            assertEquals(
                listOf("France 24", "France 3"),
                viewModel.uiState.value.searchSuggestions,
            )
        }
    }

    @Test
    fun silentRefreshDoesNotSetRefreshingState() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(
                categories = listOf(LiveCategory("news", "News", 0)),
                channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                blockedRefreshCall = 1,
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = api,
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            runCurrent()

            assertFalse(viewModel.uiState.value.isRefreshing)

            api.completeBlockedRefresh()
            advanceUntilIdle()
        }
    }

    @Test
    fun manualRefreshSetsRefreshingStateUntilRefreshCompletes() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(
                categories = listOf(LiveCategory("news", "News", 0)),
                channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                blockedRefreshCall = 2,
            )
            val viewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = api,
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()
            viewModel.refresh()
            runCurrent()

            assertTrue(viewModel.uiState.value.isRefreshing)
            viewModel.refresh()
            runCurrent()
            assertEquals(2, api.liveCategoriesCalls)

            api.completeBlockedRefresh()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isRefreshing)
            assertEquals(2, api.liveCategoriesCalls)
        }
    }

    @Test
    fun emptyCatalogStopsInitialLoadingAfterSuccessfulRefresh() = runTest {
        withMainDispatcher { dispatcher ->
            val api = BlockingXtreamApi(emptyList(), emptyList(), blockedRefreshCall = 1)
            val viewModel = LiveViewModel(
                repository = repositoryWith(emptyList(), emptyList(), api = api),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            runCurrent()
            assertTrue(viewModel.uiState.value.isInitialCatalogLoading)

            api.completeBlockedRefresh()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isInitialCatalogLoading)
            assertEquals(listOf("Toutes les chaînes", "Favoris"), viewModel.uiState.value.menuItems.map { it.title })
            assertTrue(viewModel.uiState.value.visibleChannels.isEmpty())
            assertNotNull(viewModel.uiState.value.metadata.lastSuccessfulRefreshAt)
        }
    }

    @Test
    fun refreshErrorIsBlockingOnlyWhenCacheIsEmpty() = runTest {
        withMainDispatcher { dispatcher ->
            val cachedViewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = listOf(LiveCategory("news", "News", 0)),
                    channels = listOf(LiveChannel(1, "France 24", "news", null, "live", null, 0)),
                    api = FailingXtreamApi(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )
            val emptyViewModel = LiveViewModel(
                repository = repositoryWith(
                    categories = emptyList(),
                    channels = emptyList(),
                    api = FailingXtreamApi(),
                ),
                userLibraryRepository = fakeUserLibraryRepository(),
                dispatcher = dispatcher,
            )

            advanceUntilIdle()

            assertNull(cachedViewModel.uiState.value.blockingError)
            assertEquals("network", cachedViewModel.uiState.value.metadata.lastRefreshError)
            assertEquals("network", emptyViewModel.uiState.value.blockingError)
            assertFalse(emptyViewModel.uiState.value.isInitialCatalogLoading)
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

internal fun repositoryWith(
    categories: List<LiveCategory>,
    channels: List<LiveChannel>,
    metadata: CatalogMetadata = CatalogMetadata(),
    api: XtreamApi = MirroringXtreamApi(categories, channels),
): LiveCatalogRepository =
    LiveCatalogRepository(
        api = api,
        store = FakeLiveCatalogStore(
            initialCategories = categories,
            initialChannels = channels,
            initialMetadata = metadata,
        ),
    )

private class FakeLiveCatalogStore(
    initialCategories: List<LiveCategory> = emptyList(),
    initialChannels: List<LiveChannel> = emptyList(),
    initialMetadata: CatalogMetadata = CatalogMetadata(),
) : LiveCatalogStore {
    override val categories = MutableStateFlow(initialCategories)
    override val channels = MutableStateFlow(initialChannels)
    override val metadata = MutableStateFlow(initialMetadata)

    override suspend fun replaceCatalog(
        categories: List<LiveCategory>,
        channels: List<LiveChannel>,
        refreshedAtMillis: Long,
    ) {
        this.categories.value = categories
        this.channels.value = channels
        metadata.value = CatalogMetadata(lastSuccessfulRefreshAt = refreshedAtMillis)
    }

    override suspend fun recordRefreshError(message: String) {
        metadata.value = metadata.value.copy(lastRefreshError = message)
    }
}

private open class MirroringXtreamApi(
    private val categories: List<LiveCategory>,
    private val channels: List<LiveChannel>,
) : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = XtreamAccountResponseDto()

    open override suspend fun liveCategories(): List<XtreamLiveCategoryDto> =
        categories.map { category ->
            XtreamLiveCategoryDto(
                categoryId = category.id,
                categoryName = category.name,
            )
        }

    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> =
        channels
            .filter { channel -> categoryId == null || channel.categoryId == categoryId }
            .map { channel ->
                XtreamLiveStreamDto(
                    num = channel.sortOrder,
                    name = channel.name,
                    streamType = channel.streamType,
                    streamId = channel.streamId,
                    streamIcon = channel.streamIcon,
                    added = channel.added,
                    categoryId = channel.categoryId,
                )
            }

    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = emptyList()
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = XtreamVodInfoResponseDto()
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = emptyList()
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = emptyList()
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = XtreamSeriesInfoResponseDto()
}

private class BlockingXtreamApi(
    categories: List<LiveCategory>,
    channels: List<LiveChannel>,
    private val blockedRefreshCall: Int,
) : MirroringXtreamApi(categories, channels) {
    private val refreshGate = CompletableDeferred<Unit>()
    var liveCategoriesCalls = 0
        private set

    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> {
        liveCategoriesCalls += 1
        if (liveCategoriesCalls == blockedRefreshCall) {
            refreshGate.await()
        }
        return super.liveCategories()
    }

    fun completeBlockedRefresh() {
        refreshGate.complete(Unit)
    }
}

private class FailingXtreamApi : XtreamApi {
    override suspend fun account(): XtreamAccountResponseDto = error("network")
    override suspend fun liveCategories(): List<XtreamLiveCategoryDto> = error("network")
    override suspend fun liveStreams(categoryId: String?): List<XtreamLiveStreamDto> = error("network")
    override suspend fun vodCategories(): List<XtreamMediaCategoryDto> = error("network")
    override suspend fun vodStreams(categoryId: String?): List<XtreamVodStreamDto> = error("network")
    override suspend fun vodInfo(vodId: Int): XtreamVodInfoResponseDto = error("network")
    override suspend fun seriesCategories(): List<XtreamMediaCategoryDto> = error("network")
    override suspend fun series(categoryId: String?): List<XtreamSeriesDto> = error("network")
    override suspend fun seriesInfo(seriesId: Int): XtreamSeriesInfoResponseDto = error("network")
}
