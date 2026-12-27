package com.abiramipaperstores.inventory.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.InventoryFilter
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.repository.ItemRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class)
class InventoryViewModel(
    itemRepository: ItemRepository,
    val currentUser: User?,
) : ViewModel() {

    private val _rawSearchQuery = MutableStateFlow("")
    val rawSearchQuery: StateFlow<String> = _rawSearchQuery.asStateFlow()

    // 300ms Debounced Search Query to prevent unnecessary rapid filtering or network calls
    val debouncedSearchQuery: StateFlow<String> = _rawSearchQuery
        .debounce(300.milliseconds)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _selectedFilter = MutableStateFlow(InventoryFilter.ALL)
    val selectedFilter: StateFlow<InventoryFilter> = _selectedFilter.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<Long?>(null)
    val selectedCategoryFilter: StateFlow<Long?> = _selectedCategoryFilter.asStateFlow()

    private val _isRefreshing = MutableStateFlow(value = false)

    @Suppress("unused")
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val categories = itemRepository.getAllCategoriesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paperItems: StateFlow<List<PaperItem>> = combine(
        itemRepository.getAllPaperItemsFlow(),
        debouncedSearchQuery,
        _selectedFilter,
        _selectedCategoryFilter,
    ) { items, query, filter, catId ->
        items.filter { item ->
            // Search matching name, code, brand, category, size, or gsm
            val matchesQuery = query.isBlank() ||
                    item.name.contains(query, ignoreCase = true) ||
                    item.code.contains(query, ignoreCase = true) ||
                    item.brandName.contains(query, ignoreCase = true) ||
                    item.categoryName.contains(query, ignoreCase = true) ||
                    item.size.contains(query, ignoreCase = true) ||
                    item.gsm.toString().contains(query)

            val matchesCategory = (catId == null) || (item.categoryId == catId)

            val matchesFilter = when (filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.SHOP -> item.shopStock > 0
                InventoryFilter.GODOWN -> item.godownStock > 0
                InventoryFilter.LOW_STOCK -> item.isLowStock
                InventoryFilter.OUT_OF_STOCK -> item.isOutOfStock
            }

            matchesQuery && matchesCategory && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onSearchQueryChange(query: String) {
        _rawSearchQuery.value = query
    }

    fun onFilterSelect(filter: InventoryFilter) {
        _selectedFilter.value = filter
    }

    fun onCategorySelect(catId: Long?) {
        _selectedCategoryFilter.value = catId
    }

    @Suppress("unused")
    fun refreshInventory() {
        _isRefreshing.value = true
        _isRefreshing.value = false
    }
}
