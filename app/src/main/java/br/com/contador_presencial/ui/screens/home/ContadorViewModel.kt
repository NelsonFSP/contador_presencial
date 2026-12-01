package br.com.contador_presencial.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.contador_presencial.domain.repository.HistoricoVisitasRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ContadorViewModel (
    historicoVisitasRepository: HistoricoVisitasRepository,
): ViewModel(){
    val visitCount: StateFlow<Int> =
        historicoVisitasRepository
            .observeAll()
            .map { it.size }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(),
                initialValue = 0
            )

    companion object{
        fun provideFactory(
            historicoVisitasRepository: HistoricoVisitasRepository,
        ): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                ContadorViewModel(
                    historicoVisitasRepository = historicoVisitasRepository,
                )
            }
        }
    }
}