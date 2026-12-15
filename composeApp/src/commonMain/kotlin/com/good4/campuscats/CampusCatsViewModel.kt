package com.good4.campuscats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.good4.analytics.AnalyticsScreen
import com.good4.analytics.AnalyticsTracker
import com.good4.analytics.Interaction
import com.good4.analytics.NoOpAnalyticsTracker
import com.good4.auth.data.repository.AuthRepository
import kotlinx.coroutines.launch

/**
 * Coordinates authenticated session scoping, atlas/leaderboard refreshes and KVKK-safe analytics
 * for the Kampüs Kedileri screens.
 */
class CampusCatsViewModel(
    private val authRepository: AuthRepository,
    val analytics: AnalyticsTracker = NoOpAnalyticsTracker
) : ViewModel() {
    init {
        CampusCatsSession.syncUser(authRepository.currentUser?.uid)
        viewModelScope.launch {
            authRepository.authStateFlow.collect { user ->
                CampusCatsSession.syncUser(user?.uid)
            }
        }
    }

    fun syncAndRefreshAtlas() {
        CampusCatsSession.syncUser(authRepository.currentUser?.uid)
        CampusCatsCloud.refreshAtlas()
    }

    fun refreshLeaderboard() {
        CampusCatsSession.syncUser(authRepository.currentUser?.uid)
        CampusCatsCloud.refreshLeaderboard()
    }

    fun trackScreen(screen: AnalyticsScreen) = analytics.screenView(screen)
    fun trackClick(interaction: Interaction) { analytics.click(interaction) }
}
