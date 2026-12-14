package com.splitify.app.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.theme.splitify
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.splitify.app.ui.auth.AuthViewModel
import com.splitify.app.ui.auth.LoginScreen
import com.splitify.app.ui.auth.RegisterScreen
import com.splitify.app.ui.group.GroupScreen
import com.splitify.app.ui.group.lists.ShoppingListScreen
import com.splitify.app.ui.group.more.InvitesScreen
import com.splitify.app.ui.group.more.MembersScreen
import com.splitify.app.ui.group.more.PlacesScreen
import com.splitify.app.ui.group.more.RecurringScreen
import com.splitify.app.ui.groups.GroupsScreen
import kotlinx.serialization.Serializable

@Serializable data object LoginRoute
@Serializable data object RegisterRoute
@Serializable data object GroupsRoute
@Serializable data class GroupRoute(val groupId: Long)
@Serializable data class ShoppingListRoute(val groupId: Long, val listId: Long)
@Serializable data class MembersRoute(val groupId: Long)
@Serializable data class RecurringRoute(val groupId: Long)
@Serializable data class PlacesRoute(val groupId: Long)
@Serializable data class InvitesRoute(val groupId: Long)

private const val NAV_MS = 260

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(): EnterTransition =
    slideInHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { it / 8 } + fadeIn(tween(NAV_MS))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(): ExitTransition =
    fadeOut(tween(NAV_MS / 2))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(): EnterTransition =
    fadeIn(tween(NAV_MS))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(): ExitTransition =
    slideOutHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(NAV_MS / 2))

@Composable
fun AppNavHost(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    startDestination: Any,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { enter() },
        exitTransition = { exit() },
        popEnterTransition = { popEnter() },
        popExitTransition = { popExit() },
    ) {
        composable<LoginRoute> {
            LoginScreen(
                viewModel = authViewModel,
                onNavigateToRegister = { navController.navigate(RegisterRoute) { launchSingleTop = true } },
            )
        }
        composable<RegisterRoute> {
            RegisterScreen(
                viewModel = authViewModel,
                onNavigateToLogin = { navController.popBackStack() },
            )
        }
        composable<GroupsRoute> {
            GroupsHome(navController)
        }
        composable<GroupRoute> { entry ->
            val groupId = entry.toRoute<GroupRoute>().groupId
            GroupPane(navController, groupId, onBack = { navController.popBackStack() })
        }
        composable<ShoppingListRoute> { entry ->
            val route = entry.toRoute<ShoppingListRoute>()
            ReadableWidth {
                ShoppingListScreen(
                    groupId = route.groupId,
                    listId = route.listId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<MembersRoute> { entry ->
            ReadableWidth {
                MembersScreen(groupId = entry.toRoute<MembersRoute>().groupId, onBack = { navController.popBackStack() })
            }
        }
        composable<RecurringRoute> { entry ->
            ReadableWidth {
                RecurringScreen(groupId = entry.toRoute<RecurringRoute>().groupId, onBack = { navController.popBackStack() })
            }
        }
        composable<PlacesRoute> { entry ->
            ReadableWidth {
                PlacesScreen(groupId = entry.toRoute<PlacesRoute>().groupId, onBack = { navController.popBackStack() })
            }
        }
        composable<InvitesRoute> { entry ->
            ReadableWidth {
                InvitesScreen(groupId = entry.toRoute<InvitesRoute>().groupId, onBack = { navController.popBackStack() })
            }
        }
    }
}

/** Phones: plain list. Unfolded / tablets (>= 600 dp): groups list | open group. */
@Composable
private fun GroupsHome(navController: NavHostController) {
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = LocalConfiguration.current.screenWidthDp >= TWO_PANE_MIN_WIDTH_DP
    if (!wide) {
        // Folding the device with a group open keeps that group open.
        LaunchedEffect(Unit) {
            selected?.let { id ->
                selected = null
                navController.navigate(GroupRoute(id))
            }
        }
        GroupsScreen(onOpenGroup = { id -> navController.navigate(GroupRoute(id)) })
        return
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(380.dp).fillMaxHeight()) {
            GroupsScreen(onOpenGroup = { id -> selected = id }, selectedGroupId = selected)
        }
        VerticalDivider(color = MaterialTheme.splitify.cardBorder)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val id = selected
            if (id == null) {
                Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Outlined.Groups,
                        title = "Pick a group",
                        message = "Choose a group on the left to see balances, activity and lists.",
                    )
                }
            } else {
                key(id) { GroupPane(navController, id, onBack = null) }
            }
        }
    }
}

@Composable
private fun GroupPane(navController: NavHostController, groupId: Long, onBack: (() -> Unit)?) {
    GroupScreen(
        groupId = groupId,
        onBack = onBack,
        onOpenList = { listId -> navController.navigate(ShoppingListRoute(groupId, listId)) },
        onOpenMembers = { navController.navigate(MembersRoute(groupId)) },
        onOpenRecurring = { navController.navigate(RecurringRoute(groupId)) },
        onOpenPlaces = { navController.navigate(PlacesRoute(groupId)) },
        onOpenInvites = { navController.navigate(InvitesRoute(groupId)) },
    )
}

/** Caps single-column screens at a readable width on large displays. */
@Composable
private fun ReadableWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { content() }
    }
}

private const val TWO_PANE_MIN_WIDTH_DP = 600
