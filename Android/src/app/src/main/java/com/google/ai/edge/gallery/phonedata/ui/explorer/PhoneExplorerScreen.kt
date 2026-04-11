package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneExplorerScreen(
	onBack: () -> Unit,
	viewModel: PhoneExplorerViewModel = koinViewModel(),
) {
	val state by viewModel.state.collectAsState()

	LaunchedEffect(Unit) { viewModel.loadDashboard() }

	Scaffold(
		topBar = {
			TopAppBar(
				title = { Text("Phone Explorer") },
				navigationIcon = {
					IconButton(onClick = onBack) {
						Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
					}
				},
			)
		},
	) { padding ->
		Column(Modifier.padding(padding)) {
			TabRow(selectedTabIndex = state.selectedTab.ordinal) {
				ExplorerTab.values().forEach { tab ->
					Tab(
						selected = state.selectedTab == tab,
						onClick = {
							viewModel.selectTab(tab)
							when (tab) {
								ExplorerTab.DASHBOARD -> viewModel.loadDashboard()
								ExplorerTab.BROWSE -> if (state.browse.rows.isEmpty()) viewModel.selectBrowseSource(null)
								else -> Unit
							}
						},
						text = { Text(tab.label()) },
					)
				}
			}
			when (state.selectedTab) {
				ExplorerTab.DASHBOARD -> DashboardPane(state.dashboard, onReload = { days -> viewModel.loadDashboard(days) })
				ExplorerTab.BROWSE -> BrowsePane(state.browse, viewModel::selectBrowseSource, viewModel::loadBrowseNextPage)
				ExplorerTab.SEARCH -> SearchPane(state.search, viewModel::onSearchQueryChange)
				ExplorerTab.ASK -> AskPane(state.ask, viewModel::ask)
			}
		}
	}
}

private fun ExplorerTab.label() = when (this) {
	ExplorerTab.DASHBOARD -> "Dashboard"
	ExplorerTab.BROWSE -> "Browse"
	ExplorerTab.SEARCH -> "Search"
	ExplorerTab.ASK -> "Ask"
}
