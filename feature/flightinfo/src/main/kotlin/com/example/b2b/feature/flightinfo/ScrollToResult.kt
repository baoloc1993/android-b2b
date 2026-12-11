package com.example.b2b.feature.flightinfo

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Tra cứu xong (cờ `loading` đổi true → false): cuộn tới kết quả — form ở đầu danh sách che mất kết quả trên màn thấp
 * (dogfood mobile vòng 2: "S14 không tự cuộn tới kết quả"). Không cuộn khi vừa mở màn / xoay màn (không có lần tra mới).
 */
@Composable
internal fun ScrollToResult(loading: Boolean, state: LazyListState) {
    var was by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (was && !loading) state.animateScrollToItem(1)
        was = loading
    }
}
