package com.docusuite.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.docusuite.core.design.components.SectionHeader
import com.docusuite.core.design.components.ToolCard
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.domain.model.ToolCatalog
import com.docusuite.domain.model.ToolCategory

@Composable
fun ToolsScreen(
    onNavigateToRoute: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<ToolCategory?>(null) }
    val categories = remember(selectedCategory) {
        if (selectedCategory == null) ToolCategory.entries else listOf(selectedCategory!!)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.lg)
    ) {
        item {
            Text(
                text = "All Tools",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Every tool runs locally unless explicitly noted",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                }
                items(ToolCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.title) }
                    )
                }
            }
        }

        categories.forEach { category ->
            val tools = ToolCatalog.byCategory(category)
            item(key = "header_${category.id}") {
                SectionHeader(title = category.title)
            }
            val pairs = tools.chunked(2)
            items(pairs, key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DocuSpacing.md)
                ) {
                    pair.forEach { tool ->
                        ToolCard(
                            title = tool.title,
                            subtitle = tool.subtitle,
                            icon = categoryIcon(tool.category),
                            badge = tool.badge,
                            onClick = { onNavigateToRoute(tool.route) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun categoryIcon(category: ToolCategory): ImageVector = when (category) {
    ToolCategory.DOCUMENT -> Icons.Rounded.Description
    ToolCategory.PDF -> Icons.Rounded.PictureAsPdf
    ToolCategory.IMAGE -> Icons.Rounded.Image
    ToolCategory.SCANNER -> Icons.Rounded.DocumentScanner
    ToolCategory.FILE_UTILITIES -> Icons.Rounded.Build
    ToolCategory.TEXT_UTILITIES -> Icons.Rounded.TextFields
}
