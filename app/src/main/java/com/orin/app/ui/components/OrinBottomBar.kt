package com.orin.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainerLow

sealed class OrinTab(val route: String, val label: String) {
    data object Home   : OrinTab("home",   "Home")
    data object Chat   : OrinTab("chat_launch", "Chat")
    data object Memory : OrinTab("memory", "Memory")
}

val orinTabs = listOf(OrinTab.Home, OrinTab.Chat, OrinTab.Memory)

@Composable
fun OrinBottomBar(
    currentRoute: String,
    onTabSelected: (OrinTab) -> Unit,
) {
    NavigationBar(
        containerColor = OrinPureBlack,
        tonalElevation = 0.dp,
    ) {
        orinTabs.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationBarItem(
                selected = selected,
                onClick  = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = when (tab) {
                            OrinTab.Home   -> Icons.Outlined.Home
                            OrinTab.Chat   -> Icons.Outlined.ChatBubbleOutline
                            OrinTab.Memory -> Icons.Outlined.Psychology
                        },
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(
                        text          = tab.label,
                        fontSize      = 11.sp,
                        fontWeight    = if (selected) FontWeight.Medium else FontWeight.Normal,
                        letterSpacing = 0.05.sp,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor   = OrinPrimary,
                    selectedTextColor   = OrinPrimary,
                    unselectedIconColor = OrinOnSurfaceVariant,
                    unselectedTextColor = OrinOnSurfaceVariant,
                    indicatorColor      = OrinSurfaceContainerLow,
                ),
            )
        }
    }
}
