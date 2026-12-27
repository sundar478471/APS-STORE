package com.abiramipaperstores.inventory.items

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.repository.ItemRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ItemViewModel(
    private val itemRepository: ItemRepository,
    val currentUser: User?,
) : ViewModel() {

    val categories: StateFlow<List<Category>> = itemRepository.getAllCategoriesFlow()
        .map { list -> list.sortedBy { it.name.trim().lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCategoriesCount: StateFlow<Int> = categories
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val brands: StateFlow<List<Brand>> = itemRepository.getAllBrandsFlow()
        .map { list -> list.sortedBy { it.name.trim().lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalBrandsCount: StateFlow<Int> = brands
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val units: StateFlow<List<PaperUnit>> = itemRepository.getAllUnitsFlow()
        .map { list -> list.sortedBy { it.name.trim().lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalUnitsCount: StateFlow<Int> = units
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Search Query States
    private val _categorySearchQuery = MutableStateFlow("")
    val categorySearchQuery: StateFlow<String> = _categorySearchQuery.asStateFlow()

    private val _brandSearchQuery = MutableStateFlow("")
    val brandSearchQuery: StateFlow<String> = _brandSearchQuery.asStateFlow()

    private val _unitSearchQuery = MutableStateFlow("")
    val unitSearchQuery: StateFlow<String> = _unitSearchQuery.asStateFlow()

    // Filtered Lists
    val filteredCategories: StateFlow<List<Category>> = combine(categories, _categorySearchQuery) { list, query ->
        val sorted = list.sortedBy { it.name.trim().lowercase() }
        if (query.isBlank()) sorted
        else sorted.filter { it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredBrands: StateFlow<List<Brand>> = combine(brands, _brandSearchQuery) { list, query ->
        val sorted = list.sortedBy { it.name.trim().lowercase() }
        if (query.isBlank()) sorted
        else sorted.filter { it.name.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredUnits: StateFlow<List<PaperUnit>> = combine(units, _unitSearchQuery) { list, query ->
        val sorted = list.sortedBy { it.name.trim().lowercase() }
        if (query.isBlank()) sorted
        else sorted.filter { it.name.contains(query, ignoreCase = true) || it.symbol.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setCategorySearchQuery(query: String) {
        _categorySearchQuery.value = query
    }

    fun setBrandSearchQuery(query: String) {
        _brandSearchQuery.value = query
    }

    fun setUnitSearchQuery(query: String) {
        _unitSearchQuery.value = query
    }

    private val _isSaving = MutableStateFlow(value = false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _saveSuccess = MutableStateFlow(value = false)
    val saveSuccess: StateFlow<Boolean> = _saveSuccess.asStateFlow()

    fun addPaperItem(
        code: String,
        name: String,
        categoryId: Long,
        brandId: Long?,
        unitId: Long,
        gsmText: String,
        size: String,
        shopStockText: String,
        godownStockText: String,
        minimumStockText: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _statusMessage.value = null

            val gsm = gsmText.toIntOrNull() ?: 0
            val shopStock = shopStockText.toIntOrNull() ?: 0
            val godownStock = godownStockText.toIntOrNull() ?: 0
            val minimumStock = minimumStockText.toIntOrNull() ?: 10

            val result = itemRepository.addPaperItem(
                code = code,
                name = name,
                categoryId = categoryId,
                brandId = brandId,
                unitId = unitId,
                gsm = gsm,
                size = size,
                openingShopStock = shopStock,
                openingGodownStock = godownStock,
                minimumStock = minimumStock,
                currentUser = user
            )

            _isSaving.value = false
            result.onSuccess {
                _saveSuccess.value = true
            }.onFailure { ex ->
                _statusMessage.value = ex.localizedMessage ?: "Failed to add item."
            }
        }
    }

    fun updatePaperItem(
        itemId: Long,
        code: String,
        name: String,
        categoryId: Long,
        brandId: Long?,
        unitId: Long,
        gsmText: String,
        size: String,
        minimumStockText: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _statusMessage.value = null

            val gsm = gsmText.toIntOrNull() ?: 0
            val minimumStock = minimumStockText.toIntOrNull() ?: 10

            val result = itemRepository.updatePaperItem(
                id = itemId,
                code = code,
                name = name,
                categoryId = categoryId,
                brandId = brandId,
                unitId = unitId,
                gsm = gsm,
                size = size,
                minimumStock = minimumStock,
                currentUser = user
            )

            _isSaving.value = false
            result.onSuccess {
                _saveSuccess.value = true
            }.onFailure { ex ->
                _statusMessage.value = ex.localizedMessage ?: "Failed to update item."
            }
        }
    }

    fun deletePaperItem(itemId: Long, onSuccess: () -> Unit) {
        val user = currentUser ?: return
        viewModelScope.launch {
            val result = itemRepository.deletePaperItem(itemId, user)
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _statusMessage.value = ex.localizedMessage ?: "Failed to delete item."
            }
        }
    }

    fun toggleItemActiveStatus(itemId: Long, currentActiveState: Boolean, onSuccess: () -> Unit) {
        val user = currentUser ?: return
        viewModelScope.launch {
            val result = itemRepository.toggleItemActiveStatus(itemId, !currentActiveState, user)
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _statusMessage.value = ex.localizedMessage ?: "Failed to update item status."
            }
        }
    }

    suspend fun getItemForDetail(itemId: Long): PaperItem? {
        return itemRepository.getPaperItemById(itemId)
    }

    fun addCategory(name: String, desc: String) {
        viewModelScope.launch {
            try {
                if (name.isNotBlank()) {
                    itemRepository.addCategory(name, desc)
                    _statusMessage.value = "Category added successfully."
                }
            } catch (ex: Exception) {
                _statusMessage.value = ex.localizedMessage ?: "Error adding category."
            }
        }
    }

    fun addBrand(name: String) {
        viewModelScope.launch {
            try {
                if (name.isNotBlank()) {
                    itemRepository.addBrand(name)
                    _statusMessage.value = "Brand added successfully."
                }
            } catch (ex: Exception) {
                _statusMessage.value = ex.localizedMessage ?: "Error adding brand."
            }
        }
    }

    fun addUnit(name: String, symbol: String) {
        viewModelScope.launch {
            try {
                if (name.isNotBlank() && symbol.isNotBlank()) {
                    itemRepository.addUnit(name, symbol)
                    _statusMessage.value = "Unit added successfully."
                }
            } catch (ex: Exception) {
                _statusMessage.value = ex.localizedMessage ?: "Error adding unit."
            }
        }
    }

    fun updateCategory(id: Long, name: String, desc: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.updateCategory(id, name, desc)
            result.onSuccess {
                _statusMessage.value = "Category updated successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to update category." }
        }
    }

    fun deleteCategory(id: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.deleteCategory(id)
            result.onSuccess {
                _statusMessage.value = "Category deleted successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to delete category." }
        }
    }

    fun updateBrand(id: Long, name: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.updateBrand(id, name)
            result.onSuccess {
                _statusMessage.value = "Brand updated successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to update brand." }
        }
    }

    fun deleteBrand(id: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.deleteBrand(id)
            result.onSuccess {
                _statusMessage.value = "Brand deleted successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to delete brand." }
        }
    }

    fun updateUnit(id: Long, name: String, symbol: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.updateUnit(id, name, symbol)
            result.onSuccess {
                _statusMessage.value = "Unit updated successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to update unit." }
        }
    }

    fun deleteUnit(id: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = itemRepository.deleteUnit(id)
            result.onSuccess {
                _statusMessage.value = "Unit deleted successfully."
                onSuccess()
            }.onFailure { ex -> _statusMessage.value = ex.localizedMessage ?: "Failed to delete unit." }
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
        _saveSuccess.value = false
    }
}
