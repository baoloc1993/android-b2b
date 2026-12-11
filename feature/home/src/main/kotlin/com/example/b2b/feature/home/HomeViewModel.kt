package com.example.b2b.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.home.data.HomePublicRepository
import com.example.b2b.feature.home.domain.Activity
import com.example.b2b.feature.home.domain.DealFlight
import com.example.b2b.feature.home.domain.LandingItem
import com.example.b2b.feature.home.domain.Voucher

/** Bốn mục trang chủ tải độc lập: một mục lỗi không chặn mục khác; UI chỉ hiện mục [Loadable.Ready] không rỗng (web `return null`). */
data class HomeUi(
    val vouchers: Loadable<List<Voucher>> = Loadable.Loading,
    val deals: Loadable<List<DealFlight>> = Loadable.Loading,
    val landing: Loadable<List<LandingItem>> = Loadable.Loading,
    val activities: Loadable<List<Activity>> = Loadable.Loading,
)

@HiltViewModel
class HomeViewModel @Inject constructor(private val repo: HomePublicRepository) : ViewModel() {
    private val _ui = MutableStateFlow(HomeUi())
    private var loadJob: kotlinx.coroutines.Job? = null
    val ui: StateFlow<HomeUi> = _ui.asStateFlow()

    init {
        load()
    }

    /** Quay lại trang chủ: chỉ tải lại mục từng lỗi (một lỗi mạng thoáng qua không làm mất mục cả phiên — dogfood edge vòng 14). */
    fun retryFailed() {
        val s = _ui.value
        val failed = listOf(s.vouchers, s.deals, s.landing, s.activities).any { it is Loadable.Failed }
        if (failed && loadJob?.isActive != true) load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val v = async { repo.vouchers() }
            val d = async { repo.deals() }
            val l = async { repo.landing() }
            val a = async { repo.activities() }
            launch { _ui.update { it.copy(vouchers = v.await()) } }
            launch { _ui.update { it.copy(deals = d.await()) } }
            launch { _ui.update { it.copy(landing = l.await()) } }
            launch { _ui.update { it.copy(activities = a.await()) } }
        }
    }
}
