package io.vc9.palmrelay

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Page { SELL, REVIEW, DISPLAY, CHECK, CAMERA, RESULT }

data class ScreenState(
    val page: Page = Page.SELL,
    val seller: String? = null,
    val busy: Boolean = false,
    val loading: Boolean = false,
    val board: Board? = null,
    val item: String = "Market print",
    val amount: String = "",
    val fiat: Fiat = Fiat.USD,
    val coin: Coin = Coin.SOL,
    val draft: Quote? = null,
    val ticket: Ticket? = null,
    val scanned: Ticket? = null,
    val notice: String? = null,
) {
    val total: BigDecimal? get() = amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.setScale(fiat.digits)
    val rate: Rate? get() = board?.get(fiat, coin)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Palm Relay", ORIGIN, "palm.png"),
            chain = "solana:mainnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _uiState = MutableStateFlow(ScreenState())
    val uiState: StateFlow<ScreenState> = _uiState.asStateFlow()
    private val current get() = uiState.value

    init {
        seekerConnect.authorization.onEach { auth ->
            _uiState.update { it.copy(seller = auth?.accounts?.firstOrNull()?.address) }
        }.launchIn(viewModelScope)
        viewModelScope.launch {
            try { seekerConnect.restore() } catch (_: SeekerConnectException) { notice("Reconnect your wallet.") }
        }
    }

    fun market() {
        if (current.loading) return
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val board = withContext(Dispatchers.IO) { loadMarket() }
                _uiState.update { it.copy(board = board, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(board = null, loading = false) }
            }
        }
    }

    fun page(to: Page) {
        if (!current.busy) _uiState.update { it.copy(page = to, notice = null) }
    }

    fun notice(text: String?) = _uiState.update { it.copy(notice = text) }
    fun item(label: String) {
        if (label.matches(Regex("[A-Za-z0-9][A-Za-z0-9 .&'+-]{0,23}"))) {
            _uiState.update { it.copy(item = label.trim()) }
        }
    }
    fun coin(value: Coin) = _uiState.update { it.copy(coin = value, notice = null) }
    fun fiat(value: Fiat) = _uiState.update {
        if (it.fiat == value) it else it.copy(fiat = value, amount = "", notice = null)
    }

    fun key(symbol: String) {
        val input = current.amount
        val next = when (symbol) {
            "back" -> input.dropLast(1)
            "clear" -> ""
            "." -> if (current.fiat.digits == 0 || '.' in input) return else input.ifEmpty { "0" } + "."
            else -> if (input == "0") symbol else input + symbol
        }
        if (next.substringBefore('.').length > 8 - current.fiat.digits ||
            next.substringAfter('.', "").length > current.fiat.digits) return
        _uiState.update { it.copy(amount = next, notice = null) }
    }

    fun review() {
        val s = current
        val rate = s.rate
        val now = Instant.now().epochSecond
        if (rate == null || !rate.fresh(now)) {
            notice("Refresh the price before signing.")
            market()
            return
        }
        val quote = try {
            Quote(s.item, s.fiat, s.total ?: return, s.coin, rate, now, s.seller ?: return, tokenId())
        } catch (_: IllegalArgumentException) {
            notice("Check the item and connect a signing wallet.")
            return
        }
        _uiState.update { it.copy(page = Page.REVIEW, draft = quote, notice = null) }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        wallet { seekerConnect.connect(host) }
    }

    fun forget() = viewModelScope.launch {
        wallet {
            seekerConnect.disconnect()
            _uiState.update { it.copy(seller = null, draft = null, ticket = null, page = Page.SELL) }
        }
    }

    fun sign(host: ComponentActivity) = host.lifecycleScope.launch {
        val quote = current.draft ?: return@launch
        if (quote.seller != current.seller || quote.expires <= Instant.now().epochSecond) {
            notice("Rebuild this quote with the current account and price.")
            return@launch
        }
        wallet {
            val payload = seekerConnect.signMessages(host, listOf(quote.seller),
                listOf(quote.body.toByteArray())).single()
            val ticket = quote.seal(payload)
            _uiState.update { it.copy(page = Page.DISPLAY, ticket = ticket, notice = null) }
        }
    }

    fun receive(text: String?) {
        val ticket = text?.let { runCatching { Ticket.read(it) }.getOrNull() }
        _uiState.update {
            if (ticket == null) it.copy(page = Page.CHECK, scanned = null,
                notice = "No valid Palm Relay quote. Check that the entire code is visible and unchanged.")
            else it.copy(page = Page.RESULT, scanned = ticket, board = null, notice = null)
        }
        if (ticket != null) market()
    }

    private suspend fun wallet(action: suspend () -> Unit) {
        if (current.busy) return
        _uiState.update { it.copy(busy = true, notice = null) }
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: SeekerConnectException) {
            notice("Wallet request stopped. Check your wallet, then try again.")
        } catch (_: Exception) {
            notice("Could not verify the wallet response. No new code was issued.")
        } finally {
            _uiState.update { it.copy(busy = false) }
        }
    }
}
