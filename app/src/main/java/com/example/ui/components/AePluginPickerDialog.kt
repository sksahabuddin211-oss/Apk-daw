package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.DawPluginType
import com.example.audio.PluginCategory
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.MonoFontFamily

/**
 * Authentic Audio Evolution Mobile Studio–style Two-Column FX Picker Dialog:
 * - Left pane: Categories (All effects, Last used, Dynamics, EQ & Tone, Vocal FX, Saturation, Space & Width)
 * - Right pane: Clean search bar + crisp scrollable text list of curated PC-grade vocal plugins
 * - Zero photo cards for ultra-fast pro studio scanning!
 */
@Composable
fun AePluginPickerDialog(
    slotIndex: Int,
    lastUsed: List<DawPluginType>,
    onSelect: (DawPluginType) -> Unit,
    onDismiss: () -> Unit,
    targetLabel: String = "Slot ${slotIndex + 1}"
) {
    var selectedCategory by remember { mutableStateOf(PluginCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    val theme = LocalDawTheme.current
    val amber = Color(0xFFE7A94E)

    val filteredPlugins = remember(selectedCategory, searchQuery, lastUsed) {
        val curated = DawPluginType.entries.filter { it.isCurated }
        val base = when (selectedCategory) {
            PluginCategory.ALL -> curated
            PluginCategory.LAST_USED -> lastUsed.filter { it.isCurated }.ifEmpty { curated.take(5) }
            else -> curated.filter { it.group == selectedCategory }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.displayName.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.shortCode.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .heightIn(min = 240.dp, max = 330.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF28282B))
                .border(1.dp, Color(0xFF55555C), RoundedCornerShape(8.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // LEFT: Categories Column
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "Categories",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.textBright,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PluginCategory.entries.forEach { cat ->
                            val active = selectedCategory == cat
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) Color(0xFF3E3F44) else Color.Transparent)
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = cat.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) amber else theme.textMid,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Subtle vertical amber-edged divider
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(amber.copy(alpha = 0.72f))
                )

                // RIGHT: Effects Search + Clean Text List
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Effects  •  $targetLabel",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = theme.textBright
                        )
                    }
                    Spacer(Modifier.height(6.dp))

                    // Minimal underlined search field like AE Mobile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = theme.textBright, fontSize = 13.sp),
                            cursorBrush = SolidColor(amber),
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) {
                                    Text("Search plugins...", color = theme.textDim, fontSize = 12.5.sp)
                                }
                                inner()
                            }
                        )
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search effects",
                            tint = theme.textBright,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = theme.textDim.copy(alpha = 0.55f))
                    Spacer(Modifier.height(4.dp))

                    // Scrollable Clean Plugin List (Zero photo cards!)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        if (filteredPlugins.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No matching effects", color = theme.textDim, fontSize = 12.sp)
                            }
                        } else {
                            filteredPlugins.forEach { type ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onSelect(type) }
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = type.displayName,
                                        fontSize = 13.5.sp,
                                        color = theme.textBright,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = type.category,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = amber.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Cancel",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = amber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
