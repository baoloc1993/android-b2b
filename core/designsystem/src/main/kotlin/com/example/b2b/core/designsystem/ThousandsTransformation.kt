package com.example.b2b.core.designsystem

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Ô số tiền (chuyển từ `feature/finance` ở vòng 12 để dùng chung với S61): chữ số thô → hiện có dấu chấm nghìn (`1.234.567`), con trỏ đúng vị trí. */
object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val n = raw.length
        val out = StringBuilder()
        val o2t = IntArray(n + 1)
        val t2o = ArrayList<Int>()
        raw.forEachIndexed { i, c ->
            if (i > 0 && (n - i) % 3 == 0) {
                out.append('.')
                t2o.add(i)
            }
            o2t[i] = out.length
            out.append(c)
            t2o.add(i)
        }
        o2t[n] = out.length
        t2o.add(n)
        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = o2t[offset.coerceIn(0, n)]

                override fun transformedToOriginal(offset: Int): Int = t2o[offset.coerceIn(0, t2o.size - 1)]
            },
        )
    }
}
