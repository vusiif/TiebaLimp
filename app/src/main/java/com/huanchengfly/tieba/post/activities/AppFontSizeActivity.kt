package com.huanchengfly.tieba.post.activities

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.TranslucentThemeBackground
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import kotlin.math.roundToInt

class AppFontSizeActivity : BaseComposeActivity() {
    private var oldFontSize: Float = DEFAULT_FONT_SCALE
    private var finished: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        oldFontSize = appPreferences.fontScale
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun Content() {
        val initialProgress = remember {
            (((appPreferences.fontScale * 1000f - FONT_SCALE_MIN * 1000f) / (FONT_SCALE_STEP * 1000f)).roundToInt())
                .coerceIn(0, MAX_STEP)
        }
        var progress by remember { mutableIntStateOf(initialProgress) }
        val fontScale = FONT_SCALE_MIN + progress * FONT_SCALE_STEP
        val sizeTextRes = remember(progress) {
            SIZE_TEXT_MAPPING.entries.firstOrNull { progress in it.value }?.key
                ?: R.string.text_size_default
        }

        TranslucentThemeBackground {
            MyScaffold(
                topBar = {
                    TitleCentredToolbar(
                        title = {
                            Text(
                                text = stringResource(id = R.string.title_custom_font_size),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        navigationIcon = {
                            BackNavigationIcon(onBackPressed = { finish() })
                        },
                    )
                },
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp))
                                    .background(ExtendedTheme.colors.primary)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.bubble_want_change_font_size),
                                    color = ExtendedTheme.colors.onAccent,
                                    fontSize = (15f * fontScale).sp,
                                    lineHeight = (22f * fontScale).sp,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp))
                                    .background(ExtendedTheme.colors.card)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.bubble_change_font_size),
                                    color = ExtendedTheme.colors.text,
                                    fontSize = (15f * fontScale).sp,
                                    lineHeight = (22f * fontScale).sp,
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ExtendedTheme.colors.card,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(id = sizeTextRes),
                                color = ExtendedTheme.colors.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = (16f * fontScale).sp,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            @OptIn(ExperimentalMaterial3Api::class)
                            val sliderState = rememberSliderState(
                                value = progress.toFloat(),
                                steps = MAX_STEP - 1,
                                trackRange = 0f..MAX_STEP.toFloat(),
                            )
                            @OptIn(ExperimentalMaterial3Api::class)
                            Slider(
                                state = sliderState,
                                onValueChange = { raw ->
                                    sliderState.value = raw
                                    val newStep = raw.roundToInt().coerceIn(0, MAX_STEP)
                                    if (newStep != progress) {
                                        progress = newStep
                                        appPreferences.fontScale = FONT_SCALE_MIN + newStep * FONT_SCALE_STEP
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun finish() {
        if (!finished && oldFontSize != appPreferences.fontScale) {
            finished = true
            toastShort(R.string.toast_after_change_will_restart)
            App.INSTANCE.removeAllActivity()
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                startActivity(it)
            }
        }
        super.finish()
    }

    companion object {
        const val FONT_SCALE_MIN = 0.8f
        const val FONT_SCALE_MAX = 1.3f
        const val FONT_SCALE_STEP = 0.05f
        const val DEFAULT_FONT_SCALE = 1f
        private const val MAX_STEP = 10

        val SIZE_TEXT_MAPPING = mapOf(
            R.string.text_size_small to 0..1,
            R.string.text_size_little_small to 2..3,
            R.string.text_size_default to 4..4,
            R.string.text_size_little_large to 5..6,
            R.string.text_size_large to 7..8,
            R.string.text_size_very_large to 9..10,
        )
    }
}
