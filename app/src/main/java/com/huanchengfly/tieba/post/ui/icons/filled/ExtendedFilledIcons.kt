package com.huanchengfly.tieba.post.ui.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

val Icons.Filled.FastForward: ImageVector
    get() {
        if (_fastForward != null) return _fastForward!!
        _fastForward = materialIcon(name = "Filled.FastForward") {
            materialPath {
                moveTo(4f, 18f)
                lineToRelative(8.5f, -6f)
                lineTo(4f, 6f)
                verticalLineToRelative(12f)
                close()
                moveTo(13f, 6f)
                verticalLineToRelative(12f)
                lineToRelative(8.5f, -6f)
                lineTo(13f, 6f)
                close()
            }
        }
        return _fastForward!!
    }

private var _fastForward: ImageVector? = null

val Icons.Filled.FastRewind: ImageVector
    get() {
        if (_fastRewind != null) return _fastRewind!!
        _fastRewind = materialIcon(name = "Filled.FastRewind") {
            materialPath {
                moveTo(11f, 18f)
                lineTo(11f, 6f)
                lineToRelative(-8.5f, 6f)
                lineToRelative(8.5f, 6f)
                close()
                moveTo(11.5f, 12f)
                lineToRelative(8.5f, 6f)
                lineTo(20f, 6f)
                lineToRelative(-8.5f, 6f)
                close()
            }
        }
        return _fastRewind!!
    }

private var _fastRewind: ImageVector? = null

val Icons.Filled.Pause: ImageVector
    get() {
        if (_pause != null) return _pause!!
        _pause = materialIcon(name = "Filled.Pause") {
            materialPath {
                moveTo(6f, 19f)
                horizontalLineToRelative(4f)
                lineTo(10f, 5f)
                lineTo(6f, 5f)
                verticalLineToRelative(14f)
                close()
                moveTo(14f, 5f)
                verticalLineToRelative(14f)
                horizontalLineToRelative(4f)
                lineTo(18f, 5f)
                horizontalLineToRelative(-4f)
                close()
            }
        }
        return _pause!!
    }

private var _pause: ImageVector? = null

val Icons.Filled.Restore: ImageVector
    get() {
        if (_restore != null) return _restore!!
        _restore = materialIcon(name = "Filled.Restore") {
            materialPath {
                moveTo(13f, 3f)
                curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f)
                lineTo(1f, 12f)
                lineToRelative(3.89f, 3.89f)
                lineToRelative(0.07f, 0.14f)
                lineTo(9f, 12f)
                lineTo(6f, 12f)
                curveToRelative(0f, -3.87f, 3.13f, -7f, 7f, -7f)
                reflectiveCurveToRelative(7f, 3.13f, 7f, 7f)
                reflectiveCurveToRelative(-3.13f, 7f, -7f, 7f)
                curveToRelative(-1.93f, 0f, -3.68f, -0.79f, -4.94f, -2.06f)
                lineToRelative(-1.42f, 1.42f)
                curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveToRelative(4.97f, 0f, 9f, -4.03f, 9f, -9f)
                reflectiveCurveToRelative(-4.03f, -9f, -9f, -9f)
                close()
                moveTo(12f, 8f)
                verticalLineToRelative(5f)
                lineToRelative(4.28f, 2.54f)
                lineToRelative(0.72f, -1.21f)
                lineToRelative(-3.5f, -2.08f)
                lineTo(13.5f, 8f)
                lineTo(12f, 8f)
                close()
            }
        }
        return _restore!!
    }

private var _restore: ImageVector? = null

