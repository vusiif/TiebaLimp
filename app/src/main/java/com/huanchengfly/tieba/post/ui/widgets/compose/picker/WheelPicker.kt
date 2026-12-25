package com.huanchengfly.tieba.post.ui.widgets.compose.picker

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.pxToDp
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun <T> WheelPicker(
    modifier: Modifier = Modifier,
    items: List<T> = emptyList(),
    selectedItem: T? = null,
    itemHeight: Dp = 32.dp,
    divider: NumberPickerDivider = NumberPickerDivider(),
    itemStyles: ItemStyles = ItemStyles(),
    onItemChanged: (T) -> Unit = {},
    itemToString: (T) -> String = { it.toString() }
) {
    val scope = rememberCoroutineScope()
    var currItem by remember { mutableStateOf(selectedItem) }
    var listHeightInPixels by remember { mutableIntStateOf(0) }
    var itemHeightInPixels by remember { mutableIntStateOf(0) }
    val currentOnItemChanged by rememberUpdatedState(onItemChanged)

    val listState = rememberSaveable(saver = LazyListState.Saver) {
        if (items.isNotEmpty()) {
            val centerList = Int.MAX_VALUE / 2 - (Int.MAX_VALUE / 2) % items.size
            val selectedIndex = selectedItem?.let { items.indexOf(selectedItem) } ?: 0
            LazyListState(
                firstVisibleItemIndex = centerList + selectedIndex
            )
        } else {
            LazyListState()
        }
    }
    val currentVisibleIndex by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    LaunchedEffect(listState, itemHeightInPixels, items) {
        if (itemHeightInPixels <= 0 || items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }.collect { (scrolling, _, scrollOffset) ->
            if (!scrolling && abs(scrollOffset - itemHeightInPixels / 2) > 1) {
                val needScrollTop = -scrollOffset + itemHeightInPixels / 2
                listState.animateScrollBy(needScrollTop.toFloat())
                val settledItem = items[listState.firstVisibleItemIndex % items.size]
                if (settledItem != currItem) {
                    currItem = settledItem
                    currentOnItemChanged(settledItem)
                }
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (items.isNotEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(top = (listHeightInPixels / 2).pxToDp().dp),
                state = listState,
                modifier = Modifier
                    .fillMaxWidth(1f)
                    .onGloballyPositioned {
                        if (listHeightInPixels < itemHeightInPixels) {
                            listHeightInPixels = it.size.height
                        }
                    }
            ) {
                items(Int.MAX_VALUE) { i ->
                    val index = i % items.size
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth(1f)
                            .height(itemHeight)
                            .onGloballyPositioned {
                                if (itemHeightInPixels == 0) {
                                    itemHeightInPixels = it.size.height
                                }
                            }
                    ) {
                        Text(
                            text = itemToString(items[index]),
                            style = if (i == currentVisibleIndex) itemStyles.selectedTextStyle else itemStyles.defaultTextStyle
                        )
                    }
                }
            }
        }
        if (divider.showed) {
            HorizontalDivider(
                color = divider.color,
                modifier = Modifier
                    .fillMaxWidth(1f)
                    .padding(start = divider.indent * 2)
                    .offset(y = -itemHeight / 2)
                    .offset(x = -divider.indent),
                thickness = divider.thickness,
            )
            HorizontalDivider(
                color = divider.color,
                modifier = Modifier
                    .fillMaxWidth(1f)
                    .padding(start = divider.indent * 2)
                    .offset(y = itemHeight / 2)
                    .offset(x = -divider.indent),
                thickness = divider.thickness,
            )
        }
    }
}

@Immutable
class NumberPickerDivider(
    val showed: Boolean = false,
    val color: Color = Color.Transparent,
    val thickness: Dp = 1.dp,
    val indent: Dp = 0.dp
)

@Immutable
class ItemStyles(
    val defaultTextStyle: TextStyle = TextStyle.Default,
    val selectedTextStyle: TextStyle = TextStyle.Default
)