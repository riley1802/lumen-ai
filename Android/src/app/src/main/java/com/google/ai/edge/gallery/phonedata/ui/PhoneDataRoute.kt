package com.google.ai.edge.gallery.phonedata.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val PHONE_DATA_ROUTE = "phone_data"

@Composable
fun PhoneDataRoute(navController: NavController) {
	PhoneDataScreen(onBack = { navController.popBackStack() })
}

fun NavGraphBuilder.phoneDataDestination(navController: NavController) {
	composable(PHONE_DATA_ROUTE) {
		PhoneDataRoute(navController)
	}
}
