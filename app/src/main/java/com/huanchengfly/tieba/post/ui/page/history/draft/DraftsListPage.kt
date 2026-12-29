package com.huanchengfly.tieba.post.ui.page.history.draft

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import com.huanchengfly.tieba.post.ui.icons.outlined.EditNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.DraftHelper
import com.huanchengfly.tieba.post.utils.SavedDraftItem
import kotlinx.coroutines.launch

@Composable
fun DraftsListPage(
    modifier: Modifier = Modifier,
    refreshSignal: Int = 0,
) {
    val navigator = LocalNavigator.current
    val coroutineScope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<SavedDraftItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(refreshSignal) {
        isLoading = true
        items = DraftHelper.getAllDrafts()
        isLoading = false
    }

    if (isLoading && items.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(32.dp))
        }
    } else if (items.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = ExtendedTheme.colors.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = stringResource(id = R.string.tip_empty_drafts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ExtendedTheme.colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.hash }, contentType = { "DraftCard" }) { item ->
                val hasTarget = item.model.threadId > 0L
                val openThread: () -> Unit = {
                    if (hasTarget) {
                        navigator.navigate(
                            ThreadPageDestination(
                                threadId = item.model.threadId,
                                forumId = item.model.forumId,
                                postId = item.model.postId ?: 0L
                            )
                        )
                    }
                }
                DraftCard(
                    item = item,
                    hasTarget = hasTarget,
                    onClick = openThread,
                    onOpenThread = openThread,
                    onDelete = {
                        coroutineScope.launch {
                            DraftHelper.deleteDraftByHash(item.hash)
                            items = DraftHelper.getAllDrafts()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DraftCard(
    item: SavedDraftItem,
    hasTarget: Boolean,
    onClick: () -> Unit,
    onOpenThread: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val model = item.model
    val targetLabel = if (hasTarget) {
        if (model.forumName.isNotBlank()) {
            stringResource(id = R.string.text_outbox_forum_format, model.forumName, model.threadId)
        } else {
            "贴子 ${model.threadId}"
        }
    } else {
        stringResource(id = R.string.text_draft_legacy_target)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (hasTarget) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = ExtendedTheme.colors.card),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(text = targetLabel, invertColor = false)
                if (model.imageUris.isNotEmpty()) {
                    Chip(
                        text = stringResource(id = R.string.text_draft_images_count, model.imageUris.size),
                        invertColor = true
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = DateTimeUtils.getRelativeTimeString(context, model.updateTimestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = ExtendedTheme.colors.textSecondary
                )
            }
            if (model.text.isNotBlank()) {
                Text(
                    text = model.text,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = ExtendedTheme.colors.text,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDelete) {
                    Text(text = stringResource(id = R.string.button_delete_draft))
                }
                if (hasTarget) {
                    TextButton(onClick = onOpenThread) {
                        Text(text = stringResource(id = R.string.button_open_draft_thread))
                    }
                }
            }
        }
    }
}
