package com.example.b2b.feature.docs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType

/**
 * S68 Hướng dẫn sử dụng (AC-12): tìm trên máy + 6 mục thu gọn / mở. Không gọi API.
 * Từ khoá + các mục đang mở nằm trong `rememberSaveable` → sống qua xoay màn / process death.
 */
@Composable
fun GuideScreen(onOpenMenu: (() -> Unit)?, onBack: (() -> Unit)?, guides: List<GuideItem> = DocsContent.guides) {
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(intArrayOf()) }
    val shown = remember(query, guides) { DocsRules.filterGuides(guides, query) }

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar(TITLE, "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar(TITLE, "‹", "Quay lại", onBack)
            else -> AppTopBar(TITLE, null, "", {})
        }
        SearchBox(query, { query = it }, "Tìm kiếm hướng dẫn...")
        HorizontalDivider(color = AppColors.Divider)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        ) {
            item(key = "count") { MutedText("Tìm thấy ${shown.size} hướng dẫn") }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    EmptyPanel(
                        "Không tìm thấy hướng dẫn phù hợp",
                        null,
                        icon = Lucide.SearchX,
                        actionLabel = "Xóa bộ lọc",
                        onAction = { query = "" },
                    )
                }
            }
            items(shown, key = { it.id }) { guide ->
                // Đang tìm → mở sẵn mục "Thuật ngữ" để thấy ngay thuật ngữ khớp.
                val open = guide.id in expanded || (guide.glossary.isNotEmpty() && query.isNotBlank())
                GuideCard(guide, open, query) {
                    expanded = if (open) expanded.filter { it != guide.id }.toIntArray() else expanded + guide.id
                }
            }
        }
    }
}

/** Thẻ hướng dẫn (C3): tiêu đề + mô tả + tag; mở → "Các bước thực hiện" đánh số. */
@Composable
private fun GuideCard(guide: GuideItem, open: Boolean, query: String, onToggle: () -> Unit) {
    AppCard {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppShape.ControlHeight)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (open) "Đang mở" else "Đang thu gọn" },
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                Text(guide.title, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                Text(guide.description, fontSize = AppType.Base, color = AppColors.TextMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
                ) {
                    guide.tags.forEach { AppTag(it) }
                }
            }
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = AppColors.TextMuted,
            )
        }
        if (open) {
            HorizontalDivider(color = AppColors.Divider)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                if (guide.glossary.isNotEmpty()) {
                    // Mục "Thuật ngữ thường gặp": thuật ngữ đậm + lời giải (AC-6).
                    DocsRules.visibleGlossary(guide, query).forEach { e ->
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                            Text(e.term, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                            Text(e.meaning, fontSize = AppType.Base, color = AppColors.TextMuted)
                        }
                    }
                } else {
                    Text("Các bước thực hiện", fontSize = AppType.Sm, fontWeight = FontWeight.SemiBold, color = AppColors.TextMuted)
                    guide.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                            Text("${index + 1}.", Modifier.width(24.dp), fontSize = AppType.Base, color = AppColors.Primary)
                            Text(
                                step,
                                Modifier.weight(1f).padding(end = AppSpace.Xs),
                                fontSize = AppType.Base,
                                color = AppColors.Text
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TITLE = "Hướng dẫn sử dụng"
