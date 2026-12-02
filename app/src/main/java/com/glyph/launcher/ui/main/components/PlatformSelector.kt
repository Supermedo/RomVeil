package com.glyph.launcher.ui.main.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.main.FILTER_FAVORITES

/**
 * Filter pills: ALL, FAVOURITES and one per platform in the library. L1/R1 cycle through them;
 * the active pill is kept scrolled into view.
 */
@Composable
fun FilterBar(
    filters: List<String?>,
    activeFilter: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    val offsets = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(activeFilter, offsets[keyOf(activeFilter)]) {
        offsets[keyOf(activeFilter)]?.let { x -> scroll.animateScrollTo((x - 48).coerceAtLeast(0)) }
    }

    Row(
        modifier = modifier.horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        filters.forEach { filter ->
            PillButton(
                text = labelFor(filter),
                icon = if (filter == FILTER_FAVORITES) Icons.Default.Favorite else null,
                selected = filter == activeFilter,
                onClick = { onSelect(filter) },
                modifier = Modifier.onGloballyPositioned { offsets[keyOf(filter)] = it.positionInParent().x.toInt() }
            )
        }
    }
}

private fun keyOf(filter: String?) = filter ?: "__all__"

private fun labelFor(filter: String?): String = when (filter) {
    null -> "ALL"
    FILTER_FAVORITES -> "FAVOURITES"
    else -> Platform.fromTag(filter)?.shortLabel ?: filter.uppercase()
}
