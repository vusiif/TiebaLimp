package com.huanchengfly.tieba.post.ui.page

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.ui.common.theme.compose.TonalPalette
import com.huanchengfly.tieba.post.ui.common.theme.compose.dynamicTonalPalette
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private fun TonalPalette.toColorEntries(): ImmutableList<Pair<String, Color>> = persistentListOf(
    "neutral0" to neutral0,
    "neutral10" to neutral10,
    "neutral100" to neutral100,
    "neutral20" to neutral20,
    "neutral30" to neutral30,
    "neutral40" to neutral40,
    "neutral50" to neutral50,
    "neutral60" to neutral60,
    "neutral70" to neutral70,
    "neutral80" to neutral80,
    "neutral90" to neutral90,
    "neutral95" to neutral95,
    "neutral99" to neutral99,
    "neutralVariant0" to neutralVariant0,
    "neutralVariant10" to neutralVariant10,
    "neutralVariant100" to neutralVariant100,
    "neutralVariant20" to neutralVariant20,
    "neutralVariant30" to neutralVariant30,
    "neutralVariant40" to neutralVariant40,
    "neutralVariant50" to neutralVariant50,
    "neutralVariant60" to neutralVariant60,
    "neutralVariant70" to neutralVariant70,
    "neutralVariant80" to neutralVariant80,
    "neutralVariant90" to neutralVariant90,
    "neutralVariant95" to neutralVariant95,
    "neutralVariant99" to neutralVariant99,
    "primary0" to primary0,
    "primary10" to primary10,
    "primary100" to primary100,
    "primary20" to primary20,
    "primary30" to primary30,
    "primary40" to primary40,
    "primary50" to primary50,
    "primary60" to primary60,
    "primary70" to primary70,
    "primary80" to primary80,
    "primary90" to primary90,
    "primary95" to primary95,
    "primary99" to primary99,
    "secondary0" to secondary0,
    "secondary10" to secondary10,
    "secondary100" to secondary100,
    "secondary20" to secondary20,
    "secondary30" to secondary30,
    "secondary40" to secondary40,
    "secondary50" to secondary50,
    "secondary60" to secondary60,
    "secondary70" to secondary70,
    "secondary80" to secondary80,
    "secondary90" to secondary90,
    "secondary95" to secondary95,
    "secondary99" to secondary99,
    "tertiary0" to tertiary0,
    "tertiary10" to tertiary10,
    "tertiary100" to tertiary100,
    "tertiary20" to tertiary20,
    "tertiary30" to tertiary30,
    "tertiary40" to tertiary40,
    "tertiary50" to tertiary50,
    "tertiary60" to tertiary60,
    "tertiary70" to tertiary70,
    "tertiary80" to tertiary80,
    "tertiary90" to tertiary90,
    "tertiary95" to tertiary95,
    "tertiary99" to tertiary99,
)

@Destination<RootGraph>
@Composable
fun MonetTestPage() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Text(text = "Only available on Android 12+")
        return
    }
    val context = LocalContext.current
    val tonalPalette = remember { dynamicTonalPalette(context) }
    val colorEntries = remember(tonalPalette) { tonalPalette.toColorEntries() }
    LazyColumn {
        items(colorEntries, key = { it.first }) { (name, color) ->
            Row {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(color = color)
                )
                Text(text = name)
            }
        }
    }
}