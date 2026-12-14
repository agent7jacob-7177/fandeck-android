package com.code7.fandeck.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/**
 * Runs [block] with the ViewModel from [create], held in a [ViewModelStore] that is cleared when [block]
 * ends. Call it inside `runTest`, so `viewModelScope` is cancelled before the database closes and before
 * `Dispatchers.resetMain()`.
 */
inline fun <reified VM : ViewModel, R> withClearedViewModel(
    noinline create: () -> VM,
    block: (VM) -> R,
): R {
    val store = ViewModelStore()
    val factory = viewModelFactory { initializer { create() } }
    try {
        return block(ViewModelProvider.create(store, factory)[VM::class])
    } finally {
        store.clear()
    }
}
