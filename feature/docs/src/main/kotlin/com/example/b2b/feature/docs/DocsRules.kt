package com.example.b2b.feature.docs

import java.net.URLEncoder
import java.text.Normalizer
import com.example.b2b.core.designsystem.GlossaryEntry

/** Hàm thuần của phần tài liệu (không dính Android) — kiểm bằng unit test JVM. */
object DocsRules {
    /**
     * Lọc S68 trên máy theo tiêu đề + tag (như web), không phân biệt hoa thường và **bỏ dấu**
     * ("tai chinh" khớp "Tài chính"). Từ khoá rỗng / toàn khoảng trắng → trả đủ danh sách.
     */
    fun filterGuides(guides: List<GuideItem>, query: String): List<GuideItem> {
        val q = fold(query.trim())
        if (q.isEmpty()) return guides
        return guides.filter { g -> headerMatches(g, q) || g.glossary.any { entryMatches(it, q) } }
    }

    /** Mục "Thuật ngữ thường gặp" (vòng 7 AC-6): tìm khớp tiêu đề / tag của mục → hiện đủ; khớp riêng thuật ngữ → chỉ các thuật ngữ khớp. */
    fun visibleGlossary(guide: GuideItem, query: String): List<GlossaryEntry> {
        val q = fold(query.trim())
        if (q.isEmpty() || headerMatches(guide, q)) return guide.glossary
        return guide.glossary.filter { entryMatches(it, q) }
    }

    private fun headerMatches(g: GuideItem, foldedQuery: String): Boolean =
        fold(g.title).contains(foldedQuery) || g.tags.any { fold(it).contains(foldedQuery) }

    private fun entryMatches(e: GlossaryEntry, foldedQuery: String): Boolean =
        fold(e.term).contains(foldedQuery) || e.aliases.any { fold(it).contains(foldedQuery) } || fold(e.meaning).contains(foldedQuery)

    /** Chữ thường + bỏ dấu tiếng Việt (kể cả đ → d). */
    fun fold(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        return COMBINING.replace(decomposed, "").replace('đ', 'd')
    }

    /** Số điện thoại cho `tel:` — bỏ mọi ký tự trừ chữ số và "+" (giống `telHref` của web). */
    fun dialNumber(phone: String): String = phone.filter { it.isDigit() || it == '+' }

    fun telUri(phone: String): String = "tel:${dialNumber(phone)}"

    /**
     * `mailto:` kèm `subject` / `body` mã hoá phần trăm (khoảng trắng → `%20`, không phải "+",
     * vì app email không giải "+" trong mailto).
     */
    fun mailtoUri(to: String, subject: String? = null, body: String? = null): String {
        val params = buildList {
            if (subject != null) add("subject=${encode(subject)}")
            if (body != null) add("body=${encode(body)}")
        }
        return "mailto:$to" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
    }

    fun feedbackSubject(kind: FeedbackKind): String = kind.subjectPrefix

    /** Thân email S70: bốn dòng ngữ cảnh rồi một dòng trống để người dùng viết tiếp. */
    fun feedbackBody(context: FeedbackContext): String = buildString {
        appendLine("Tài khoản: ${context.userName.ifBlank { "—" }}")
        appendLine("Đại lý: ${context.agencyLabel.ifBlank { "—" }}")
        appendLine("Phiên bản app: ${context.appVersion.ifBlank { "—" }}")
        appendLine("Màn hình: ${context.screen.ifBlank { "—" }}")
        appendLine()
        append("Nội dung: ")
    }

    private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")

    private val COMBINING = Regex("\\p{Mn}+")
}
