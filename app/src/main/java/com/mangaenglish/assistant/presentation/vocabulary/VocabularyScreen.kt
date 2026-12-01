package com.mangaenglish.assistant.presentation.vocabulary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mangaenglish.assistant.domain.vocabulary.VocabularyItem

@Composable
fun VocabularyRoute(
    viewModel: VocabularyViewModel,
    showAddDialog: Boolean,
    onDismissAddDialog: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (showAddDialog) {
        AddVocabularyDialog(
            onDismiss = onDismissAddDialog,
            onConfirm = { expression, meaning, context ->
                viewModel.addManualWord(expression, meaning, context)
                onDismissAddDialog()
                onShowMessage("Palavra salva no Vocabulário!")
            },
        )
    }

    VocabularyScreen(
        uiState = uiState,
        onSelectFilter = viewModel::setFilter,
        onSetReviewMode = viewModel::setReviewMode,
        onRevealAnswer = viewModel::revealReviewAnswer,
        onReviewAgain = viewModel::markReviewAgain,
        onReviewMastered = { item ->
            viewModel.markReviewMastered(item)
            onShowMessage("Marcado como dominado!")
        },
        onToggleMastered = { item ->
            viewModel.toggleMastered(item)
            val msg = if (item.isMastered) "Voltou para revisão." else "Marcado como dominado!"
            onShowMessage(msg)
        },
        onDeleteItem = { item ->
            viewModel.deleteItem(item.id)
            onShowMessage("Removido do Vocabulário.")
        },
        modifier = modifier,
    )
}

@Composable
fun VocabularyScreen(
    uiState: VocabularyUiState,
    onSelectFilter: (VocabularyFilter) -> Unit,
    onSetReviewMode: (Boolean) -> Unit,
    onRevealAnswer: () -> Unit,
    onReviewAgain: (VocabularyItem) -> Unit,
    onReviewMastered: (VocabularyItem) -> Unit,
    onToggleMastered: (VocabularyItem) -> Unit,
    onDeleteItem: (VocabularyItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        SummaryAndModeHeader(
            pendingCount = uiState.toReviewItems.size,
            masteredCount = uiState.masteredCount,
            isReviewMode = uiState.isReviewMode,
            onSetReviewMode = onSetReviewMode,
        )

        if (uiState.isReviewMode) {
            FlashcardReviewContent(
                uiState = uiState,
                onRevealAnswer = onRevealAnswer,
                onReviewAgain = onReviewAgain,
                onReviewMastered = onReviewMastered,
                onExitReview = { onSetReviewMode(false) },
            )
        } else {
            FilterChipsRow(
                selected = uiState.filter,
                onSelect = onSelectFilter,
            )

            if (uiState.visibleItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (uiState.allItems.isEmpty()) {
                                "Seu vocabulário está vazio"
                            } else {
                                "Nenhum item neste filtro"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Salve expressões direto do painel flutuante (★ Salvar no Vocabulário), pelo Histórico ou tocando no botão + acima.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = uiState.visibleItems,
                        key = { it.id },
                    ) { item ->
                        VocabularyItemCard(
                            item = item,
                            onToggleMastered = { onToggleMastered(item) },
                            onDelete = { onDeleteItem(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryAndModeHeader(
    pendingCount: Int,
    masteredCount: Int,
    isReviewMode: Boolean,
    onSetReviewMode: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$pendingCount para revisar • $masteredCount dominados",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (isReviewMode) "Modo revisão (Flashcards A1–A2)" else "Lista salva offline no aparelho",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (isReviewMode) {
                OutlinedButton(onClick = { onSetReviewMode(false) }) {
                    Text(text = "Lista")
                }
            } else {
                Button(
                    onClick = { onSetReviewMode(true) },
                    enabled = pendingCount > 0,
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Revisar")
                }
            }
        }
    }
}

@Composable
private fun FilterChipsRow(
    selected: VocabularyFilter,
    onSelect: (VocabularyFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VocabularyFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(text = filter.label) },
            )
        }
    }
}

@Composable
private fun FlashcardReviewContent(
    uiState: VocabularyUiState,
    onRevealAnswer: () -> Unit,
    onReviewAgain: (VocabularyItem) -> Unit,
    onReviewMastered: (VocabularyItem) -> Unit,
    onExitReview: () -> Unit,
) {
    val item = uiState.currentReviewItem
    if (item == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(48.dp),
                )
                Text(
                    text = "Tudo revisado!",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Você dominou todas as expressões pendentes da sua lista.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = onExitReview) {
                    Text(text = "Voltar para a lista")
                }
            }
        }
        return
    }

    val totalPending = uiState.toReviewItems.size
    val cardNumber = (uiState.reviewIndex + 1).coerceAtMost(totalPending)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Cartão $cardNumber de $totalPending • Revisões anteriores: ${item.reviewCount}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Expressão / Trecho",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item.expression,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (item.contextExcerpt.isNotBlank() && item.contextExcerpt != item.expression) {
                    Text(
                        text = "Contexto: \"${item.contextExcerpt}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.isAnswerVisible) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = item.meaning,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }

        if (!uiState.isAnswerVisible) {
            Button(
                onClick = onRevealAnswer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(text = "Mostrar explicação")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onReviewAgain(item) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Revisar depois")
                }

                Button(
                    onClick = { onReviewMastered(item) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Dominei!")
                }
            }
        }
    }
}

@Composable
private fun VocabularyItemCard(
    item: VocabularyItem,
    onToggleMastered: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isMastered) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = item.expression,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Excluir do vocabulário",
                    )
                }
            }

            Text(
                text = item.meaning,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (item.contextExcerpt.isNotBlank() && item.contextExcerpt != item.expression) {
                Text(
                    text = "Mangá: \"${item.contextExcerpt}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Revisões: ${item.reviewCount}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FilledTonalButton(onClick = onToggleMastered) {
                    Icon(
                        imageVector = if (item.isMastered) Icons.Default.Refresh else Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (item.isMastered) "Revisar" else "Dominar")
                }
            }
        }
    }
}

@Composable
private fun AddVocabularyDialog(
    onDismiss: () -> Unit,
    onConfirm: (expression: String, meaning: String, context: String) -> Unit,
) {
    var expression by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var context by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Nova palavra / expressão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = expression,
                    onValueChange = { expression = it },
                    label = { Text(text = "Expressão em inglês") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = meaning,
                    onValueChange = { meaning = it },
                    label = { Text(text = "Explicação ou significado") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    label = { Text(text = "Frase do mangá (opcional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(expression, meaning, context) },
                enabled = expression.isNotBlank() && meaning.isNotBlank(),
            ) {
                Text(text = "Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancelar")
            }
        },
    )
}
