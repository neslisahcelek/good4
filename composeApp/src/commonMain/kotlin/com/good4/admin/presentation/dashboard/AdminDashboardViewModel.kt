package com.good4.admin.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.good4.business.data.dto.FirestoreBusinessRepository
import com.good4.campaign.data.repository.CampaignRepository
import com.good4.core.domain.Result
import com.good4.product.data.repository.FirestoreProductRepository
import com.good4.user.data.repository.UserRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

class AdminDashboardViewModel(
    private val productRepository: FirestoreProductRepository,
    private val businessRepository: FirestoreBusinessRepository,
    private val campaignRepository: CampaignRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    private val _state = MutableStateFlow(AdminDashboardState())
    val state = _state.asStateFlow()

    private var lastLoadedAtMs: Long = 0L
    private var refreshGeneration: Long = 0L

    init {
        refreshDashboard(force = true)
    }

    fun refreshDashboard(force: Boolean = false) {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (!force && lastLoadedAtMs > 0L && nowMs - lastLoadedAtMs < 30_000L) return
        val generation = ++refreshGeneration
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }

            coroutineScope {
                val productsDeferred = async { productRepository.getProducts(includeOutOfStock = true) }
                val businessesDeferred = async { businessRepository.getBusinesses() }
                val campaignsDeferred = async { campaignRepository.getCampaigns() }
                val usersDeferred = async { userRepository.getAllUsers() }

                val productsResult = productsDeferred.await()
                val businessesResult = businessesDeferred.await()
                val campaignsResult = campaignsDeferred.await()
                val usersResult = usersDeferred.await()
                if (generation != refreshGeneration) return@coroutineScope

                val errors = mutableListOf<String>()
                var totalProducts = _state.value.totalProducts
                var activeProducts = _state.value.activeProducts
                when (productsResult) {
                    is Result.Success -> {
                        totalProducts = productsResult.data.size
                        activeProducts = productsResult.data
                            .filter { product -> product.pendingCount > 0 }
                            .map { product ->
                                ActiveProductStock(
                                    id = product.documentId,
                                    name = product.name,
                                    stock = product.pendingCount
                                )
                            }
                    }
                    is Result.Error -> errors.add("Ürünler alınamadı: ${productsResult.error.message}")
                }

                var totalBusinesses = _state.value.totalBusinesses
                when (businessesResult) {
                    is Result.Success -> totalBusinesses = businessesResult.data.size
                    is Result.Error -> errors.add("İşletmeler alınamadı: ${businessesResult.error.message}")
                }

                var totalCampaigns = _state.value.totalCampaigns
                when (campaignsResult) {
                    is Result.Success -> totalCampaigns = campaignsResult.data.size
                    is Result.Error -> errors.add("Kampanyalar alınamadı: ${campaignsResult.error.message}")
                }

                var totalUsers = _state.value.totalUsers
                when (usersResult) {
                    is Result.Success -> totalUsers = usersResult.data.size
                    is Result.Error -> errors.add("Kullanıcılar alınamadı: ${usersResult.error.message}")
                }

                val errorMessage = errors.takeIf { it.isNotEmpty() }?.joinToString("\n")
                lastLoadedAtMs = if (errorMessage == null) Clock.System.now().toEpochMilliseconds() else 0L

                _state.update {
                    it.copy(
                        totalProducts = totalProducts,
                        activeProducts = activeProducts,
                        totalBusinesses = totalBusinesses,
                        totalCampaigns = totalCampaigns,
                        totalUsers = totalUsers,
                        errorMessage = errorMessage,
                        isLoading = false
                    )
                }
            }
        }
    }
}

