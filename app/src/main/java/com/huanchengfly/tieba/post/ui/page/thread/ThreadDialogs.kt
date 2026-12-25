package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
fun UpdateCollectMarkDialog(
    dialogState: DialogState,
    floor: Int,
    threadId: Long,
    lastVisibilityPostId: Long,
    onNavUp: () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    ConfirmDialog(
        dialogState = dialogState,
        onConfirm = {
            if (lastVisibilityPostId != 0L) {
                AppCoroutines.mainScope.launch {
                    TiebaApi.getInstance()
                        .addStoreFlow(threadId, lastVisibilityPostId)
                        .catch {
                            appContext.toastShort(
                                R.string.message_update_collect_mark_failed,
                                it.getErrorMessage()
                            )
                        }
                        .collect {
                            appContext.toastShort(R.string.message_update_collect_mark_success)
                        }
                }
            }
            onNavUp()
        },
        onCancel = onNavUp
    ) {
        Text(text = stringResource(R.string.message_update_collect_mark, floor))
    }
}

@Composable
fun ConfirmDeletePostDialog(
    dialogState: DialogState,
    deleteTarget: DeleteTarget?,
    curForumId: Long?,
    onDeleteThread: () -> Unit,
    onDeletePost: (postId: Long) -> Unit,
) {
    ConfirmDialog(
        dialogState = dialogState,
        onConfirm = {
            curForumId ?: return@ConfirmDialog
            when (deleteTarget) {
                DeleteTarget.Thread -> onDeleteThread()
                is DeleteTarget.PostItem -> onDeletePost(deleteTarget.post.get { id })
                null -> Unit
            }
        }
    ) {
        Text(
            text = when (deleteTarget) {
                DeleteTarget.Thread -> stringResource(
                    id = R.string.message_confirm_delete,
                    stringResource(id = R.string.this_thread)
                )

                is DeleteTarget.PostItem -> stringResource(
                    id = R.string.message_confirm_delete,
                    stringResource(id = R.string.tip_post_floor, deleteTarget.post.get { floor })
                )

                null -> ""
            }
        )
    }
}
