package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.usecase.DeleteJobUseCase
import com.clarityboost.app.domain.usecase.GetProcessingHistoryUseCase
import com.clarityboost.app.domain.usecase.ToggleFavoriteUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var getProcessingHistoryUseCase: GetProcessingHistoryUseCase
    private lateinit var processingHistoryRepository: ProcessingHistoryRepository
    private lateinit var toggleFavoriteUseCase: ToggleFavoriteUseCase
    private lateinit var deleteJobUseCase: DeleteJobUseCase
    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        getProcessingHistoryUseCase = mock(GetProcessingHistoryUseCase::class.java)
        processingHistoryRepository = mock(ProcessingHistoryRepository::class.java)
        toggleFavoriteUseCase = mock(ToggleFavoriteUseCase::class.java)
        deleteJobUseCase = mock(DeleteJobUseCase::class.java)
        
        viewModel = HistoryViewModel(
            getProcessingHistoryUseCase,
            processingHistoryRepository,
            toggleFavoriteUseCase,
            deleteJobUseCase
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `test initial state is loading`() = runTest {
        assertTrue(viewModel.historyState.value is HistoryUiState.Loading)
    }

    @Test
    fun `test filter changes updates flow`() = runTest {
        val jobs = listOf(
            ProcessingHistory(jobId = "1", userId = "user1", enhancementType = "upscale"),
            ProcessingHistory(jobId = "2", userId = "user1", enhancementType = "denoise")
        )
        `when`(getProcessingHistoryUseCase("user1")).thenReturn(flowOf(jobs))
        
        viewModel.setFilter("user1", "upscale")
        advanceUntilIdle()
        
        val state = viewModel.historyState.value as HistoryUiState.Success
        assertEquals(1, state.jobs.size)
        assertEquals("upscale", state.jobs[0].enhancementType)
    }

    @Test
    fun `test loading state toggles correctly`() = runTest {
        `when`(getProcessingHistoryUseCase("user1")).thenReturn(flowOf(emptyList()))
        
        // Assert isLoading is true at the start
        assertTrue(viewModel.historyState.value is HistoryUiState.Loading)
        
        viewModel.loadHistory("user1")
        advanceUntilIdle()
        
        assertTrue(viewModel.historyState.value is HistoryUiState.Empty)
    }

    @Test
    fun `test empty state rendered when jobs list is empty`() = runTest {
        `when`(getProcessingHistoryUseCase("user1")).thenReturn(flowOf(emptyList()))
        
        viewModel.loadHistory("user1")
        advanceUntilIdle()
        
        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Empty)
    }
}
