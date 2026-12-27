package com.huanchengfly.tieba.post.ui.page.user.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import com.huanchengfly.tieba.post.ui.icons.rounded.PhotoCamera
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.github.panpf.sketch.AsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BaseTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.CounterTextField
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder
import com.huanchengfly.tieba.post.utils.StringUtil

@Composable
fun EditProfileCard(
    portrait: String,
    name: String,
    nickName: String,
    sex: Int,
    intro: String,
    loading: Boolean,
    modifier: Modifier = Modifier,
    onNickNameChange: ((String) -> Unit)? = null,
    onIntroChange: ((String) -> Unit)? = null,
    onUploadPortrait: (() -> Unit)? = null,
    onModifySex: (() -> Unit)? = null,
    color: Color = ExtendedTheme.colors.background,
) {
    val context = LocalContext.current
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .padding(dimensionResource(id = R.dimen.card_margin))
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .align(Alignment.CenterHorizontally)
                    .placeholder(visible = loading)
            ) {
                AsyncImage(
                    uri = StringUtil.getAvatarUrl(portrait),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    modifier = Modifier
                        .background(color = Color(0x77000000))
                        .fillMaxSize(),
                    onClick = {
                        onUploadPortrait?.invoke()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = stringResource(id = R.string.upload_portrait),
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.Center),
                        tint = Color.White
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            ProfileFieldGrid(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    Text(
                        text = stringResource(id = R.string.title_username),
                        color = ExtendedTheme.colors.textDisabled,
                    )
                    Text(
                        text = name,
                        color = ExtendedTheme.colors.textDisabled,
                        modifier = Modifier.placeholder(visible = loading)
                    )

                    Text(
                        text = stringResource(id = R.string.title_nickname),
                        color = ExtendedTheme.colors.textDisabled,
                    )
                    Row(
                        modifier = Modifier.placeholder(visible = loading)
                    ) {
                        BaseTextField(
                            value = nickName,
                            onValueChange = { onNickNameChange?.invoke(it) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            maxLines = 1,
                        )
                    }

                    Text(
                        text = stringResource(id = R.string.profile_sex),
                        color = ExtendedTheme.colors.textDisabled,
                    )
                    Row(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onModifySex?.invoke() }
                            .placeholder(visible = loading)
                    ) {
                        Text(
                            text = stringResource(
                                id = when (sex) {
                                    1 -> R.string.profile_sex_male
                                    2 -> R.string.profile_sex_female
                                    else -> R.string.profile_sex_unset
                                }
                            ),
                            color = ExtendedTheme.colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = ImageVector.vectorResource(id = R.drawable.ic_round_chevron_right),
                            contentDescription = null,
                            tint = ExtendedTheme.colors.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .align(Alignment.CenterVertically)
                        )
                    }

                    Text(
                        text = stringResource(id = R.string.title_intro),
                        color = ExtendedTheme.colors.textDisabled,
                    )
                    CounterTextField(
                        value = intro,
                        onValueChange = { onIntroChange?.invoke(it) },
                        maxLength = 500,
                        countWhitespace = false,
                        onLengthBeyondRestrict = { context.toastShort(R.string.toast_intro_length_beyond_restrict) },
                        placeholder = { Text(text = stringResource(id = R.string.tip_no_intro)) },
                        modifier = Modifier.placeholder(visible = loading),
                    )
                }
            )
        }
    }
}

@Composable
private fun ProfileFieldGrid(
    modifier: Modifier = Modifier,
    columnSpacing: androidx.compose.ui.unit.Dp = 24.dp,
    rowSpacing: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        val rowCount = measurables.size / 2
        val columnGapPx = columnSpacing.roundToPx()
        val rowGapPx = rowSpacing.roundToPx()
        val labelConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val labelPlaceables = List(rowCount) { row ->
            measurables[row * 2].measure(labelConstraints)
        }
        val maxLabelWidth = labelPlaceables.maxOfOrNull { it.width } ?: 0
        val fieldWidth = (constraints.maxWidth - maxLabelWidth - columnGapPx).coerceAtLeast(0)
        val fieldConstraints = Constraints(
            minWidth = fieldWidth,
            maxWidth = fieldWidth,
            minHeight = 0,
            maxHeight = constraints.maxHeight,
        )
        val fieldPlaceables = List(rowCount) { row ->
            measurables[row * 2 + 1].measure(fieldConstraints)
        }
        val rowHeights = List(rowCount) { row ->
            maxOf(labelPlaceables[row].height, fieldPlaceables[row].height)
        }
        val totalHeight = rowHeights.sum() + rowGapPx * (rowCount - 1).coerceAtLeast(0)
        val layoutHeight = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(constraints.maxWidth, layoutHeight) {
            var y = 0
            val fieldX = maxLabelWidth + columnGapPx
            for (row in 0 until rowCount) {
                val label = labelPlaceables[row]
                val field = fieldPlaceables[row]
                val isTopAligned = row == rowCount - 1
                val rowHeight = rowHeights[row]
                val labelY = if (isTopAligned) y else y + (rowHeight - label.height) / 2
                val fieldY = if (isTopAligned) y else y + (rowHeight - field.height) / 2
                label.placeRelative(0, labelY)
                field.placeRelative(fieldX, fieldY)
                y += rowHeight + rowGapPx
            }
        }
    }
}

@Preview
@Composable
fun EditProfileCardPreview() {
    EditProfileCard(
        portrait = "",
        name = "test",
        nickName = "test",
        sex = 1,
        intro = "test",
        loading = false,
        color = Color.White
    )
}

@Preview
@Composable
fun EditProfileCardLoadingPreview() {
    EditProfileCard(
        portrait = "",
        name = "",
        nickName = "",
        sex = 0,
        intro = "",
        loading = true,
        color = Color.White
    )
}
