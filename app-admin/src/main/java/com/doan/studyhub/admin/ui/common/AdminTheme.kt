package com.doan.studyhub.admin.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import com.doan.studyhub.admin.R

/** Bảng màu StudyHub cho các màn Compose; thiếu nó Material sẽ dùng màu tím mặc định. */
@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    val surface = colorResource(R.color.surface_light)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = colorResource(R.color.primary),
            onPrimary = colorResource(R.color.on_primary),
            primaryContainer = colorResource(R.color.primary_container),
            onPrimaryContainer = colorResource(R.color.on_primary_container),
            secondary = colorResource(R.color.secondary_dark),
            onSecondary = colorResource(R.color.on_secondary),
            secondaryContainer = colorResource(R.color.secondary_container),
            onSecondaryContainer = colorResource(R.color.on_secondary_container),
            background = colorResource(R.color.background_light),
            onBackground = colorResource(R.color.text_primary),
            surface = surface,
            onSurface = colorResource(R.color.text_primary),
            surfaceVariant = colorResource(R.color.surface_variant),
            onSurfaceVariant = colorResource(R.color.text_secondary),
            surfaceTint = surface,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = surface,
            outline = colorResource(R.color.text_muted),
            outlineVariant = colorResource(R.color.border_subtle),
            error = colorResource(R.color.error),
            errorContainer = colorResource(R.color.error_container)
        ),
        content = content
    )
}
