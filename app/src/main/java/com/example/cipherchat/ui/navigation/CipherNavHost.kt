package com.example.cipherchat.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.cipherchat.data.model.User
import com.example.cipherchat.ui.screens.*
import com.example.cipherchat.ui.viewmodel.*
import com.google.gson.Gson
import kotlinx.coroutines.launch

@Composable
fun CipherNavHost(
    navController: NavHostController = rememberNavController(),
    authViewModel: AuthViewModel = viewModel(),
    homeViewModel: HomeViewModel = viewModel(),
    chatDetailViewModel: ChatDetailViewModel = viewModel(),
    callsViewModel: CallsViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel(),
    callOverlayViewModel: CallOverlayViewModel = viewModel(),
    premiumViewModel: PremiumViewModel = viewModel()
) {
    val authSuccess by authViewModel.authSuccess.collectAsState()
    val gson = remember { Gson() }

    val startDestination = if (authSuccess) "main_pager" else "auth"

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable("auth") {
                AuthScreen(
                    viewModel = authViewModel,
                    onAuthSuccess = {
                        navController.navigate("main_pager") {
                            popUpTo("auth") { inclusive = true }
                        }
                    }
                )
            }

            composable("main_pager") {
                MainTabPagerScreen(
                    navController = navController,
                    homeViewModel = homeViewModel,
                    callsViewModel = callsViewModel,
                    settingsViewModel = settingsViewModel,
                    callOverlayViewModel = callOverlayViewModel,
                    authViewModel = authViewModel,
                    gson = gson
                )
            }

            // Legacy route aliases pointing to main_pager
            composable("home") { navController.navigate("main_pager") { popUpTo("main_pager") { inclusive = true } } }
            composable("friends") { navController.navigate("main_pager") { popUpTo("main_pager") { inclusive = true } } }
            composable("calls") { navController.navigate("main_pager") { popUpTo("main_pager") { inclusive = true } } }
            composable("settings") { navController.navigate("main_pager") { popUpTo("main_pager") { inclusive = true } } }

            composable(
                route = "chat_detail/{chatId}/{recipientJson}/{isGroup}",
                arguments = listOf(
                    navArgument("chatId") { type = NavType.StringType },
                    navArgument("recipientJson") { type = NavType.StringType },
                    navArgument("isGroup") { type = NavType.BoolType }
                )
            ) { backStackEntry ->
                val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
                val recipientJson = Uri.decode(backStackEntry.arguments?.getString("recipientJson") ?: "")
                val isGroup = backStackEntry.arguments?.getBoolean("isGroup") ?: false

                val recipientUser = try {
                    gson.fromJson(recipientJson, User::class.java)
                } catch (e: Exception) {
                    null
                }

                LaunchedEffect(chatId) {
                    chatDetailViewModel.initChat(chatId, recipientUser, isGroup)
                }

                ChatDetailScreen(
                    viewModel = chatDetailViewModel,
                    callViewModel = callOverlayViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("premium") {
                PremiumScreen(
                    viewModel = premiumViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // WebRTC Call Overlay floating over top layer
        CallOverlay(viewModel = callOverlayViewModel)
    }
}

@Composable
fun MainTabPagerScreen(
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    callsViewModel: CallsViewModel,
    settingsViewModel: SettingsViewModel,
    callOverlayViewModel: CallOverlayViewModel,
    authViewModel: AuthViewModel,
    gson: Gson
) {
    val pagerState = rememberPagerState(initialPage = 0) { 4 }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        homeViewModel.refreshDataForCurrentUser()
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        when (page) {
            0 -> ChatListScreen(
                homeViewModel = homeViewModel,
                onChatClick = { chat ->
                    val friend = chat.getFriendUser(homeViewModel.currentUser.value?.id ?: "")
                    val friendJson = Uri.encode(gson.toJson(friend ?: User()))
                    navController.navigate("chat_detail/${chat.id}/$friendJson/${chat.isGroupChat}")
                },
                onNavigateDestination = { dest ->
                    val target = when (dest) {
                        BottomNavDestination.CHATS -> 0
                        BottomNavDestination.FRIENDS -> 1
                        BottomNavDestination.CALLS -> 2
                        BottomNavDestination.SETTINGS -> 3
                    }
                    coroutineScope.launch {
                        pagerState.scrollToPage(target)
                    }
                }
            )
            1 -> FriendsScreen(
                homeViewModel = homeViewModel,
                callOverlayViewModel = callOverlayViewModel,
                onOpenChat = { chat, targetFriend ->
                    val friend = chat.getFriendUser(homeViewModel.currentUser.value?.id ?: "") ?: targetFriend
                    val friendJson = Uri.encode(gson.toJson(friend))
                    navController.navigate("chat_detail/${chat.id}/$friendJson/${chat.isGroupChat}")
                },
                onNavigateDestination = { dest ->
                    val target = when (dest) {
                        BottomNavDestination.CHATS -> 0
                        BottomNavDestination.FRIENDS -> 1
                        BottomNavDestination.CALLS -> 2
                        BottomNavDestination.SETTINGS -> 3
                    }
                    coroutineScope.launch {
                        pagerState.scrollToPage(target)
                    }
                }
            )
            2 -> CallsScreen(
                viewModel = callsViewModel,
                callOverlayViewModel = callOverlayViewModel,
                onNavigateDestination = { dest ->
                    val target = when (dest) {
                        BottomNavDestination.CHATS -> 0
                        BottomNavDestination.FRIENDS -> 1
                        BottomNavDestination.CALLS -> 2
                        BottomNavDestination.SETTINGS -> 3
                    }
                    coroutineScope.launch {
                        pagerState.scrollToPage(target)
                    }
                }
            )
            3 -> ProfileSettingsScreen(
                viewModel = settingsViewModel,
                onNavigatePremium = { navController.navigate("premium") },
                onLoggedOut = {
                    authViewModel.resetAuthState()
                    navController.navigate("auth") {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateDestination = { dest ->
                    val target = when (dest) {
                        BottomNavDestination.CHATS -> 0
                        BottomNavDestination.FRIENDS -> 1
                        BottomNavDestination.CALLS -> 2
                        BottomNavDestination.SETTINGS -> 3
                    }
                    coroutineScope.launch {
                        pagerState.scrollToPage(target)
                    }
                }
            )
        }
    }
}
