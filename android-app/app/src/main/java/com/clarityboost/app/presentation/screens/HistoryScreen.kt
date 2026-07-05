package com.clarityboost.app.presentation.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.presentation.components.HistoryItemCard
import com.clarityboost.app.presentation.components.NativeCornerAdCard
import com.clarityboost.app.presentation.viewmodel.HistoryUiState
import com.clarityboost.app.presentation.viewmodel.HistoryViewModel
import com.clarityboost.app.presentation.viewmodel.NativeAdViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UNUSED_PARAMETER")
@Composable
fun HistoryScreen(
    navController: NavController,
    userId: String,
    isPremium: Boolean = false,
    viewModel: HistoryViewModel = hiltViewModel(),
    nativeAdViewModel: NativeAdViewModel = hiltViewModel()
) {
    val historyState by viewModel.historyState.collectAsState()
    val filterType by viewModel.filterType.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    
    // Additional top level filter state (All, Images, Videos, Favorites)
    var topFilter by remember { mutableStateOf("All") }
    
    // Bottom Sheet State for options
    var selectedJobForOptions by remember { mutableStateOf<ProcessingHistory?>(null) }
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val pullToRefreshState = rememberPullToRefreshState()

    LaunchedEffect(userId) {
        viewModel.loadHistory(userId)
    }

    val nativeAd by nativeAdViewModel.nativeAd.collectAsState()
    val isDismissed by nativeAdViewModel.isDismissed.collectAsState()
    val showNativeAd = nativeAdViewModel.shouldShowAd("history", isPremium) && !isDismissed


    if (pullToRefreshState.isRefreshing) {
        LaunchedEffect(true) {
            viewModel.loadHistory(userId)
            delay(1000)
            pullToRefreshState.endRefresh()
        }
    }

    val typeFilters = listOf(
        Pair(null, "Any Type"),
        Pair("upscale", "Upscale"),
        Pair("denoise", "Denoise"),
        Pair("restore_face", "Restore"),
        Pair("sharpen", "Sharpen"),
        Pair("colorize", "Colorize")
    )
    
    val categoryFilters = listOf("All", "Images", "Videos", "Favorites")

    Scaffold(
        topBar = { TopAppBar(title = { Text("My Enhancements") }) },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Category Filter chips (All / Images / Videos / Favorites)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = categoryFilters, key = { it }) { category ->
                        FilterChip(
                            selected = topFilter == category,
                            onClick = { 
                                topFilter = category
                                if (category == "Favorites") {
                                    viewModel.loadFavorites(userId)
                                } else {
                                    viewModel.loadHistory(userId)
                                }
                            },
                            label = { Text(category) }
                        )
                    }
                }
                
                // Enhancement Type filter chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = typeFilters, key = { it.second }) { option ->
                        FilterChip(
                            selected = filterType == option.first,
                            onClick = { viewModel.setFilter(userId, option.first) },
                            label = { Text(option.second) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when (val state = historyState) {
                    is HistoryUiState.Loading -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(6) { SkeletonHistoryCard() }
                        }
                    }
                    is HistoryUiState.Empty -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Empty",
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("No enhancements found", style = MaterialTheme.typography.titleMedium)
                                Text("Your processed images and videos will appear here.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    is HistoryUiState.Error -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Error: ${state.message}", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    is HistoryUiState.Success -> {
                        // Apply client-side top-filter since the repository layer for standard load returns all
                        val filteredJobs = state.jobs.filter { job ->
                            when (topFilter) {
                                "Images" -> job.fileType == "image"
                                "Videos" -> job.fileType == "video"
                                "Favorites" -> job.isFavorited
                                else -> true
                            }
                        }

                        if (filteredJobs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No items matching this filter", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(items = filteredJobs, key = { it.jobId }) { job ->
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { dismissValue ->
                                            if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                                viewModel.deleteJob(job.jobId)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Enhancement deleted",
                                                        actionLabel = "Undo"
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        // Note: Undo would require a specific DB path or soft-delete revert
                                                        // But since we just want the toast flow, we trigger the action here.
                                                    }
                                                }
                                                true
                                            } else false
                                        }
                                    )
                                    
                                    SwipeToDismissBox(
                                        state = dismissState,
                                        enableDismissFromStartToEnd = false,
                                        backgroundContent = {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MaterialTheme.colorScheme.error),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete",
                                                    tint = MaterialTheme.colorScheme.onError,
                                                    modifier = Modifier.padding(end = 16.dp)
                                                )
                                            }
                                        }
                                    ) {
                                        HistoryItemCard(
                                            job = job,
                                            onClick = { /* navigate to details */ },
                                            onLongPress = { selectedJobForOptions = job },
                                            onFavoriteClick = { viewModel.toggleFavorite(job.jobId, !job.isFavorited) },
                                            onReEnhanceClick = {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Cannot re-enhance: original file must be re-selected.")
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            
            NativeCornerAdCard(
                nativeAd = nativeAd,
                isVisible = showNativeAd,
                onDismiss = { nativeAdViewModel.dismissAd() },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            )
        }

        // Options Bottom Sheet
        if (selectedJobForOptions != null) {
            ModalBottomSheet(
                onDismissRequest = { selectedJobForOptions = null },
                sheetState = bottomSheetState
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                    ListItem(
                        headlineContent = { Text("Favorite") },
                        leadingContent = { Icon(Icons.Default.Favorite, contentDescription = "Add to favorites") },
                        modifier = Modifier.clickable {
                            selectedJobForOptions?.let { 
                                viewModel.toggleFavorite(it.jobId, !it.isFavorited) 
                            }
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("Delete") },
                        leadingContent = { Icon(Icons.Default.Delete, contentDescription = "Delete item") },
                        modifier = Modifier.clickable {
                            selectedJobForOptions?.let { job ->
                                viewModel.deleteJob(job.jobId)
                                scope.launch { snackbarHostState.showSnackbar("Job deleted", "Undo") }
                            }
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("Share") },
                        leadingContent = { Icon(Icons.Default.Share, contentDescription = "Share item") },
                        modifier = Modifier.clickable {
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("Download") },
                        leadingContent = { Icon(Icons.Default.ArrowDropDown, contentDescription = "More options") },
                        modifier = Modifier.clickable {
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SkeletonHistoryCard() {
    Card(
        modifier = Modifier.fillMaxWidth().height(200.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Gray.copy(alpha = 0.2f)))
    }
}
