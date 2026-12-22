package io.github.jqssun.airplay.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(viewModel: MainViewModel) {
    val logs by viewModel.logs.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val opened = remember { booleanArrayOf(false) }
    val tv = isTv()

    LaunchedEffect(logs.size) {
        if (logs.isEmpty()) return@LaunchedEffect
        // follow new lines only when already at the bottom, never while reading older ones
        val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (last < 0 || !opened[0] || last >= logs.size - 6) listState.scrollToItem(logs.size - 1)
        opened[0] = true
    }
    LaunchedEffect(tv) {
        if (tv) focusRequester.requestFocusUntilLanded(attempts = 5)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_logs)) },
                actions = {
                    IconButton(onClick = viewModel::exportLogs, modifier = Modifier.dpadFocus()) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.btn_export))
                    }
                    IconButton(onClick = viewModel::clearLogs, modifier = Modifier.dpadFocus()) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.btn_clear))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (tv) {
                Text(
                    stringResource(R.string.logs_hint),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val page = listState.layoutInfo.viewportSize.height
                        val delta = when (e.key) {
                            Key.DirectionUp -> -page * 0.2f
                            Key.DirectionDown -> page * 0.2f
                            Key.DirectionLeft -> -page * 0.9f
                            Key.DirectionRight -> page * 0.9f
                            else -> return@onPreviewKeyEvent false
                        }
                        // at either end up/down leave the list: buttons above, tabs below
                        val canMove = if (delta < 0) listState.canScrollBackward else listState.canScrollForward
                        if (canMove) scope.launch { listState.scrollBy(delta) }
                        canMove || e.key == Key.DirectionLeft || e.key == Key.DirectionRight
                    }
                    .dpadFocus()
                    .focusable(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(logs) {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if ("ERRORE" in it || "NON SUPPORTATO" in it) MaterialTheme.colorScheme.error
                            else Color.Unspecified,
                    )
                }
            }
        }
    }
}
