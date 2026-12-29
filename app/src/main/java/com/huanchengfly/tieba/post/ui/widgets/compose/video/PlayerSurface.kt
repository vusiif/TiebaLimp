package com.huanchengfly.tieba.post.ui.widgets.compose.video

import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun PlayerSurface(
    modifier: Modifier = Modifier,
    onRelease: (TextureView) -> Unit = {},
    onSurfaceAvailable: (TextureView) -> Unit = {},
) {
    AndroidView(
        factory = { context ->
            TextureView(context).also(onSurfaceAvailable)
        },
        onRelease = onRelease,
        modifier = modifier,
    )
}
