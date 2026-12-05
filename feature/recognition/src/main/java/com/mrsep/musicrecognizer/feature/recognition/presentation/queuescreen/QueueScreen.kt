package com.mrsep.musicrecognizer.feature.recognition.presentation.queuescreen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrsep.musicrecognizer.core.ui.components.LoadingStub
import com.mrsep.musicrecognizer.core.ui.components.ScrollToTopFloatingActionButton
import com.mrsep.musicrecognizer.core.ui.components.rememberMultiSelectionState
import com.mrsep.musicrecognizer.core.ui.components.rememberScrollToTopNestedScrollConnection
import com.mrsep.musicrecognizer.feature.recognition.presentation.model.PlayerStatusUi

@Composable
internal fun QueueScreen(
    viewModel: QueueScreenViewModel = hiltViewModel(),
    onNavigateToTrackScreen: (trackId: String) -> Unit
) {
    val topBarBehaviour = TopAppBarDefaults.pinnedScrollBehavior()
    val screenUiState by viewModel.screenUiStateFlow.collectAsStateWithLifecycle()

    when (val uiState = screenUiState) {
        QueueScreenUiState.Loading -> Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface)
                .fillMaxSize()
        ) {
            QueueScreenLoadingTopBar(scrollBehavior = topBarBehaviour)
            LoadingStub(modifier = Modifier.fillMaxSize())
        }

        is QueueScreenUiState.Success -> {
            val context = LocalContext.current
            val density = LocalDensity.current
            val playerStatus by viewModel.playerStatusFlow.collectAsStateWithLifecycle()
            LaunchedEffect(playerStatus) {
                val error = (playerStatus as? PlayerStatusUi.Error) ?: return@LaunchedEffect
                Toast.makeText(context, error.message, Toast.LENGTH_LONG).show()
                viewModel.resetPlayerError()
            }
            val multiSelectionState = rememberMultiSelectionState<Int>(uiState.recognitionList)
            BackHandler(
                enabled = multiSelectionState.hasSelected,
                onBack = multiSelectionState::deselectAll
            )

            var deleteDialogVisible by rememberSaveable(uiState.recognitionList) {
                mutableStateOf(false)
            }
            var deletionInProgress by rememberSaveable(uiState.recognitionList) {
                mutableStateOf(false)
            }
            Column(
                modifier = Modifier
                    .background(color = MaterialTheme.colorScheme.surface)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                QueueScreenTopBar(
                    isQueueEmpty = uiState.recognitionList.isEmpty(),
                    isMultiselectEnabled = multiSelectionState.hasSelected,
                    selectedCount = multiSelectionState.selectedCount,
                    totalCount = uiState.recognitionList.size,
                    onSelectAll = {
                        multiSelectionState.select(uiState.recognitionList.map { it.id })
                    },
                    onDeselectAll = multiSelectionState::deselectAll,
                    onCancelSelected = {
                        viewModel.cancelRecognitions(multiSelectionState.getSelected())
                    },
                    onDeleteSelected = { deleteDialogVisible = true },
                    useGridLayout = uiState.useGridLayout,
                    onChangeUseGridLayout = viewModel::setUseGridLayout,
                    showCreationDate = uiState.showCreationDate,
                    onChangeShowCreationDate = viewModel::setShowCreationDate,
                    scrollBehavior = topBarBehaviour,
                )
                var pausePopupHeight by remember { mutableStateOf(0.dp) }
                val lazyListState = rememberLazyListState()
                val lazyGridState = rememberLazyGridState()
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
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .nestedScroll(scrollToTopConnection),
                ) {
                    AnimatedContent(
                        targetState = uiState.useGridLayout,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220, delayMillis = 90))
                                .togetherWith(fadeOut(animationSpec = tween(90)))
                        },
                        label = "Layout",
                    ) { useGrid ->
                        if (useGrid) {
                            RecognitionLazyGrid(
                                lazyGridState = lazyGridState,
                                recognitionList = uiState.recognitionList,
                                showCreationDate = uiState.showCreationDate,
                                multiSelectionState = multiSelectionState,
                                onNavigateToTrackScreen = onNavigateToTrackScreen,
                                onEnqueueRecognition = viewModel::enqueueRecognition,
                                onCancelRecognition = viewModel::cancelRecognition,
                                onDeleteEnqueued = viewModel::cancelAndDeleteRecognition,
                                onRenameEnqueued = viewModel::renameRecognition,
                                playerStatus = playerStatus,
                                onStartPlayRecord = viewModel::startAudioPlayer,
                                onStopPlayRecord = viewModel::stopAudioPlayer,
                                extraBottomContentPadding = pausePopupHeight,
                                modifier = Modifier
                                    .nestedScroll(topBarBehaviour.nestedScrollConnection)
                                    .fillMaxSize()
                            )
                        } else {
                            RecognitionLazyColumn(
                                lazyListState = lazyListState,
                                recognitionList = uiState.recognitionList,
                                showCreationDate = uiState.showCreationDate,
                                multiSelectionState = multiSelectionState,
                                onNavigateToTrackScreen = onNavigateToTrackScreen,
                                onEnqueueRecognition = viewModel::enqueueRecognition,
                                onCancelRecognition = viewModel::cancelRecognition,
                                onDeleteEnqueued = viewModel::cancelAndDeleteRecognition,
                                onRenameEnqueued = viewModel::renameRecognition,
                                playerStatus = playerStatus,
                                onStartPlayRecord = viewModel::startAudioPlayer,
                                onStopPlayRecord = viewModel::stopAudioPlayer,
                                extraBottomContentPadding = pausePopupHeight,
                                modifier = Modifier
                                    .nestedScroll(topBarBehaviour.nestedScrollConnection)
                                    .fillMaxSize()
                            )
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.recognitionList.isEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        EmptyQueueMessage(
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
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = pausePopupHeight),
                    )

                    val slideSpec = tween<IntOffset>(250, easing = FastOutSlowInEasing)
                    val fadeSpec = tween<Float>(200, easing = FastOutSlowInEasing)
                    AnimatedContent(
                        targetState = uiState.queuePauseReason,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .onSizeChanged {
                                pausePopupHeight = with(density) { it.height.toDp() }
                            }
                        ,
                        contentAlignment = Alignment.BottomCenter,
                        transitionSpec = {
                            (slideInVertically(slideSpec) { it } + fadeIn(fadeSpec))
                                .togetherWith(slideOutVertically(slideSpec) { it } + fadeOut(fadeSpec))
                        },
                        label = "QueuePausedPopup",
                    ) { reason ->
                        if (reason != QueuePauseReason.None) {
                            QueuePausedPopup(
                                reason = reason,
                                onAllowLowBattery = viewModel::allowLowBatteryThisTime,
                            )
                        }
                    }
                }
            }
            if (deleteDialogVisible) {
                DeleteSelectedDialog(
                    onDeleteClick = {
                        deletionInProgress = true
                        viewModel.cancelAndDeleteRecognitions(multiSelectionState.getSelected())
                    },
                    onDismissClick = { deleteDialogVisible = false },
                    inProgress = deletionInProgress
                )
            }
        }
    }
}
