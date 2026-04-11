package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val PHONE_EXPLORER_ROUTE = "phone_explorer"

@Composable
fun PhoneExplorerRoute(navController: NavController) {
	PhoneExplorerScreen(onBack = { navController.popBackStack() })
}

fun NavGraphBuilder.phoneExplorerDestination(navController: NavController) {
	composable(PHONE_EXPLORER_ROUTE) {
		PhoneExplorerRoute(navController)
	}
}
