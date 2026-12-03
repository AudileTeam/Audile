package com.mrsep.musicrecognizer.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mrsep.musicrecognizer.core.strings.R as StringsR
import com.mrsep.musicrecognizer.core.ui.R as UiR
import kotlinx.coroutines.launch

@Stable
class ScrollToTopNestedScrollConnection internal constructor(
    private val thresholdPx: Float,
    scrollingTowardStartState: MutableState<Boolean>,
) : NestedScrollConnection {

    internal var scrollingTowardStart by scrollingTowardStartState
        private set

    private var accumulated = 0f

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val dy = consumed.y
        if (dy == 0f) return Offset.Zero
        if (accumulated != 0f && (dy > 0f) != (accumulated > 0f)) {
            accumulated = 0f
        }
        accumulated += dy
        if (accumulated >= thresholdPx) {
            accumulated = thresholdPx
            scrollingTowardStart = true
        } else if (accumulated <= -thresholdPx) {
            accumulated = -thresholdPx
            scrollingTowardStart = false
        }
        return Offset.Zero
    }

    internal fun onReachedStart() {
        accumulated = 0f
        scrollingTowardStart = false
    }
}

@Composable
fun rememberScrollToTopNestedScrollConnection(): ScrollToTopNestedScrollConnection {
    val scrollingTowardStart = rememberSaveable { mutableStateOf(false) }
    val thresholdPx = with(LocalDensity.current) { ScrollDirectionThreshold.toPx() }
    return remember(thresholdPx, scrollingTowardStart) {
        ScrollToTopNestedScrollConnection(thresholdPx, scrollingTowardStart)
    }
}

@Composable
fun ScrollToTopFloatingActionButton(
    scrollConnection: ScrollToTopNestedScrollConnection,
    lazyListState: LazyListState,
    lazyGridState: LazyGridState,
    useGridLayout: Boolean,
    modifier: Modifier = Modifier,
    onScrolledToStart: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val atListStart = if (useGridLayout) {
        !lazyGridState.canScrollBackward
    } else {
        !lazyListState.canScrollBackward
    }
    val visibleLine by remember(lazyListState, lazyGridState, useGridLayout) {
        computedStateOf { firstVisibleLine(useGridLayout, lazyListState, lazyGridState) }
    }
    val scrollingTowardStart = scrollConnection.scrollingTowardStart
    var visible by rememberSaveable { mutableStateOf(false) }
    // RevealFromLine only opens the button. Once shown, it stays while scrolling
    // toward the start until the list is back at the top or the user scrolls forward.
    LaunchedEffect(atListStart, visibleLine, scrollingTowardStart) {
        if (atListStart) scrollConnection.onReachedStart()
        visible = when {
            atListStart || !scrollingTowardStart -> false
            visibleLine >= RevealFromLine -> true
            else -> visible
        }
    }
    val slideSpec = tween<IntOffset>(durationMillis = 250, easing = FastOutSlowInEasing)
    val fadeSpec = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(slideSpec) { fullHeight -> fullHeight } + fadeIn(fadeSpec),
        exit = slideOutVertically(slideSpec) { fullHeight -> fullHeight } + fadeOut(fadeSpec),
        modifier = modifier.padding(FabMargin),
    ) {
        FloatingActionButton(
            onClick = {
                scope.launch {
                    if (useGridLayout) {
                        lazyGridState.animateScrollToItem(0)
                    } else {
                        lazyListState.animateScrollToItem(0)
                    }
                    onScrolledToStart()
                }
            },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            elevation = FloatingActionButtonDefaults.loweredElevation(),
            modifier = Modifier.size(FabSize)
        ) {
            Icon(
                painter = painterResource(UiR.drawable.outline_keyboard_arrow_up_24),
                contentDescription = stringResource(StringsR.string.scroll_to_top),
            )
        }
    }
}

private fun firstVisibleLine(
    useGridLayout: Boolean,
    lazyListState: LazyListState,
    lazyGridState: LazyGridState,
): Int = if (useGridLayout) {
    lazyGridState.layoutInfo.visibleItemsInfo
        .firstOrNull { it.row >= 0 }
        ?.row ?: 0
} else {
    lazyListState.firstVisibleItemIndex
}

private const val RevealFromLine = 1
private val ScrollDirectionThreshold = 48.dp
private val FabMargin = 16.dp
private val FabSize = 48.dp
