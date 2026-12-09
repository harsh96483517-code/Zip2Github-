package com.githubhub.pro.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFF7C93FF), onPrimary = Color(0xFF0B1033), secondary = Color(0xFFA78BFA), onSecondary = Color(0xFF1B0F3D),
    background = Color(0xFF15171C), onBackground = Color(0xFFE6E8EE), surface = Color(0xFF1E2128), onSurface = Color(0xFFE6E8EE),
    surfaceVariant = Color(0xFF272B34), onSurfaceVariant = Color(0xFFA9AEBB), outline = Color(0xFF3A3F4B), error = Color(0xFFFF6B6B),
)
private val Light = lightColorScheme(
    primary = Color(0xFF3F5BD9), onPrimary = Color.White, secondary = Color(0xFF7C4DDB), onSecondary = Color.White,
    background = Color(0xFFF6F7F9), onBackground = Color(0xFF16181D), surface = Color.White, onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFEBEDF2), onSurfaceVariant = Color(0xFF555B69), outline = Color(0xFFD0D4DC), error = Color(0xFFC62828),
)
val Ok = Color(0xFF3FB950); val Bad = Color(0xFFF85149); val Warn = Color(0xFFD29922); val Info = Color(0xFF58A6FF)

@Composable fun HubTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
