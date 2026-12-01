package com.mangaenglish.assistant.presentation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaenglish.assistant.AppContainer
import com.mangaenglish.assistant.presentation.history.HistoryRoute
import com.mangaenglish.assistant.presentation.history.HistoryViewModel
import com.mangaenglish.assistant.presentation.home.HomeRoute
import com.mangaenglish.assistant.presentation.home.HomeViewModel
import com.mangaenglish.assistant.presentation.vocabulary.VocabularyRoute
import com.mangaenglish.assistant.presentation.vocabulary.VocabularyViewModel
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val topBarTitle: String,
    val icon: ImageVector,
) {
    HOME("Início", "Manga English Assistant", Icons.Default.Home),
    HISTORY("Histórico", "Histórico de Leituras", Icons.Default.DateRange),
    VOCABULARY("Vocabulário", "Vocabulário e Revisão", Icons.Default.Star),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    appContainer: AppContainer,
) {
    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.provideFactory(appContainer),
    )
    val historyViewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.provideFactory(appContainer),
    )
    val vocabularyViewModel: VocabularyViewModel = viewModel(
        factory = VocabularyViewModel.provideFactory(appContainer),
    )

    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showAddVocabularyDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text(text = "Limpar todo o histórico?") },
            text = { Text(text = "Os itens salvos no seu Vocabulário continuarão intactos.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        historyViewModel.clearAll()
                        showMessage("Histórico limpo.")
                    },
                ) {
                    Text(text = "Limpar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(text = "Cancelar")
                }
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = selectedTab.topBarTitle) },
                actions = {
                    when (selectedTab) {
                        MainTab.HISTORY -> {
                            if (historyState.items.isNotEmpty()) {
                                IconButton(onClick = { showClearHistoryDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Limpar histórico",
                                    )
                                }
                            }
                        }

                        MainTab.VOCABULARY -> {
                            IconButton(onClick = { showAddVocabularyDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Adicionar expressão ao vocabulário",
                                )
                            }
                        }

                        MainTab.HOME -> Unit
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                        label = { Text(text = tab.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        when (selectedTab) {
            MainTab.HOME -> HomeRoute(
                viewModel = homeViewModel,
                onShowMessage = showMessage,
                modifier = contentModifier,
            )

            MainTab.HISTORY -> HistoryRoute(
                viewModel = historyViewModel,
                onShowMessage = showMessage,
                modifier = contentModifier,
            )

            MainTab.VOCABULARY -> VocabularyRoute(
                viewModel = vocabularyViewModel,
                showAddDialog = showAddVocabularyDialog,
                onDismissAddDialog = { showAddVocabularyDialog = false },
                onShowMessage = showMessage,
                modifier = contentModifier,
            )
        }
    }
}
