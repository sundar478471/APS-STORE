package com.abiramipaperstores.inventory.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.repository.ItemRepository
import com.abiramipaperstores.inventory.repository.StockRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class TransactionViewModel(
    private val stockRepository: StockRepository,
    private val itemRepository: ItemRepository,
    val currentUser: User?,
) : ViewModel() {

    val paperItems: StateFlow<List<PaperItem>> = itemRepository.getAllPaperItemsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTransactions: StateFlow<List<StockTransaction>> = stockRepository.getAllTransactionsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isProcessing = MutableStateFlow(value = false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _txnSuccess = MutableStateFlow(false)
    val txnSuccess: StateFlow<Boolean> = _txnSuccess.asStateFlow()

    fun recordOpeningStock(
        itemId: Long,
        shopQtyText: String,
        godownQtyText: String,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            try {
                _isProcessing.value = true
                _errorMessage.value = null

                val shopQty = shopQtyText.toIntOrNull() ?: 0
                val godownQty = godownQtyText.toIntOrNull() ?: 0

                val result = stockRepository.recordOpeningStock(
                    itemId = itemId,
                    shopQty = shopQty,
                    godownQty = godownQty,
                    remarks = remarks,
                    currentUser = user
                )

                _isProcessing.value = false
                result.onSuccess {
                    _txnSuccess.value = true
                }.onFailure { ex ->
                    _errorMessage.value = ex.localizedMessage ?: "Failed to set opening stock."
                }
            } catch (ex: Exception) {
                _isProcessing.value = false
                _errorMessage.value = "System Error: ${ex.localizedMessage}"
            }
        }
    }

    fun recordSale(
        itemId: Long,
        location: StockLocation = StockLocation.SHOP,
        quantityText: String,
        saleType: SaleType,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val quantity = quantityText.toIntOrNull() ?: 0
            val result = stockRepository.recordSale(
                itemId = itemId,
                location = location,
                quantity = quantity,
                saleType = saleType,
                remarks = remarks,
                currentUser = user
            )

            _isProcessing.value = false
            result.onSuccess {
                _txnSuccess.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to record sale."
            }
        }
    }

    fun recordStockTransfer(
        itemId: Long,
        fromLocation: StockLocation,
        toLocation: StockLocation,
        quantityText: String,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val quantity = quantityText.toIntOrNull() ?: 0
            val result = stockRepository.recordStockTransfer(
                itemId = itemId,
                fromLocation = fromLocation,
                toLocation = toLocation,
                quantity = quantity,
                remarks = remarks,
                currentUser = user
            )

            _isProcessing.value = false
            result.onSuccess {
                _txnSuccess.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to transfer stock."
            }
        }
    }

    fun recordGodownToShopTransfer(
        itemId: Long,
        quantityText: String,
        remarks: String
    ) {
        recordStockTransfer(
            itemId = itemId,
            fromLocation = StockLocation.GODOWN,
            toLocation = StockLocation.SHOP,
            quantityText = quantityText,
            remarks = remarks
        )
    }

    fun recordReturn(
        itemId: Long,
        location: StockLocation = StockLocation.SHOP,
        quantityText: String,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val quantity = quantityText.toIntOrNull() ?: 0
            val result = stockRepository.recordReturn(
                itemId = itemId,
                location = location,
                quantity = quantity,
                remarks = remarks,
                currentUser = user
            )

            _isProcessing.value = false
            result.onSuccess {
                _txnSuccess.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to record return."
            }
        }
    }

    fun recordStockEntry(
        itemId: Long,
        location: StockLocation,
        quantityText: String,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            try {
                _isProcessing.value = true
                _errorMessage.value = null

                val quantity = quantityText.toIntOrNull() ?: 0
                val result = stockRepository.recordStockEntry(
                    itemId = itemId,
                    location = location,
                    quantity = quantity,
                    remarks = remarks,
                    currentUser = user
                )

                _isProcessing.value = false
                result.onSuccess {
                    _txnSuccess.value = true
                }.onFailure { ex ->
                    _errorMessage.value = ex.localizedMessage ?: "Failed to record stock entry."
                }
            } catch (ex: Exception) {
                _isProcessing.value = false
                _errorMessage.value = "System Error: ${ex.localizedMessage}"
            }
        }
    }

    fun recordStockAdjustment(
        itemId: Long,
        location: StockLocation,
        isAddition: Boolean,
        quantityText: String,
        remarks: String
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val quantity = quantityText.toIntOrNull() ?: 0
            val result = stockRepository.recordAdjustment(
                itemId = itemId,
                location = location,
                isAddition = isAddition,
                quantity = quantity,
                remarks = remarks,
                currentUser = user
            )

            _isProcessing.value = false
            result.onSuccess {
                _txnSuccess.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to adjust stock."
            }
        }
    }

    fun reverseTransaction(
        targetTxnId: Long,
        reason: String,
        onSuccess: () -> Unit
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val result = stockRepository.reverseTransaction(targetTxnId, user, reason)
            _isProcessing.value = false

            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to reverse transaction."
            }
        }
    }

    suspend fun getTransactionById(id: Long): StockTransaction? {
        return stockRepository.getTransactionById(id)
    }

    fun updateTransaction(
        transactionId: Long,
        quantityText: String,
        remarks: String,
        referenceId: String?,
        onSuccess: () -> Unit
    ) {
        val user = currentUser ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _errorMessage.value = null

            val quantity = quantityText.toIntOrNull() ?: 0
            val result = stockRepository.updateTransaction(
                targetTxnId = transactionId,
                newQuantity = quantity,
                newRemarks = remarks,
                newReferenceId = referenceId,
                user = user
            )

            _isProcessing.value = false
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to update transaction."
            }
        }
    }

    fun resetState() {
        _txnSuccess.value = false
        _errorMessage.value = null
    }
}
