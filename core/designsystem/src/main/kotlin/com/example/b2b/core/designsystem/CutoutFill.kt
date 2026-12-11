package com.example.b2b.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Dải màu ở **vùng cắt** (camera) khi xoay ngang (vòng 12 AC-5): nội dung né vùng cắt bằng inset nên nền thanh tiêu đề /
 * gradient đầu trang không tự phủ tới mép. `AppRoot` vẽ hai dải ở hai mép theo trạng thái này; màn có gradient đầu trang
 * gọi [CutoutGradient] để dải nối tiếp gradient của màn.
 */
@Stable
class CutoutFillState {
    /** Phần đặc (primary) dưới thanh trạng thái, mặc định là thanh tiêu đề 48dp. */
    var solid: Dp by mutableStateOf(48.dp)

    /** Phần gradient primary → nền trang nối sau phần đặc; 0 = không có. */
    var gradient: Dp by mutableStateOf(0.dp)

    /** Màn đang giữ dải (màn mới vào đặt trước, màn cũ dọn sau — chỉ chủ hiện tại mới được trả về mặc định). */
    internal var owner: Any? = null
}

val LocalCutoutFill = staticCompositionLocalOf { CutoutFillState() }

/** Màn có gradient đầu trang: [solid] đặc rồi [gradient] chuyển dần sang nền trang (tính từ dưới thanh trạng thái). */
@Composable
fun CutoutGradient(solid: Dp, gradient: Dp) {
    val state = LocalCutoutFill.current
    DisposableEffect(solid, gradient) {
        val token = Any()
        state.owner = token
        state.solid = solid
        state.gradient = gradient
        onDispose {
            if (state.owner === token) {
                state.owner = null
                state.solid = 48.dp
                state.gradient = 0.dp
            }
        }
    }
}
