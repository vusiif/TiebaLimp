package com.huanchengfly.tieba.post.activities

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.palette.graphics.Palette
import com.godaddy.android.colorpicker.HsvColor
import com.godaddy.android.colorpicker.harmony.ColorHarmonyMode
import com.godaddy.android.colorpicker.harmony.HarmonyColorPicker
import com.huanchengfly.tieba.post.App.Companion.translucentBackground
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.utils.ImageCacheUtil
import com.huanchengfly.tieba.post.utils.PickMediasRequest
import com.huanchengfly.tieba.post.utils.ThemeUtil
import com.huanchengfly.tieba.post.utils.ThemeUtil.TRANSLUCENT_THEME_DARK
import com.huanchengfly.tieba.post.utils.ThemeUtil.TRANSLUCENT_THEME_LIGHT
import com.huanchengfly.tieba.post.utils.registerPickMediasLauncher
import com.yalantis.ucrop.UCrop
import java.io.File
import kotlin.math.roundToInt

class TranslucentThemeActivity : BaseComposeActivity() {
    private var mUri by mutableStateOf<Uri?>(null)
    private var alpha by mutableIntStateOf(255)
    private var blur by mutableIntStateOf(0)
    private var themeMode by mutableIntStateOf(TRANSLUCENT_THEME_LIGHT)
    private var selectedPrimaryColorHex by mutableStateOf<String?>(null)
    private var previewBitmap by mutableStateOf<ImageBitmap?>(null)
    private var paletteColors by mutableStateOf<List<Int>>(emptyList())
    private var isLoading by mutableStateOf(false)

    private val selectImageLauncher = registerPickMediasLauncher { (_, uris) ->
        if (uris.isNotEmpty()) {
            launchUCrop(uris[0])
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        alpha = appPreferences.translucentBackgroundAlpha
        blur = appPreferences.translucentBackgroundBlur
        themeMode = appPreferences.translucentBackgroundTheme
        selectedPrimaryColorHex = appPreferences.translucentPrimaryColor
        val file = File(filesDir, "cropped_background.jpg")
        if (file.exists()) {
            mUri = Uri.fromFile(file)
        }
        super.onCreate(savedInstanceState)
        refreshBackground()
    }

    private fun launchUCrop(sourceUri: Uri) {
        TranslucentThemeCropHelper.launchUCrop(
            activity = this,
            scope = this,
            sourceUri = sourceUri,
            onProgressChange = { isLoading = it },
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK && requestCode == UCrop.REQUEST_CROP && data != null) {
            mUri = UCrop.getOutput(data)
            refreshBackground()
        } else if (resultCode == UCrop.RESULT_ERROR && data != null) {
            UCrop.getError(data)?.printStackTrace()
        }
    }

    private fun extractColors(palette: Palette): List<Int> {
        return listOfNotNull(
            palette.vibrantSwatch?.rgb,
            palette.lightVibrantSwatch?.rgb,
            palette.darkVibrantSwatch?.rgb,
            palette.mutedSwatch?.rgb,
            palette.lightMutedSwatch?.rgb,
            palette.darkMutedSwatch?.rgb,
        ).distinct()
    }

    private fun refreshBackground() {
        val currentUri = mUri
        if (currentUri == null) {
            previewBitmap = null
            paletteColors = emptyList()
            return
        }
        TranslucentThemeImageHelper.renderBackground(
            activity = this,
            scope = this,
            uri = currentUri,
            blur = blur,
            alpha = alpha,
            onProgressChange = { isLoading = it },
        ) { bitmap, palette ->
            previewBitmap = bitmap.asImageBitmap()
            paletteColors = extractColors(palette)
        }
    }

    private fun onPrimaryColorSelected(@ColorInt color: Int) {
        val hex = toString(color)
        appPreferences.translucentPrimaryColor = hex
        selectedPrimaryColorHex = hex
    }

    override fun finish() {
        ImageCacheUtil.clearImageMemoryCache(this)
        super.finish()
    }

    @Composable
    override fun Content() {
        var showColorPicker by remember { mutableStateOf(false) }
        var showExperimentalTip by remember { mutableStateOf(false) }
        val currentPrimaryArgb = ExtendedTheme.colors.primary.toArgb()
        var pickerColorInt by remember { mutableIntStateOf(currentPrimaryArgb) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            previewBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                ) {
                    IconButton(onClick = { finish() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.button_back),
                            tint = Color.Black,
                        )
                    }
                }
                if (mUri != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                    ) {
                        IconButton(
                            onClick = {
                                appPreferences.apply {
                                    translucentBackgroundAlpha = alpha
                                    translucentBackgroundBlur = blur
                                }
                                TranslucentThemeImageHelper.saveBackground(
                                    activity = this@TranslucentThemeActivity,
                                    scope = this@TranslucentThemeActivity,
                                    uri = mUri,
                                    blur = blur,
                                    alpha = alpha,
                                    onProgressChange = { isLoading = it },
                                ) {
                                    ThemeUtil.switchTheme(ThemeUtil.THEME_TRANSLUCENT, false)
                                    toastShort(R.string.toast_save_pic_success)
                                    translucentBackground = null
                                    finish()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(id = R.string.button_finish),
                                tint = Color.Black,
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = ExtendedTheme.colors.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 48.dp, height = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ExtendedTheme.colors.divider),
                    )

                    Text(
                        text = stringResource(id = R.string.title_ui_settings),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExtendedTheme.colors.text,
                    )

                    Button(
                        onClick = {
                            selectImageLauncher.launch(
                                PickMediasRequest(mediaType = PickMediasRequest.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExtendedTheme.colors.chip,
                            contentColor = ExtendedTheme.colors.text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(id = R.string.title_select_pic))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val isDarkSelected = themeMode == TRANSLUCENT_THEME_DARK
                        Button(
                            onClick = {
                                appPreferences.translucentBackgroundTheme = TRANSLUCENT_THEME_DARK
                                themeMode = TRANSLUCENT_THEME_DARK
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDarkSelected) ExtendedTheme.colors.accent else ExtendedTheme.colors.chip,
                                contentColor = if (isDarkSelected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.textSecondary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isDarkSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(text = stringResource(id = R.string.dark_color))
                        }

                        val isLightSelected = themeMode == TRANSLUCENT_THEME_LIGHT
                        Button(
                            onClick = {
                                appPreferences.translucentBackgroundTheme = TRANSLUCENT_THEME_LIGHT
                                themeMode = TRANSLUCENT_THEME_LIGHT
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isLightSelected) ExtendedTheme.colors.accent else ExtendedTheme.colors.chip,
                                contentColor = if (isLightSelected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.textSecondary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isLightSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(text = stringResource(id = R.string.light_color))
                        }
                    }

                    if (paletteColors.isNotEmpty()) {
                        Text(
                            text = stringResource(id = R.string.title_select_color),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExtendedTheme.colors.text,
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item(key = "custom_color") {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ExtendedTheme.colors.primary)
                                        .clickable {
                                            pickerColorInt = currentPrimaryArgb
                                            showColorPicker = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(id = R.string.title_color_picker_primary),
                                        tint = ExtendedTheme.colors.onAccent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            items(paletteColors, key = { it }) { colorInt ->
                                val isSelected = selectedPrimaryColorHex.equals(toString(colorInt), ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(colorInt))
                                        .border(
                                            BorderStroke(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) ExtendedTheme.colors.text else Color.White.copy(alpha = 0.4f),
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable { onPrimaryColorSelected(colorInt) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.45f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column {
                        Text(
                            text = stringResource(id = R.string.title_translucent_theme_alpha),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExtendedTheme.colors.text,
                        )
                        @OptIn(ExperimentalMaterial3Api::class)
                        val alphaSliderState = rememberSliderState(
                            value = alpha.toFloat(),
                            trackRange = 0f..255f,
                        )
                        LaunchedEffect(alpha) {
                            if (alphaSliderState.value.roundToInt() != alpha) {
                                alphaSliderState.value = alpha.toFloat()
                            }
                        }
                        @OptIn(ExperimentalMaterial3Api::class)
                        Slider(
                            state = alphaSliderState,
                            onValueChange = {
                                alphaSliderState.value = it
                                alpha = it.roundToInt().coerceIn(0, 255)
                            },
                            onValueChangeFinished = { refreshBackground() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column {
                        Text(
                            text = stringResource(id = R.string.title_translucent_theme_blur),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExtendedTheme.colors.text,
                        )
                        @OptIn(ExperimentalMaterial3Api::class)
                        val blurSliderState = rememberSliderState(
                            value = blur.toFloat(),
                            trackRange = 0f..100f,
                        )
                        LaunchedEffect(blur) {
                            if (blurSliderState.value.roundToInt() != blur) {
                                blurSliderState.value = blur.toFloat()
                            }
                        }
                        @OptIn(ExperimentalMaterial3Api::class)
                        Slider(
                            state = blurSliderState,
                            onValueChange = {
                                blurSliderState.value = it
                                blur = it.roundToInt().coerceIn(0, 100)
                            },
                            onValueChangeFinished = { refreshBackground() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ExtendedTheme.colors.chip)
                            .clickable { showExperimentalTip = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(id = R.string.title_translucent_theme_experimental_feature),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExtendedTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = ExtendedTheme.colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(enabled = false, onClick = {}),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        if (showColorPicker) {
            AlertDialog(
                onDismissRequest = { showColorPicker = false },
                title = { Text(text = stringResource(id = R.string.title_color_picker_primary)) },
                text = {
                    HarmonyColorPicker(
                        harmonyMode = ColorHarmonyMode.ANALOGOUS,
                        color = HsvColor.from(Color(pickerColorInt)),
                        onColorChanged = { hsv ->
                            pickerColorInt = hsv.toColor().toArgb()
                        },
                        modifier = Modifier
                            .padding(8.dp)
                            .sizeIn(maxWidth = 300.dp, maxHeight = 300.dp),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onPrimaryColorSelected(pickerColorInt)
                            showColorPicker = false
                        }
                    ) {
                        Text(text = stringResource(id = R.string.button_finish))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showColorPicker = false }) {
                        Text(text = stringResource(id = R.string.button_cancel))
                    }
                },
            )
        }

        if (showExperimentalTip) {
            val tipText = remember {
                HtmlCompat.fromHtml(
                    getString(R.string.tip_translucent_theme),
                    HtmlCompat.FROM_HTML_MODE_LEGACY,
                ).toString()
            }
            AlertDialog(
                onDismissRequest = { showExperimentalTip = false },
                title = { Text(text = stringResource(id = R.string.title_translucent_theme_experimental_feature)) },
                text = { Text(text = tipText) },
                confirmButton = {
                    TextButton(onClick = { showExperimentalTip = false }) {
                        Text(text = stringResource(id = R.string.btn_close))
                    }
                },
            )
        }
    }

    companion object {
        val TAG: String = TranslucentThemeActivity::class.java.simpleName
        const val REQUEST_CODE_CHOOSE = 2

        fun toString(alpha: Int, red: Int, green: Int, blue: Int): String {
            return TranslucentThemeColorUtil.argbToHexString(alpha, red, green, blue)
        }

        fun toString(@ColorInt color: Int): String {
            return TranslucentThemeColorUtil.colorToHexString(color)
        }
    }
}
