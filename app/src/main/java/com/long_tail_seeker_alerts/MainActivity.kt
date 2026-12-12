package com.long_tail_seeker_alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.long_tail_seeker_alerts.ui.theme.LongTailSeekerAlertsTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class PriceAlert(val coinId: String, val symbol: String, val thresholdPct: Double)

object AlertStore {
    private const val PREFS = "tailalert"
    private const val KEY = "alerts"

    fun load(context: Context): List<PriceAlert> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")!!
        val arr = JSONArray(raw)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            PriceAlert(o.getString("coinId"), o.getString("symbol"), o.getDouble("thresholdPct"))
        }
    }

    fun save(context: Context, alerts: List<PriceAlert>) {
        val arr = JSONArray()
        alerts.forEach {
            arr.put(JSONObject().put("coinId", it.coinId).put("symbol", it.symbol)
                .put("thresholdPct", it.thresholdPct))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, arr.toString()).apply()
    }
}

fun notifyAlert(context: Context, title: String, body: String) {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel("price_alerts", "Price alerts", NotificationManager.IMPORTANCE_DEFAULT)
    )
    val notification = NotificationCompat.Builder(context, "price_alerts")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .build()
    if (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            LongTailSeekerAlertsTheme {
                val viewModel: MainViewModel = viewModel()
                val walletState by viewModel.uiState.collectAsStateWithLifecycle()
                TailAlertApp(
                    walletState = walletState,
                    onConnect = { viewModel.connect(this) },
                    onSignMessage = {
                        viewModel.signMessage(this, "TailAlert: I own this wallet")
                    },
                    onDisconnect = { viewModel.disconnect() },
                )
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TailAlertApp(
    walletState: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var snapshot by remember { mutableStateOf<CoinSnapshot?>(null) }
    var status by remember { mutableStateOf("Loading bundled CoinGecko snapshot…") }
    var alerts by remember { mutableStateOf(AlertStore.load(context)) }

    LaunchedEffect(Unit) {
        snapshot = withContext(Dispatchers.IO) { CoinData.loadBundled(context) }
        status = "Snapshot ${snapshot!!.fetchedAt.take(10)} · tap Refresh for live prices"
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("TailAlert — Solana long-tail movers") }) },
        bottomBar = {
            NavigationBar {
                listOf("Movers", "Alerts", "Wallet").forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(listOf("📈", "🔔", "👛")[i]) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize().padding(horizontal = 16.dp)) {
            when (tab) {
                0 -> MoversTab(
                    snapshot = snapshot,
                    status = status,
                    onRefresh = {
                        val current = snapshot ?: return@MoversTab
                        status = "Refreshing from CoinGecko…"
                        scope.launch {
                            try {
                                snapshot = withContext(Dispatchers.IO) {
                                    CoinData.refreshLive(current)
                                }
                                status = "Live CoinGecko prices · ${snapshot!!.fetchedAt.take(16).replace('T', ' ')} UTC"
                            } catch (e: Exception) {
                                status = "Live refresh failed (${e.message}); showing snapshot ${current.fetchedAt.take(10)}"
                            }
                        }
                    },
                    onAddAlert = { alert ->
                        alerts = (alerts.filterNot { it.coinId == alert.coinId } + alert)
                        AlertStore.save(context, alerts)
                        status = "Alert set: ${alert.symbol} moves ±${alert.thresholdPct.toInt()}% in 24h"
                    },
                )
                1 -> AlertsTab(
                    alerts = alerts,
                    snapshot = snapshot,
                    onDelete = { alert ->
                        alerts = alerts - alert
                        AlertStore.save(context, alerts)
                    },
                    onCheckNow = {
                        val coins = snapshot?.coins.orEmpty().associateBy { it.id }
                        var fired = 0
                        alerts.forEach { alert ->
                            val coin = coins[alert.coinId] ?: return@forEach
                            if (abs(coin.change24h) >= alert.thresholdPct) {
                                fired++
                                notifyAlert(
                                    context,
                                    "${coin.symbol} moved ${"%+.1f".format(coin.change24h)}% in 24h",
                                    "${coin.name} is at \$${formatPrice(coin.price)} " +
                                        "(alert threshold ±${alert.thresholdPct.toInt()}%). Data: CoinGecko.",
                                )
                            }
                        }
                        if (fired == 0) {
                            notifyAlert(
                                context, "TailAlert check complete",
                                "No alert thresholds crossed right now. Data: CoinGecko.",
                            )
                        }
                    },
                )
                else -> WalletTab(walletState, onConnect, onSignMessage, onDisconnect)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Data: CoinGecko · long-tail Solana ecosystem coins, market cap \$1M–\$750M",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
fun MoversTab(
    snapshot: CoinSnapshot?,
    status: String,
    onRefresh: () -> Unit,
    onAddAlert: (PriceAlert) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Coin?>(null) }
    val coins = snapshot?.coins.orEmpty()
        .filter { query.isBlank() || it.symbol.contains(query, true) || it.name.contains(query, true) }
        .sortedByDescending { abs(it.change24h) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onRefresh) { Text("Refresh") }
    }
    OutlinedTextField(
        value = query, onValueChange = { query = it },
        label = { Text("Search 80 long-tail coins") },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        singleLine = true,
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(coins) { coin ->
            Card(Modifier.fillMaxWidth().clickable { picked = coin }) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${coin.symbol} · ${coin.name}",
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                        )
                        Text("\$${formatPrice(coin.price)}", fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth()) {
                        ChangeText("24h", coin.change24h)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        ChangeText("7d", coin.change7d)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "mcap \$${coin.marketCap / 1_000_000}M · vol \$${coin.volume24h / 1_000_000}M",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "Tap to set a price alert",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    picked?.let { coin ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Alert me when ${coin.symbol} moves…") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3.0, 5.0, 10.0, 20.0).forEach { pct ->
                        OutlinedButton(
                            onClick = {
                                onAddAlert(PriceAlert(coin.id, coin.symbol, pct))
                                picked = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("±${pct.toInt()}% in 24h") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ChangeText(label: String, pct: Double) {
    Text(
        "$label ${"%+.1f".format(pct)}%",
        color = if (pct >= 0) Color(0xFF1B8A3C) else Color(0xFFC62828),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun AlertsTab(
    alerts: List<PriceAlert>,
    snapshot: CoinSnapshot?,
    onDelete: (PriceAlert) -> Unit,
    onCheckNow: () -> Unit,
) {
    Text("Your price alerts", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    if (alerts.isEmpty()) {
        Text("No alerts yet. Open Movers and tap a coin to set one.")
    }
    val coins = snapshot?.coins.orEmpty().associateBy { it.id }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(alerts) { alert ->
            val coin = coins[alert.coinId]
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(12.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${alert.symbol} ±${alert.thresholdPct.toInt()}% / 24h",
                            fontWeight = FontWeight.Bold,
                        )
                        if (coin != null) {
                            Text(
                                "Now \$${formatPrice(coin.price)} · 24h ${"%+.1f".format(coin.change24h)}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    TextButton(onClick = { onDelete(alert) }) { Text("Delete") }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = onCheckNow, modifier = Modifier.fillMaxWidth()) {
        Text("Check alerts now (sends a notification)")
    }
    Text(
        "Alerts are evaluated on-device against CoinGecko data — no account, no server, no API key in the app.",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
fun WalletTab(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Your Solana wallet",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            "Connect with Seeker Connect (Mobile Wallet Adapter, devnet). " +
                "TailAlert never asks for your seed phrase and never moves funds.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (state.address == null) {
            SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
        } else {
            Text(
                "Connected: ${state.address.take(4)}…${state.address.takeLast(4)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = onSignMessage, enabled = !state.isLoading) {
                Text("Sign message to prove ownership")
            }
            OutlinedButton(onClick = onDisconnect, enabled = !state.isLoading) {
                Text("Disconnect")
            }
        }
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

fun formatPrice(price: Double): String = when {
    price >= 100 -> "%,.2f".format(price)
    price >= 1 -> "%.4f".format(price)
    price >= 0.01 -> "%.5f".format(price)
    else -> "%.8f".format(price).trimEnd('0').trimEnd('.')
}
