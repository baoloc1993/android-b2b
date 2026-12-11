@file:Suppress("ktlint:standard:max-line-length", "ktlint:standard:property-naming")

package com.example.b2b.feature.flightinfo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/*
 * Bộ dựng "giống web mobile" cho nhóm tra cứu chuyến bay (Authority 2026-10-02: hardcode dp / màu theo web, không qua design system).
 * Màu và icon chép từ `b2b.example.com` (`src/assets/icons/icons.tsx`, token antd-theme).
 */

internal val WebText = Color(0xFF3A3A3A) // web: text-main
internal val WebMuted = Color(0xFF6E6E6E) // web: text-secondary / text-muted
internal val WebBorder = Color(0xFF8A8A8A) // web: border-main
internal val WebBorderLight = Color(0xFFF4F4F4) // web: border-light / surface-hover
internal val WebLine = Color(0xFFF0F0F0) // web: border-b của dòng form
internal val WebGray200 = Color(0xFFE5E7EB) // web: bg-gray-200 (vạch dọc)
internal val WebPrimary = Color(0xFF4558B6)

private fun vec(name: String, size: Float, stroke: Boolean, vararg d: String): ImageVector =
    ImageVector.Builder(name, size.dp, size.dp, size, size).apply {
        d.forEach {
            val nodes = PathParser().parsePathString(it).toNodes()
            if (stroke) {
                addPath(
                    nodes,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = if (size > 20f) 2f else 1f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            } else {
                addPath(nodes, fill = SolidColor(Color.Black))
            }
        }
    }.build()

private fun lucide(name: String, vararg d: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        d.forEach {
            addPath(
                PathParser().parsePathString(it).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal object WebIcons {
    val PlaneTakeoff by lazy {
        vec(
            "takeoff",
            30f,
            true,
            "M2.5 27.5H27.5",
            "M7.95 21.75L5 21.25L2.5 16.25L3.875 15.5625C4.22395 15.3866 4.60925 15.295 5 15.295C5.39075 15.295 5.77605 15.3866 6.125 15.5625L6.3375 15.6875C6.68645 15.8633 7.07175 15.9549 7.4625 15.9549C7.85325 15.9549 8.23855 15.8633 8.5875 15.6875L10 15L6.25 7.49997L7.375 6.93747C7.79084 6.7329 8.25536 6.64795 8.71669 6.69209C9.17802 6.73624 9.618 6.90775 9.9875 7.18747L15.0125 10.9375C15.3833 11.2196 15.8255 11.3925 16.2894 11.4367C16.7532 11.4809 17.2201 11.3946 17.6375 11.1875L22.875 8.61247C23.5443 8.27508 24.3153 8.19932 25.0375 8.39997L26.25 8.74997C26.5005 8.81954 26.7324 8.94406 26.9288 9.11448C27.1251 9.28489 27.281 9.49692 27.3852 9.73515C27.4893 9.97338 27.5391 10.2318 27.5309 10.4917C27.5226 10.7516 27.4566 11.0063 27.3375 11.2375L26.8625 12.1875C26.575 12.7625 26.1125 13.2375 25.525 13.5375L9.475 21.5C9.00306 21.7337 8.46934 21.8125 7.95 21.725V21.75Z",
        )
    }
    val PlaneLanding by lazy {
        vec(
            "landing",
            30f,
            true,
            "M2.5 27.5H27.5",
            "M4.7125 13.4625L2.5 11.25L5 5.625L6.375 6.3125C7.0625 6.6625 7.5 7.3625 7.5 8.125C7.5 8.8875 7.9375 9.5875 8.625 9.9375L10 10.625L13.75 3.125L15.0625 3.7875C15.4273 3.96917 15.7421 4.23726 15.9795 4.56841C16.217 4.89956 16.3699 5.28374 16.425 5.6875L17.325 12.4375C17.3801 12.8413 17.533 13.2254 17.7705 13.5566C18.0079 13.8877 18.3227 14.1558 18.6875 14.3375L24.1875 17.0875C24.7125 17.3625 25.1625 17.775 25.45 18.2875L26.2 19.575C26.8125 20.675 26.125 22.05 24.875 22.2L23.4 22.3875C22.8125 22.4625 22.2125 22.3625 21.6875 22.0875L5.3625 13.9375C5.1216 13.8153 4.90208 13.6549 4.7125 13.4625Z",
        )
    }
    val Exchange by lazy {
        vec("exchange", 40f, true, "M28.3333 16.6667H5L11.6667 10M11.6667 23.3333H35L28.3333 30")
    }
    val Calendar by lazy {
        vec(
            "calendar",
            30f,
            true,
            "M10 2.5V7.5",
            "M20 2.5V7.5",
            "M23.75 5H6.25C4.86929 5 3.75 6.11929 3.75 7.5V25C3.75 26.3807 4.86929 27.5 6.25 27.5H23.75C25.1307 27.5 26.25 26.3807 26.25 25V7.5C26.25 6.11929 25.1307 5 23.75 5Z",
            "M3.75 12.5H26.25",
            "M10 17.5H10.0125",
            "M15 17.5H15.0125",
            "M20 17.5H20.0125",
            "M10 22.5H10.0125",
            "M15 22.5H15.0125",
            "M20 22.5H20.0125",
        )
    }
}
internal val WebDanger = Color(0xFFCB221B)
