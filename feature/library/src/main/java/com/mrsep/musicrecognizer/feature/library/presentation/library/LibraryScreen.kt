package com.mrsep.musicrecognizer.feature.library.presentation.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrsep.musicrecognizer.core.domain.preferences.TrackFilter
import com.mrsep.musicrecognizer.core.ui.components.LoadingStub
import com.mrsep.musicrecognizer.core.ui.components.ScrollToTopFloatingActionButton
import com.mrsep.musicrecognizer.core.ui.components.rememberMultiSelectionState
import com.mrsep.musicrecognizer.core.ui.components.rememberScrollToTopNestedScrollConnection
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    onNavigateToTrack: (trackId: String) -> Unit,
    onNavigateToLibrarySearch: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val scope = rememberCoroutineScope()
    val screenUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val multiSelectionState = rememberMultiSelectionState<String>(screenUiState)
    var showFilterBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable(screenUiState) { mutableStateOf(false) }
    var deletionInProgress by rememberSaveable(screenUiState) { mutableStateOf(false) }
    val topBarBehaviour = TopAppBarDefaults.pinnedScrollBehavior()

    BackHandler(
        enabled = multiSelectionState.hasSelected,
        onBack = multiSelectionState::deselectAll
    )

    when (val uiState = screenUiState) {
        LibraryUiState.Loading -> Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface)
                .fillMaxSize()
        ) {
            LibraryScreenLoadingTopBar(scrollBehavior = topBarBehaviour)
            LoadingStub(modifier = Modifier.fillMaxSize())
        }

        is LibraryUiState.Success -> Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface)
                .fillMaxSize()
        ) {
            LibraryScreenTopBar(
                isLibraryEmpty = uiState.isEmptyLibrary,
                isFilterApplied = uiState.trackFilter.isDefault.not(),
                isMultiselectEnabled = multiSelectionState.hasSelected,
                selectedCount = multiSelectionState.selectedCount,
                totalCount = uiState.trackList.size,
                onSearchClick = onNavigateToLibrarySearch,
                onFilterClick = { showFilterBottomSheet = !showFilterBottomSheet },
                onDeleteClick = { showDeleteDialog = true },
                onSelectAll = { multiSelectionState.select(uiState.trackList.map { it.id }) },
                onDeselectAll = multiSelectionState::deselectAll,
                useGridLayout = uiState.useGridLayout,
                onChangeUseGridLayout = viewModel::setUseGrid,
                showRecognitionDate = uiState.showRecognitionDate,
                onChangeShowRecognitionDate = viewModel::setShowRecognitionDate,
                onSetAllViewed = viewModel::setAllViewed,
                scrollBehavior = topBarBehaviour
            )
            val lazyGridState = rememberLazyGridState()
            val lazyListState = rememberLazyListState()
            val scrollToTopConnection = rememberScrollToTopNestedScrollConnection()
            var syncScrollOnLayoutChange by remember { mutableStateOf(false) }
            SideEffect(uiState.useGridLayout) {
                if (!syncScrollOnLayoutChange) {
                    syncScrollOnLayoutChange = true
                    return@SideEffect
                }
                if (uiState.useGridLayout) {
                    val anchorIndex = lazyListState.firstVisibleItemIndex
                    if (lazyGridState.firstVisibleItemIndex != anchorIndex) {
                        lazyGridState.requestScrollToItem(anchorIndex)
                    }
                } else {
                    val anchorIndex = lazyGridState.firstVisibleItemIndex
                    if (lazyListState.firstVisibleItemIndex != anchorIndex) {
                        lazyListState.requestScrollToItem(anchorIndex)
                    }
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .nestedScroll(scrollToTopConnection)
                    .clipToBounds()
                    .fillMaxSize()
            ) {
                var newFilterApplied by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(uiState.trackFilter, uiState.useGridLayout) {
                    if (!newFilterApplied) return@LaunchedEffect
                    if (uiState.useGridLayout) {
                        lazyListState.requestScrollToItem(0)
                        lazyGridState.animateScrollToItem(0)
                    } else {
                        lazyGridState.requestScrollToItem(0)
                        lazyListState.animateScrollToItem(0)
                    }
                    topBarBehaviour.state.contentOffset = 0f
                    newFilterApplied = false
                }
                AnimatedContent(
                    targetState = uiState.useGridLayout,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220, delayMillis = 90))
                            .togetherWith(fadeOut(animationSpec = tween(90)))
                    },
                    label = "Layout",
                ) { useGrid ->
                    if (useGrid) {
                        TrackLazyGrid(
                            trackList = uiState.trackList,
                            onTrackClick = onNavigateToTrack,
                            lazyGridState = lazyGridState,
                            multiSelectionState = multiSelectionState,
                            showRecognitionDate = uiState.showRecognitionDate,
                            modifier = Modifier
                                .nestedScroll(topBarBehaviour.nestedScrollConnection)
                                .fillMaxSize()
                        )
                    } else {
                        TrackLazyColumn(
                            trackList = uiState.trackList,
                            onTrackClick = onNavigateToTrack,
                            lazyListState = lazyListState,
                            multiSelectionState = multiSelectionState,
                            showRecognitionDate = uiState.showRecognitionDate,
                            modifier = Modifier
                                .nestedScroll(topBarBehaviour.nestedScrollConnection)
                                .fillMaxSize()
                        )
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.isEmptyLibrary && uiState.trackList.isEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    NoFilteredTracksMessage(
                        modifier = Modifier
                            .background(color = MaterialTheme.colorScheme.surface)
                            .fillMaxSize()
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.isEmptyLibrary,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    EmptyLibraryMessage(
                        modifier = Modifier
                            .background(color = MaterialTheme.colorScheme.surface)
                            .fillMaxSize()
                    )
                }

                ScrollToTopFloatingActionButton(
                    scrollConnection = scrollToTopConnection,
                    lazyListState = lazyListState,
                    lazyGridState = lazyGridState,
                    useGridLayout = uiState.useGridLayout,
                    onScrolledToStart = { topBarBehaviour.state.contentOffset = 0f },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )

                val filterSheetState = rememberBottomSheetState(
                    initialValue = SheetValue.Hidden,
                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                )

                fun hideFilterSheet(newTrackFilter: TrackFilter) {
                    scope.launch { filterSheetState.hide() }.invokeOnCompletion {
                        if (!filterSheetState.isVisible) {
                            showFilterBottomSheet = false
                        }
                        newFilterApplied = true
                        viewModel.applyFilter(newTrackFilter)
                    }
                }
                if (showFilterBottomSheet) {
                    val filterState = rememberTrackFilterState(uiState.trackFilter)
                    TrackFilterBottomSheet(
                        sheetState = filterSheetState,
                        filterState = filterState,
                        onDismissRequest = { showFilterBottomSheet = false },
                        onApplyClick = {
                            val newFilter = filterState.makeFilter()
                            hideFilterSheet(newFilter)
                        }
                    )
                }

                if (showDeleteDialog) {
                    DeleteSelectedDialog(
                        onDeleteClick = {
                            deletionInProgress = true
                            val selectedIds = multiSelectionState.getSelected()
                            viewModel.deleteTracks(selectedIds)
                        },
                        onDismissClick = { showDeleteDialog = false },
                        inProgress = deletionInProgress
                    )
                }
            }
        }
    }
}
