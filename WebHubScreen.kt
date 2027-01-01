package com.aideck.mobile.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aideck.mobile.data.WebAccount
import com.aideck.mobile.web.WebPoolManager

@Composable
fun WebHubScreen(
    accounts: List<WebAccount>,
    activeAccountId: String?,
    webPool: WebPoolManager,
    onSelectAccount: (String) -> Unit,
    onToggleDesktopMode: (WebAccount) -> Unit,
    onOpenAddAccount: () -> Unit
) {
    val activeAccount = accounts.firstOrNull { it.id == activeAccountId } ?: accounts.firstOrNull()
    var loadProgress by remember(activeAccount?.id) { mutableIntStateOf(100) }
    var currentUrl by remember(activeAccount?.id) { mutableStateOf(activeAccount?.url.orEmpty()) }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember(accounts) {
        listOf("All") + accounts.map { it.category }.distinct()
    }
    val visibleAccounts = remember(accounts, selectedCategory) {
        if (selectedCategory == "All") accounts else accounts.filter { it.category == selectedCategory }
    }

    BackHandler(enabled = activeAccount != null) {
        activeAccount?.let { webPool.goBack(it.id) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Account switcher bar
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (categories.size > 2) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    visibleAccounts.forEach { account ->
                        val selected = account.id == activeAccount?.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectAccount(account.id) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        account.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (account.proxy.isEnabled) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.VpnLock,
                                            contentDescription = "Proxy active",
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }

                    TextButton(onClick = onOpenAddAccount) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                // Compact WebView toolbar
                if (activeAccount != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { webPool.goBack(activeAccount.id) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { webPool.reload(activeAccount.id) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Reload",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Text(
                                text = currentUrl.ifBlank { activeAccount.url },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(if (webPool.isMultiProfileSupported()) "Isolated" else "Shared Profile")
                                    append(" · ")
                                    append(activeAccount.proxy.summary())
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = { onToggleDesktopMode(activeAccount) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (activeAccount.desktopMode)
                                    Icons.Default.DesktopWindows
                                else
                                    Icons.Default.PhoneAndroid,
                                contentDescription = "Toggle Desktop Mode",
                                tint = if (activeAccount.desktopMode)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { webPool.loadHome(activeAccount) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Public,
                                contentDescription = "Home URL",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }

        // WebView host container
        if (activeAccount == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Web AI accounts yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Add Muse, ChatGPT, Claude, Gemini, DeepSeek, or any custom URL with an isolated session container.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onOpenAddAccount) {
                            Text("Add Web Account")
                        }
                    }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    val wv = webPool.getOrCreateWebView(activeAccount) { url, progress ->
                        currentUrl = url
                        loadProgress = progress
                    }
                    if (container.childCount != 1 || container.getChildAt(0) !== wv) {
                        container.removeAllViews()
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        container.addView(wv)
                    }
                }
            )
        }
    }
}
