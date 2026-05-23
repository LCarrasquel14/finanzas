package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.Transaction
import com.example.data.api.GeminiParseResult
import com.example.data.repository.TransactionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FinanceViewModel(
    application: Application,
    private val repository: TransactionRepository
) : AndroidViewModel(application) {

    // Retrieve active transactions list
    val transactions: StateFlow<List<Transaction>> = repository.allTransactions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Current date in YYYY-MM-DD
    val currentDateString: String
        get() {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            return sdf.format(Date())
        }

    // State of the AI parsing call
    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _aiParseResult = MutableStateFlow<GeminiParseResult?>(null)
    val aiParseResult: StateFlow<GeminiParseResult?> = _aiParseResult.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearAiParsedResult() {
        _aiParseResult.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    // Request AI parsing
    fun parseTransactionWithAi(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _isAiLoading.value = true
            _errorMessage.value = null
            _aiParseResult.value = null
            try {
                val result = repository.interpretTransactionText(text, currentDateString)
                if (result.valido) {
                    _aiParseResult.value = result
                } else {
                    _errorMessage.value = result.error ?: "No se pudo interpretar el texto."
                }
            } catch (e: Exception) {
                _errorMessage.value = "Error al conectar con la IA: ${e.localizedMessage}"
            } finally {
                _isAiLoading.value = false
            }
        }
    }

    // Insert transaction
    fun insertTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.insert(transaction)
        }
    }

    // Direct manual insertion helper (takes individual fields)
    fun insertTransaction(
        description: String,
        amount: Double,
        type: String,
        category: String,
        date: String
    ) {
        viewModelScope.launch {
            val transaction = Transaction(
                description = description.trim(),
                amount = amount,
                type = type,
                category = category,
                date = date
            )
            repository.insert(transaction)
        }
    }

    // Delete transaction
    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.delete(transaction)
        }
    }

    // Delete transaction by ID
    fun deleteTransactionById(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    // Create factory for dependency injection
    class Factory(
        private val application: Application,
        private val repository: TransactionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(FinanceViewModel::class.java)) {
                return FinanceViewModel(application, repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
