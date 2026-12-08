package dev.jarvis.assistant.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The width class of the window the app is in right now (follows split-screen and resizing). */
@Composable
fun rememberWidthClass(): WidthClass = ResponsiveLayout.widthClassOf(LocalConfiguration.current.screenWidthDp)

/** The content column's width limit, or null for none (phones). */
fun WidthClass.contentMaxWidth(): Dp? = ResponsiveLayout.contentMaxWidthDp(this)?.dp
