import os
import csv
import json
import time
import shutil
import subprocess
import threading
from datetime import datetime, timezone, timedelta
from pathlib import Path

import requests

try:
    import ccxt
except ImportError:
    ccxt = None

try:
    from plyer import notification as plyer_notification
except ImportError:
    plyer_notification = None

try:
    from jnius import autoclass as jnius_autoclass
except ImportError:
    jnius_autoclass = None

from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.metrics import dp
from kivy.graphics import Color, Line, RoundedRectangle, Ellipse
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.textinput import TextInput
from kivy.uix.scrollview import ScrollView
from kivy.uix.widget import Widget
from kivy.uix.screenmanager import ScreenManager, Screen


# =================================
# STREAMLINED OCEAN-SLATE THEME TOKENS
# =================================

THEME = {
    "bg_app": (0.055, 0.086, 0.149, 1),          # #0e1626 deep inviting ocean-navy
    "bg_card": (0.094, 0.137, 0.220, 1),         # #182338 warm lifted slate card
    "bg_card_alt": (0.129, 0.188, 0.294, 1),     # #21304b soft secondary surface
    "bg_dock": (0.075, 0.114, 0.188, 1),         # #131d30 rounded nav dock
    "bg_input": (0.067, 0.106, 0.176, 1),        # #111b2d clean recessed input
    "border_subtle": (0.212, 0.302, 0.447, 0.55),# soft steel-blue hairline
    "purple_primary": (0.357, 0.486, 0.980, 1),  # #5b7cfa inviting periwinkle-indigo
    "purple_dark": (0.263, 0.380, 0.933, 1),     # #4361ee rich sapphire indigo
    "purple_soft": (0.357, 0.486, 0.980, 0.20),  # soft indigo tint
    "green": (0.071, 0.725, 0.506, 1),           # #12b981 fresh mint emerald
    "red": (0.941, 0.322, 0.408, 1),             # #f05268 soft coral rose
    "amber": (0.961, 0.651, 0.137, 1),           # #f5a623 warm honey gold
    "cyan": (0.173, 0.784, 0.847, 1),            # #2cc8d8 bright seafoam teal
    "text_primary": (0.961, 0.973, 0.988, 1),    # #f5f8fc soft snow white
    "text_secondary": (0.592, 0.671, 0.776, 1),  # #97abc6 calm slate blue-gray
}


def style_button(btn, fill_color=None, border_color=None, text_color=None, radius=dp(10)):
    fill = fill_color or THEME["purple_primary"]
    border = border_color or fill
    fg = text_color or THEME["text_primary"]

    btn.background_normal = ""
    btn.background_down = ""
    btn.background_color = (0, 0, 0, 0)
    btn.color = fg

    def _redraw(inst, *args):
        inst.canvas.before.clear()
        with inst.canvas.before:
            Color(*fill)
            RoundedRectangle(pos=inst.pos, size=inst.size, radius=[radius])
            Color(*border)
            Line(
                rounded_rectangle=(inst.x, inst.y, inst.width, inst.height, radius),
                width=dp(1.1)
            )

    btn.bind(pos=_redraw, size=_redraw)
    _redraw(btn)
    return btn


def style_input(inp, radius=dp(8)):
    inp.background_normal = ""
    inp.background_active = ""
    inp.background_color = (0, 0, 0, 0)
    inp.foreground_color = THEME["text_primary"]
    inp.hint_text_color = THEME["text_secondary"]
    inp.cursor_color = THEME["purple_primary"]

    def _redraw(inst, *args):
        inst.canvas.before.clear()
        with inst.canvas.before:
            Color(*THEME["bg_input"])
            RoundedRectangle(pos=inst.pos, size=inst.size, radius=[radius])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(inst.x, inst.y, inst.width, inst.height, radius),
                width=dp(1)
            )

    inp.bind(pos=_redraw, size=_redraw)
    _redraw(inp)
    return inp


# =================================
# CONFIGURATION
# =================================

STARTING_BALANCE = 10000.00
REFRESH_SECONDS = 30
CHARTS_REFRESH_SECONDS = 90
INVESTMENTS_REFRESH_SECONDS = 300  # 5-minute automatic chart/price refresh
VALID_CANDLE_INTERVALS = (1, 5, 15, 30, 60, 240, 1440)
VALID_THINKING_LEVELS = ("LOW", "MEDIUM", "HIGH")
SORT_MODES = ("DEFAULT", "VALUE $", "UNITS", "1M %")
QUICK_PRESETS = ("AAPL", "NVDA", "MSFT", "TSLA", "SOL")

STABLECOIN_SYMBOLS = {
    "usdt", "usdc", "dai", "fdusd", "tusd", "usdd", "pyusd",
    "usde", "usds", "busd", "frax", "rlusd", "usdp", "gusd",
    "crvusd", "eurc", "eurs", "usdy", "usd0", "usdtb"
}

KNOWN_CRYPTO_SYMBOLS = {
    "BTC", "ETH", "SOL", "XRP", "BNB", "ADA", "DOGE", "AVAX",
    "LINK", "DOT", "LTC", "TRX", "SUI", "SHIB", "TON", "BCH",
    "UNI", "NEAR", "XLM", "HBAR", "PEPE", "AAVE", "FIL", "APT",
    "ARB", "OP", "ATOM", "ALGO", "VET", "RENDER", "INJ", "TIA",
    "FET", "GRT", "IMX", "SEI", "WIF", "BONK", "JUP", "MKR"
}

# Separate Stocks & Crypto catalogs for the Explore page
EXPLORE_STOCK_CATEGORIES = ("ALL", "TECH & AI", "FINANCE & BLUE CHIP", "CONSUMER & ENERGY", "ETFS")
EXPLORE_CRYPTO_CATEGORIES = ("ALL", "LAYER 1", "DEFI & INFRA", "AI & DATA", "MEME & HIGH BETA")

EXPLORE_STOCKS_CATALOG = [
    {"symbol": "AAPL", "name": "Apple Inc.", "category": "TECH & AI", "note": "Consumer Tech & Ecosystem"},
    {"symbol": "NVDA", "name": "NVIDIA Corp.", "category": "TECH & AI", "note": "AI Compute & GPUs"},
    {"symbol": "MSFT", "name": "Microsoft Corp.", "category": "TECH & AI", "note": "Enterprise Cloud & AI"},
    {"symbol": "GOOGL", "name": "Alphabet Inc.", "category": "TECH & AI", "note": "Search, Cloud & Gemini AI"},
    {"symbol": "AMZN", "name": "Amazon.com Inc.", "category": "TECH & AI", "note": "E-Commerce & AWS"},
    {"symbol": "META", "name": "Meta Platforms", "category": "TECH & AI", "note": "Social & Open AI Models"},
    {"symbol": "TSLA", "name": "Tesla Inc.", "category": "TECH & AI", "note": "EVs, Autonomy & Energy"},
    {"symbol": "AMD", "name": "Adv. Micro Devices", "category": "TECH & AI", "note": "Data Center CPUs/GPUs"},
    {"symbol": "PLTR", "name": "Palantir Tech", "category": "TECH & AI", "note": "Enterprise AI Software"},
    {"symbol": "JPM", "name": "JPMorgan Chase", "category": "FINANCE & BLUE CHIP", "note": "Global Banking Leader"},
    {"symbol": "V", "name": "Visa Inc.", "category": "FINANCE & BLUE CHIP", "note": "Global Payment Network"},
    {"symbol": "UNH", "name": "UnitedHealth Group", "category": "FINANCE & BLUE CHIP", "note": "Healthcare & Insurance"},
    {"symbol": "BRK-B", "name": "Berkshire Hathaway", "category": "FINANCE & BLUE CHIP", "note": "Diversified Conglomerate"},
    {"symbol": "XOM", "name": "Exxon Mobil", "category": "CONSUMER & ENERGY", "note": "Integrated Oil & Gas"},
    {"symbol": "COST", "name": "Costco Wholesale", "category": "CONSUMER & ENERGY", "note": "Membership Retail"},
    {"symbol": "WMT", "name": "Walmart Inc.", "category": "CONSUMER & ENERGY", "note": "Omnichannel Retail"},
    {"symbol": "SPY", "name": "SPDR S&P 500 ETF", "category": "ETFS", "note": "US Large-Cap Benchmark"},
    {"symbol": "QQQ", "name": "Invesco QQQ Trust", "category": "ETFS", "note": "Nasdaq-100 Tech ETF"},
    {"symbol": "IWM", "name": "iShares Russell 2000", "category": "ETFS", "note": "US Small-Cap ETF"},
    {"symbol": "GLD", "name": "SPDR Gold Shares", "category": "ETFS", "note": "Physical Gold ETF"},
]

EXPLORE_CRYPTO_CATALOG = [
    {"symbol": "BTC", "name": "Bitcoin", "category": "LAYER 1", "note": "Digital Gold & Store of Value"},
    {"symbol": "ETH", "name": "Ethereum", "category": "LAYER 1", "note": "Smart Contract L1 Leader"},
    {"symbol": "SOL", "name": "Solana", "category": "LAYER 1", "note": "High-Throughput Monolithic L1"},
    {"symbol": "AVAX", "name": "Avalanche", "category": "LAYER 1", "note": "Subnets & Fast Finality L1"},
    {"symbol": "SUI", "name": "Sui Network", "category": "LAYER 1", "note": "Object-Centric Move L1"},
    {"symbol": "ADA", "name": "Cardano", "category": "LAYER 1", "note": "Peer-Reviewed PoS L1"},
    {"symbol": "XRP", "name": "Ripple XRP", "category": "LAYER 1", "note": "Cross-Border Settlement"},
    {"symbol": "LINK", "name": "Chainlink", "category": "DEFI & INFRA", "note": "Decentralized Oracles & CCIP"},
    {"symbol": "AAVE", "name": "Aave Protocol", "category": "DEFI & INFRA", "note": "DeFi Liquidity & Lending"},
    {"symbol": "UNI", "name": "Uniswap", "category": "DEFI & INFRA", "note": "Leading Decentralized Exchange"},
    {"symbol": "ARB", "name": "Arbitrum", "category": "DEFI & INFRA", "note": "Ethereum Optimistic L2"},
    {"symbol": "OP", "name": "Optimism", "category": "DEFI & INFRA", "note": "Superchain Ethereum L2"},
    {"symbol": "RENDER", "name": "Render Network", "category": "AI & DATA", "note": "Decentralized GPU Compute"},
    {"symbol": "NEAR", "name": "NEAR Protocol", "category": "AI & DATA", "note": "Sharded L1 & User-Owned AI"},
    {"symbol": "FET", "name": "Artificial Superintel", "category": "AI & DATA", "note": "Autonomous AI Agents"},
    {"symbol": "GRT", "name": "The Graph", "category": "AI & DATA", "note": "Blockchain Indexing Protocol"},
    {"symbol": "DOGE", "name": "Dogecoin", "category": "MEME & HIGH BETA", "note": "Original PoW Meme Coin"},
    {"symbol": "SHIB", "name": "Shiba Inu", "category": "MEME & HIGH BETA", "note": "Ethereum Meme Ecosystem"},
    {"symbol": "PEPE", "name": "Pepe", "category": "MEME & HIGH BETA", "note": "High-Beta Ethereum Meme"},
    {"symbol": "WIF", "name": "dogwifhat", "category": "MEME & HIGH BETA", "note": "Solana High-Beta Meme"},
]

KRAKEN_PAIR_OVERRIDES = {
    "BTC": ["XBTUSD", "BTCUSD"],
    "DOGE": ["XDGUSD", "DOGEUSD"]
}

CCXT_SYMBOL_OVERRIDES = {
    "BTC": ["BTC/USD", "XBT/USD"],
    "DOGE": ["DOGE/USD", "XDG/USD"]
}

COINGECKO_ID_CACHE = {
    "BTC": "bitcoin",
    "ETH": "ethereum",
    "SOL": "solana",
    "XRP": "ripple",
    "BNB": "binancecoin",
    "ADA": "cardano",
    "DOGE": "dogecoin",
    "AVAX": "avalanche-2",
    "LINK": "chainlink",
    "DOT": "polkadot",
    "LTC": "litecoin",
    "TRX": "tron",
    "SUI": "sui",
    "SHIB": "shiba-inu",
    "TON": "the-open-network",
    "BCH": "bitcoin-cash",
    "UNI": "uniswap",
    "NEAR": "near",
    "XLM": "stellar",
    "HBAR": "hedera-hashgraph",
    "PEPE": "pepe",
    "AAVE": "aave",
    "ARB": "arbitrum",
    "OP": "optimism",
    "RENDER": "render-token",
    "FET": "fetch-ai",
    "GRT": "the-graph",
    "WIF": "dogwifcoin"
}

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(BASE_DIR, "cryptonode_data.json")
SECRETS_FILE = os.path.join(BASE_DIR, "secrets.json")
STATUS_BRIDGE_FILE = os.path.join(BASE_DIR, "cryptonode_status.json")
KILL_SWITCH_FILE = os.path.join(BASE_DIR, "KILL_SWITCH")
BACKUP_DIR = os.path.join(BASE_DIR, "backups")

CASH = STARTING_BALANCE

tracked_coins = ["BTC", "ETH"]

portfolio = {
    "BTC": 0.0,
    "ETH": 0.0
}

entry_prices = {}
coin_stop_losses = {}
coin_trailing_stops = {}   # per-symbol custom trailing stop % override
trailing_stops = {}        # active trailing stops: {sym: {"trail_pct", "hwm", "trigger_price", ...}}
trades = []
equity_history = []


def default_ai_decision():
    return {
        "action": "WAIT",
        "confidence": 0.0,
        "risk_pct": 2.5,
        "reward_pct": 3.5,
        "reward_to_risk": 1.4,
        "suggested_usd": 0.0,
        "plan": "Tap ASK GEMINI for a deep risk/reward trade plan.",
        "risk": "Not analyzed yet.",
        "reason": "Waiting for first Gemini analysis.",
        "time": "Never"
    }


ai_decisions = {
    "BTC": default_ai_decision(),
    "ETH": default_ai_decision()
}

DEFAULT_SETTINGS = {
    "candle_interval": 15,
    "ai_interval_minutes": 15,
    "min_confidence": 0.62,
    "min_rr_ratio": 1.35,
    "risk_per_trade_pct": 2.00,
    "stop_loss_pct": 2.50,
    "trailing_stop_enabled": True,
    "trailing_stop_pct": 2.00,
    "auto_sell_enabled": True,
    "auto_sell_target_pct": 4.00,
    "gemini_model": "gemini-3.8-flash",
    "thinking_level": "HIGH",
    "fee_percent": 0.26,
    "max_buy_trade": 100.00,
    "max_sell_trade": 100.00,
    "daily_loss_limit": 75.00,
    "live_trading": False,
    "alpaca_paper": True,
    "use_alpaca_cli": True,
    "push_alerts": True
}
SETTINGS = DEFAULT_SETTINGS.copy()

DAILY_STATE = {
    "date": datetime.now().strftime("%Y-%m-%d"),
    "start_equity": STARTING_BALANCE
}


# =================================
# FORMATTING & MARKET HOURS HELPERS
# =================================

def format_compact_usd(value):
    val = float(value or 0.0)
    if val >= 1e12:
        return f"${val / 1e12:.2f}T"
    if val >= 1e9:
        return f"${val / 1e9:.1f}B"
    if val >= 1e6:
        return f"${val / 1e6:.1f}M"
    return f"${val:,.0f}"


def format_price(value):
    val = float(value or 0.0)
    if val >= 100:
        return f"${val:,.2f}"
    if val >= 1:
        return f"${val:,.3f}"
    if val >= 0.01:
        return f"${val:,.5f}"
    return f"${val:,.7f}"


def format_units(value):
    val = float(value or 0.0)
    if abs(val - round(val)) < 1e-9:
        return f"{int(round(val))}"
    return f"{val:.6f}".rstrip("0").rstrip(".")


def clean_symbol(text):
    cleaned = "".join(ch for ch in str(text).upper().strip() if ch.isalnum() or ch in ("-", ".", "/"))
    return cleaned[:14]


def parse_bool_setting(raw_value):
    if isinstance(raw_value, bool):
        return raw_value
    return str(raw_value).strip().lower() in ("1", "true", "yes", "on", "live", "paper")


def is_likely_stock_symbol(symbol):
    sym = clean_symbol(symbol)
    if not sym:
        return False
    if "/" in sym:
        return False
    if sym in KNOWN_CRYPTO_SYMBOLS or sym in COINGECKO_ID_CACHE:
        return False
    if "-" in sym or "." in sym:
        return True
    return sym.isalpha() and 1 <= len(sym) <= 5


def is_us_market_open_now(now_utc=None):
    dt_utc = now_utc or datetime.now(timezone.utc)
    year = dt_utc.year
    mar1 = datetime(year, 3, 1, tzinfo=timezone.utc)
    dst_start = mar1 + timedelta(days=(6 - mar1.weekday()) % 7 + 7, hours=7)
    nov1 = datetime(year, 11, 1, tzinfo=timezone.utc)
    dst_end = nov1 + timedelta(days=(6 - nov1.weekday()) % 7, hours=6)
    offset = timedelta(hours=-4) if dst_start <= dt_utc < dst_end else timedelta(hours=-5)
    et = dt_utc + offset
    if et.weekday() >= 5:
        return False
    mins = et.hour * 60 + et.minute
    return (9 * 60 + 30) <= mins < (16 * 60)


def get_coin_stop_loss_pct(symbol):
    sym = clean_symbol(symbol)
    override = coin_stop_losses.get(sym)
    if override is not None and float(override) > 0:
        return float(override), True
    return float(SETTINGS.get("stop_loss_pct", 2.5)), False


def get_coin_trailing_stop_pct(symbol):
    sym = clean_symbol(symbol)
    override = coin_trailing_stops.get(sym)
    if override is not None and float(override) > 0:
        return float(override), True
    return float(SETTINGS.get("trailing_stop_pct", 2.0)), False


# =================================
# TRAILING STOP STATE & BROKER SYNC
# =================================

def register_trailing_stop(symbol, reference_price, trail_pct=None, qty=None, broker_order_id="", source="MARKET_BUY"):
    sym = clean_symbol(symbol)
    ref_px = float(reference_price or 0.0)
    if not sym or ref_px <= 0:
        return None

    if trail_pct is None:
        t_pct, _ = get_coin_trailing_stop_pct(sym)
    else:
        t_pct = float(trail_pct)

    if t_pct <= 0:
        return None

    pos_qty = float(qty) if qty is not None else float(portfolio.get(sym, 0.0))
    if pos_qty <= 0:
        return None

    prev = trailing_stops.get(sym)
    if prev and float(prev.get("hwm", 0.0)) > ref_px and abs(float(prev.get("trail_pct", t_pct)) - t_pct) < 1e-6:
        hwm = float(prev["hwm"])
    else:
        hwm = ref_px

    trigger_px = hwm * (1.0 - (t_pct / 100.0))
    state = {
        "symbol": sym,
        "trail_pct": round(t_pct, 3),
        "hwm": round(hwm, 8),
        "trigger_price": round(trigger_px, 8),
        "qty": round(pos_qty, 8),
        "broker_order_id": str(broker_order_id or (prev.get("broker_order_id", "") if prev else "")),
        "source": source,
        "armed_at": datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    }
    trailing_stops[sym] = state
    return state


def update_trailing_stop_hwm(symbol, current_price):
    sym = clean_symbol(symbol)
    state = trailing_stops.get(sym)
    cur_px = float(current_price or 0.0)
    if not state or cur_px <= 0:
        return None

    trail_pct = float(state.get("trail_pct", 0.0))
    if trail_pct <= 0:
        return None

    hwm = float(state.get("hwm", 0.0))
    if cur_px > hwm:
        hwm = cur_px
        state["hwm"] = round(hwm, 8)
        state["trigger_price"] = round(hwm * (1.0 - (trail_pct / 100.0)), 8)
    elif float(state.get("trigger_price", 0.0)) <= 0 and hwm > 0:
        state["trigger_price"] = round(hwm * (1.0 - (trail_pct / 100.0)), 8)

    state["qty"] = round(float(portfolio.get(sym, state.get("qty", 0.0))), 8)
    return state


def clear_trailing_stop(symbol, cancel_broker=True):
    sym = clean_symbol(symbol)
    state = trailing_stops.pop(sym, None)
    if not state or not cancel_broker:
        return
    order_id = str(state.get("broker_order_id") or "").strip()
    if not order_id or not parse_bool_setting(SETTINGS.get("live_trading", False)):
        return
    try:
        if is_likely_stock_symbol(sym):
            cancel_alpaca_order(order_id)
        else:
            ex = build_live_kraken_exchange()
            ccxt_sym = resolve_ccxt_symbol(ex, sym)
            ex.cancel_order(order_id, ccxt_sym)
    except Exception:
        pass


# =================================
# ANDROID ALERTS & TERMUX BRIDGE
# =================================

def send_alert_notification(title, message):
    if not parse_bool_setting(SETTINGS.get("push_alerts", True)):
        return False
    clean_title = str(title)[:64]
    clean_msg = str(message)[:200]
    try:
        if plyer_notification is not None:
            plyer_notification.notify(
                title=clean_title,
                message=clean_msg,
                app_name="CryptoNode Pro",
                timeout=5
            )
            return True
    except Exception:
        pass

    if jnius_autoclass is not None:
        try:
            PythonActivity = jnius_autoclass("org.kivy.android.PythonActivity")
            Context = jnius_autoclass("android.content.Context")
            NotificationBuilder = jnius_autoclass("android.app.Notification$Builder")
            act = PythonActivity.mActivity
            if act is not None:
                mgr = act.getSystemService(Context.NOTIFICATION_SERVICE)
                builder = NotificationBuilder(act)
                builder.setContentTitle(clean_title)
                builder.setContentText(clean_msg)
                builder.setSmallIcon(act.getApplicationInfo().icon)
                mgr.notify(int(time.time()) % 100000, builder.build())
                return True
        except Exception:
            pass
    return False


def write_status_bridge(prices=None, sim_running=False, last_msg=""):
    holdings_val = 0.0
    positions_map = {}
    for sym, qty in portfolio.items():
        px = float((prices or {}).get(sym, {}).get("price", 0.0) or 0.0)
        val = qty * px
        holdings_val += val
        if qty > 0:
            sl_pct, is_custom = get_coin_stop_loss_pct(sym)
            positions_map[sym] = {
                "units": round(qty, 8),
                "price": px,
                "value_usd": round(val, 2),
                "stop_loss_pct": sl_pct,
                "custom_stop_loss": is_custom,
                "trailing_stop": trailing_stops.get(sym)
            }

    payload = {
        "updated_at": datetime.now().isoformat(),
        "mode": "LIVE" if parse_bool_setting(SETTINGS.get("live_trading")) else "PAPER",
        "auto_trade": bool(sim_running),
        "auto_sell_enabled": parse_bool_setting(SETTINGS.get("auto_sell_enabled", True)),
        "trailing_stop_enabled": parse_bool_setting(SETTINGS.get("trailing_stop_enabled", True)),
        "trailing_stop_pct": float(SETTINGS.get("trailing_stop_pct", 2.0)),
        "stop_loss_pct": float(SETTINGS.get("stop_loss_pct", 2.5)),
        "auto_sell_target_pct": float(SETTINGS.get("auto_sell_target_pct", 4.0)),
        "cash_usd": round(CASH, 2),
        "holdings_usd": round(holdings_val, 2),
        "equity_usd": round(CASH + holdings_val, 2),
        "positions": positions_map,
        "trailing_stops": trailing_stops,
        "trade_count": len(trades),
        "last_status": last_msg
    }
    tmp = STATUS_BRIDGE_FILE + ".tmp"
    try:
        with open(tmp, "w") as f:
            json.dump(payload, f, indent=2)
        os.replace(tmp, STATUS_BRIDGE_FILE)
    except Exception:
        pass


def create_snapshot_backup(label="snapshot"):
    os.makedirs(BACKUP_DIR, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    dest = os.path.join(BACKUP_DIR, f"cryptonode_{label}_{stamp}.json")
    save_data()
    if os.path.exists(DATA_FILE):
        shutil.copy2(DATA_FILE, dest)
    return dest


def export_logs_to_csv():
    os.makedirs(BACKUP_DIR, exist_ok=True)
    trades_csv = os.path.join(BACKUP_DIR, "trades_export.csv")
    equity_csv = os.path.join(BACKUP_DIR, "equity_export.csv")

    with open(trades_csv, "w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(["time", "mode", "order_type", "action", "coin", "price", "quantity", "value_usd", "fee_usd", "trail_pct", "confidence", "reason"])
        for t in trades:
            writer.writerow([
                t.get("time", ""),
                t.get("mode", "PAPER"),
                t.get("order_type", "MARKET"),
                t.get("action", ""),
                t.get("coin", ""),
                t.get("price", ""),
                t.get("quantity", ""),
                t.get("value", ""),
                t.get("fee", ""),
                t.get("trail_pct", ""),
                t.get("confidence", ""),
                t.get("reason", "")
            ])

    with open(equity_csv, "w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(["time", "equity_usd"])
        for pt in equity_history:
            writer.writerow([pt.get("time", ""), pt.get("value", "")])

    return trades_csv, equity_csv


# =================================
# SECRETS, SAVE, AND LOAD
# =================================

def _read_secrets_dict():
    if os.path.exists(SECRETS_FILE):
        try:
            with open(SECRETS_FILE, "r") as file:
                data = json.load(file)
            if isinstance(data, dict):
                return data
        except Exception as error:
            print("Secrets load error:", error)
    return {}


def load_gemini_api_key():
    secrets = _read_secrets_dict()
    saved_key = str(secrets.get("gemini_api_key", "")).strip()
    if saved_key:
        return saved_key
    return os.environ.get("GEMINI_API_KEY", "").strip()


def load_kraken_credentials():
    secrets = _read_secrets_dict()
    api_key = str(secrets.get("kraken_api_key", "")).strip() or os.environ.get("KRAKEN_API_KEY", "").strip()
    api_secret = str(secrets.get("kraken_api_secret", "")).strip() or os.environ.get("KRAKEN_API_SECRET", "").strip()
    return api_key, api_secret


def load_alpaca_credentials():
    secrets = _read_secrets_dict()
    api_key = (
        str(secrets.get("alpaca_api_key", "")).strip()
        or os.environ.get("ALPACA_API_KEY", "").strip()
        or os.environ.get("APCA_API_KEY_ID", "").strip()
    )
    api_secret = (
        str(secrets.get("alpaca_api_secret", "")).strip()
        or os.environ.get("ALPACA_API_SECRET", "").strip()
        or os.environ.get("APCA_API_SECRET_KEY", "").strip()
    )
    return api_key, api_secret


def save_secrets(gemini_key=None, kraken_key=None, kraken_secret=None, alpaca_key=None, alpaca_secret=None):
    current = _read_secrets_dict()
    if gemini_key is not None:
        current["gemini_api_key"] = str(gemini_key).strip().strip('"').strip("'")
    if kraken_key is not None:
        current["kraken_api_key"] = str(kraken_key).strip().strip('"').strip("'")
    if kraken_secret is not None:
        current["kraken_api_secret"] = str(kraken_secret).strip().strip('"').strip("'")
    if alpaca_key is not None:
        current["alpaca_api_key"] = str(alpaca_key).strip().strip('"').strip("'")
    if alpaca_secret is not None:
        current["alpaca_api_secret"] = str(alpaca_secret).strip().strip('"').strip("'")

    temporary_file = SECRETS_FILE + ".tmp"
    with open(temporary_file, "w") as file:
        json.dump(current, file, indent=2)
    os.replace(temporary_file, SECRETS_FILE)
    return current


def save_data():
    data = {
        "cash": CASH,
        "tracked_coins": tracked_coins,
        "portfolio": portfolio,
        "entry_prices": entry_prices,
        "coin_stop_losses": coin_stop_losses,
        "coin_trailing_stops": coin_trailing_stops,
        "trailing_stops": trailing_stops,
        "trades": trades,
        "equity_history": equity_history,
        "settings": SETTINGS,
        "daily_state": DAILY_STATE,
        "ai_decisions": ai_decisions
    }

    temporary_file = DATA_FILE + ".tmp"

    try:
        with open(temporary_file, "w") as file:
            json.dump(data, file, indent=2)

        os.replace(temporary_file, DATA_FILE)

    except Exception as error:
        print("Save error:", error)


def load_data():
    global CASH, tracked_coins, trades, equity_history, SETTINGS, DAILY_STATE, entry_prices, coin_stop_losses, coin_trailing_stops, trailing_stops

    if not os.path.exists(DATA_FILE):
        return

    try:
        with open(DATA_FILE, "r") as file:
            data = json.load(file)

        CASH = float(data.get("cash", STARTING_BALANCE))

        saved_portfolio = data.get("portfolio", {})
        portfolio.clear()
        for sym, qty in saved_portfolio.items():
            c_sym = clean_symbol(sym)
            if c_sym:
                portfolio[c_sym] = float(qty)

        saved_entries = data.get("entry_prices", {})
        entry_prices.clear()
        for sym, px in saved_entries.items():
            c_sym = clean_symbol(sym)
            if c_sym and float(px) > 0:
                entry_prices[c_sym] = float(px)

        saved_sl = data.get("coin_stop_losses", {})
        coin_stop_losses.clear()
        if isinstance(saved_sl, dict):
            for sym, sl_val in saved_sl.items():
                c_sym = clean_symbol(sym)
                if c_sym and float(sl_val) > 0:
                    coin_stop_losses[c_sym] = float(sl_val)

        saved_cts = data.get("coin_trailing_stops", {})
        coin_trailing_stops.clear()
        if isinstance(saved_cts, dict):
            for sym, ts_val in saved_cts.items():
                c_sym = clean_symbol(sym)
                if c_sym and float(ts_val) > 0:
                    coin_trailing_stops[c_sym] = float(ts_val)

        saved_ts = data.get("trailing_stops", {})
        trailing_stops.clear()
        if isinstance(saved_ts, dict):
            for sym, ts_obj in saved_ts.items():
                c_sym = clean_symbol(sym)
                if c_sym and isinstance(ts_obj, dict) and float(ts_obj.get("trail_pct", 0.0)) > 0:
                    trailing_stops[c_sym] = ts_obj

        saved_tracked = data.get("tracked_coins")
        if isinstance(saved_tracked, list):
            tracked_coins = [clean_symbol(s) for s in saved_tracked if clean_symbol(s)]
        elif portfolio:
            tracked_coins = list(portfolio.keys())
        else:
            tracked_coins = ["BTC", "ETH"]

        for sym in tracked_coins:
            portfolio.setdefault(sym, 0.0)

        trades = data.get("trades", [])
        equity_history = data.get("equity_history", [])

        saved_decisions = data.get("ai_decisions", {})
        ai_decisions.clear()
        for sym in tracked_coins:
            dec = default_ai_decision()
            if sym in saved_decisions and isinstance(saved_decisions[sym], dict):
                dec.update(saved_decisions[sym])
            ai_decisions[sym] = dec

        saved_settings = data.get("settings", {})
        SETTINGS = DEFAULT_SETTINGS.copy()
        if "max_trade" in saved_settings:
            legacy_max = float(saved_settings["max_trade"])
            SETTINGS["max_buy_trade"] = legacy_max
            SETTINGS["max_sell_trade"] = legacy_max
        for key in DEFAULT_SETTINGS:
            if key in saved_settings:
                if key in ("live_trading", "alpaca_paper", "use_alpaca_cli", "auto_sell_enabled", "trailing_stop_enabled", "push_alerts"):
                    SETTINGS[key] = parse_bool_setting(saved_settings[key])
                else:
                    SETTINGS[key] = saved_settings[key]

        saved_daily = data.get("daily_state", {})
        DAILY_STATE = {
            "date": saved_daily.get("date", ""),
            "start_equity": float(saved_daily.get("start_equity", 0.0))
        }

        print("Saved account loaded.")

    except Exception as error:
        print("Load error:", error)


# =================================
# ALPACA CLI (alpacahq/cli) RUNNER
# =================================

def find_alpaca_cli_binary():
    found = shutil.which("alpaca")
    if found:
        return found

    home = str(Path.home())
    prefix = os.environ.get("PREFIX", "/data/data/com.termux/files/usr")
    candidates = [
        os.path.join(BASE_DIR, "alpaca"),
        os.path.join(BASE_DIR, "bin", "alpaca"),
        os.path.join(home, "go", "bin", "alpaca"),
        os.path.join(home, ".local", "bin", "alpaca"),
        os.path.join(prefix, "bin", "alpaca"),
    ]
    for path in candidates:
        if path and os.path.isfile(path) and os.access(path, os.X_OK):
            return path
    return None


def build_alpaca_cli_env(is_paper=None):
    env = os.environ.copy()
    api_key, api_secret = load_alpaca_credentials()
    if api_key and api_secret:
        env["ALPACA_API_KEY"] = api_key
        env["ALPACA_SECRET_KEY"] = api_secret
    paper_flag = parse_bool_setting(SETTINGS.get("alpaca_paper", True)) if is_paper is None else bool(is_paper)
    env["ALPACA_LIVE_TRADE"] = "false" if paper_flag else "true"
    return env


def run_alpaca_cli_args(args, timeout=25):
    binary = find_alpaca_cli_binary()
    if not binary:
        return False, "Alpaca CLI binary ('alpaca') not found in PATH or Termux/Go bin."

    cmd = [binary] + [str(a) for a in args if str(a).strip()]
    env = build_alpaca_cli_env()

    try:
        proc = subprocess.run(
            cmd,
            env=env,
            capture_output=True,
            text=True,
            timeout=timeout
        )
        out = (proc.stdout or "").strip()
        err = (proc.stderr or "").strip()
        if proc.returncode == 0:
            return True, out or "(OK - no stdout output)"
        detail = err or out or f"Exit code {proc.returncode}"
        return False, f"CLI exit {proc.returncode}: {detail}"
    except FileNotFoundError:
        return False, "Alpaca CLI executable not found."
    except subprocess.TimeoutExpired:
        return False, f"Alpaca CLI timed out after {timeout}s."
    except Exception as e:
        return False, f"Alpaca CLI error: {str(e)[:120]}"


# =================================
# TECHNICAL INDICATORS
# =================================

def calculate_sma(values, period):
    if len(values) < period:
        return None
    return sum(values[-period:]) / period


def calculate_ema_series(values, period):
    if len(values) < period:
        return []

    multiplier = 2.0 / (period + 1)
    ema = sum(values[:period]) / period
    series = [ema]

    for value in values[period:]:
        ema = (value - ema) * multiplier + ema
        series.append(ema)

    return series


def calculate_rsi(closes, period=14):
    if len(closes) < period + 1:
        return None

    gains = []
    losses = []
    for i in range(1, period + 1):
        delta = closes[i] - closes[i - 1]
        gains.append(max(delta, 0.0))
        losses.append(max(-delta, 0.0))

    avg_gain = sum(gains) / period
    avg_loss = sum(losses) / period

    for i in range(period + 1, len(closes)):
        delta = closes[i] - closes[i - 1]
        gain = max(delta, 0.0)
        loss = max(-delta, 0.0)
        avg_gain = ((avg_gain * (period - 1)) + gain) / period
        avg_loss = ((avg_loss * (period - 1)) + loss) / period

    if avg_loss == 0:
        return 100.0

    rs = avg_gain / avg_loss
    return 100.0 - (100.0 / (1.0 + rs))


def calculate_macd(closes):
    if len(closes) < 35:
        return None, None, None

    ema_12 = calculate_ema_series(closes, 12)
    ema_26 = calculate_ema_series(closes, 26)

    offset = len(ema_12) - len(ema_26)
    macd_series = [
        ema_12[i + offset] - ema_26[i]
        for i in range(len(ema_26))
    ]

    signal_series = calculate_ema_series(macd_series, 9)
    if not signal_series:
        return None, None, None

    macd_val = macd_series[-1]
    signal_val = signal_series[-1]
    hist_val = macd_val - signal_val

    return macd_val, signal_val, hist_val


def build_indicator_summary(candles, interval_minutes, source_name, change_override=None, minute_series=None, market_open=None):
    current_price = candles[-1]["c"]
    closed = candles[:-1] if len(candles) > 1 else candles
    closes = [c["c"] for c in closed] + [current_price]

    if change_override is not None:
        change_24h = float(change_override)
    else:
        candles_24h = max(1, int(1440 / max(1, int(interval_minutes))))
        if len(closes) > candles_24h:
            ref_price = closes[-(candles_24h + 1)]
            change_24h = ((current_price - ref_price) / ref_price) * 100.0 if ref_price > 0 else 0.0
        else:
            change_24h = 0.0

    ema_12_series = calculate_ema_series(closes, 12)
    ema_26_series = calculate_ema_series(closes, 26)
    ema_12 = ema_12_series[-1] if ema_12_series else None
    ema_26 = ema_26_series[-1] if ema_26_series else None
    sma_50 = calculate_sma(closes, 50)
    rsi_14 = calculate_rsi(closes, 14)
    macd, macd_signal, macd_hist = calculate_macd(closes)

    vol_window = [c["v"] for c in closed[-21:-1] if c.get("v", 0.0) > 0]
    avg_vol = (sum(vol_window) / len(vol_window)) if vol_window else 0.0
    last_closed_vol = closed[-1].get("v", 0.0) if closed else 0.0
    volume_ratio = (last_closed_vol / avg_vol) if avg_vol > 0 else 1.0

    recent_candles = [
        {
            "o": round(c["o"], 5),
            "h": round(c["h"], 5),
            "l": round(c["l"], 5),
            "c": round(c["c"], 5),
            "v": round(c.get("v", 0.0), 4)
        }
        for c in closed[-10:]
    ]

    if minute_series is None:
        minute_series = [c["c"] for c in candles[-120:] if c.get("c", 0.0) > 0]

    return {
        "price": current_price,
        "change": change_24h,
        "interval": int(interval_minutes),
        "source": source_name,
        "market_open": market_open,
        "ema_12": ema_12,
        "ema_26": ema_26,
        "sma_50": sma_50,
        "rsi_14": rsi_14,
        "macd": macd,
        "macd_signal": macd_signal,
        "macd_hist": macd_hist,
        "volume_ratio": volume_ratio,
        "recent_candles": recent_candles,
        "minute_series": minute_series[-120:]
    }


# =================================
# KRAKEN + COINGECKO + STOCK 1M MARKET DATA
# =================================

def fetch_kraken_ohlc(pair, interval_minutes, return_candles=False):
    url = "https://api.kraken.com/0/public/OHLC"
    params = {
        "pair": pair,
        "interval": int(interval_minutes)
    }

    response = requests.get(url, params=params, timeout=20)
    response.raise_for_status()
    payload = response.json()

    errors = payload.get("error", [])
    if errors:
        raise RuntimeError("Kraken API error: " + ", ".join(errors))

    result = payload.get("result", {})
    pair_keys = [k for k in result.keys() if k != "last"]
    if not pair_keys:
        raise RuntimeError(f"No OHLC data returned for {pair}")

    raw_candles = result[pair_keys[0]]
    if len(raw_candles) < 5:
        raise RuntimeError(f"Not enough candles returned for {pair}")

    candles = [
        {
            "t": int(row[0]),
            "o": float(row[1]),
            "h": float(row[2]),
            "l": float(row[3]),
            "c": float(row[4]),
            "v": float(row[6])
        }
        for row in raw_candles
    ]

    if return_candles:
        return candles

    return build_indicator_summary(candles, interval_minutes, "Kraken", market_open=True)


def fetch_stock_1m_chart(symbol):
    sym = clean_symbol(symbol)
    url = f"https://query1.finance.yahoo.com/v8/finance/chart/{sym}"
    params = {
        "interval": "1m",
        "range": "1d"
    }
    headers = {
        "User-Agent": "Mozilla/5.0"
    }

    response = requests.get(url, params=params, headers=headers, timeout=20)
    response.raise_for_status()
    payload = response.json()

    chart_result = payload.get("chart", {}).get("result")
    if not chart_result:
        raise RuntimeError(f"No 1m chart data for stock '{sym}'")

    entry = chart_result[0]
    meta = entry.get("meta", {})
    timestamps = entry.get("timestamp") or []
    quote = ((entry.get("indicators") or {}).get("quote") or [{}])[0]

    opens = quote.get("open") or []
    highs = quote.get("high") or []
    lows = quote.get("low") or []
    closes_raw = quote.get("close") or []
    vols = quote.get("volume") or []

    candles = []
    minute_closes = []
    for idx, ts in enumerate(timestamps):
        c_val = closes_raw[idx] if idx < len(closes_raw) else None
        if c_val is None or float(c_val) <= 0:
            continue
        c_f = float(c_val)
        o_f = float(opens[idx]) if idx < len(opens) and opens[idx] is not None else c_f
        h_f = float(highs[idx]) if idx < len(highs) and highs[idx] is not None else max(o_f, c_f)
        l_f = float(lows[idx]) if idx < len(lows) and lows[idx] is not None else min(o_f, c_f)
        v_f = float(vols[idx]) if idx < len(vols) and vols[idx] is not None else 0.0
        candles.append({
            "t": int(ts),
            "o": o_f,
            "h": h_f,
            "l": l_f,
            "c": c_f,
            "v": v_f
        })
        minute_closes.append(c_f)

    if not candles:
        raise RuntimeError(f"Empty 1m candles for '{sym}'")

    spot_price = float(meta.get("regularMarketPrice") or candles[-1]["c"])
    prev_close = float(meta.get("chartPreviousClose") or meta.get("previousClose") or candles[0]["o"])
    chg_pct = ((spot_price - prev_close) / prev_close * 100.0) if prev_close > 0 else 0.0
    candles[-1]["c"] = spot_price
    minute_closes[-1] = spot_price

    return build_indicator_summary(
        candles=candles,
        interval_minutes=1,
        source_name="Yahoo 1m",
        change_override=chg_pct,
        minute_series=minute_closes[-120:],
        market_open=is_us_market_open_now()
    )


def resolve_coingecko_id(symbol):
    sym = clean_symbol(symbol)
    if sym in COINGECKO_ID_CACHE:
        return COINGECKO_ID_CACHE[sym]

    url = "https://api.coingecko.com/api/v3/search"
    response = requests.get(url, params={"query": sym}, timeout=15)
    response.raise_for_status()
    coins = response.json().get("coins", [])

    for item in coins:
        if str(item.get("symbol", "")).upper() == sym:
            cg_id = item.get("id")
            if cg_id:
                COINGECKO_ID_CACHE[sym] = cg_id
                return cg_id

    if coins and coins[0].get("id"):
        cg_id = coins[0]["id"]
        COINGECKO_ID_CACHE[sym] = cg_id
        return cg_id

    raise RuntimeError(f"Asset '{sym}' not found on Kraken, Yahoo Finance, or CoinGecko.")


def fetch_coingecko_coin_data(symbol):
    cg_id = resolve_coingecko_id(symbol)

    mkt_url = "https://api.coingecko.com/api/v3/coins/markets"
    mkt_resp = requests.get(
        mkt_url,
        params={"vs_currency": "usd", "ids": cg_id},
        timeout=15
    )
    mkt_resp.raise_for_status()
    mkt_list = mkt_resp.json()
    if not mkt_list:
        raise RuntimeError(f"No CoinGecko market data for {symbol}")

    coin = mkt_list[0]
    spot_price = float(coin.get("current_price") or 0.0)
    change_24h = float(coin.get("price_change_percentage_24h") or 0.0)

    ohlc_url = f"https://api.coingecko.com/api/v3/coins/{cg_id}/ohlc"
    candles = []
    try:
        ohlc_resp = requests.get(
            ohlc_url,
            params={"vs_currency": "usd", "days": 7},
            timeout=15
        )
        if ohlc_resp.status_code == 200:
            for row in ohlc_resp.json():
                candles.append({
                    "t": int(row[0] / 1000),
                    "o": float(row[1]),
                    "h": float(row[2]),
                    "l": float(row[3]),
                    "c": float(row[4]),
                    "v": 0.0
                })
    except Exception:
        candles = []

    if candles:
        candles[-1]["c"] = spot_price
        return build_indicator_summary(
            candles,
            interval_minutes=240,
            source_name="CoinGecko",
            change_override=change_24h,
            market_open=True
        )

    return {
        "price": spot_price,
        "change": change_24h,
        "interval": 60,
        "source": "CoinGecko",
        "market_open": True,
        "ema_12": None,
        "ema_26": None,
        "sma_50": None,
        "rsi_14": None,
        "macd": None,
        "macd_signal": None,
        "macd_hist": None,
        "volume_ratio": 1.0,
        "recent_candles": [],
        "minute_series": [spot_price] if spot_price > 0 else []
    }


def _attach_1m_series_to_crypto(summary, pair):
    try:
        m1_candles = fetch_kraken_ohlc(pair, 1, return_candles=True)
        series = [c["c"] for c in m1_candles[-120:] if c.get("c", 0.0) > 0]
        if series:
            summary["minute_series"] = series
    except Exception:
        pass
    return summary


def fetch_coin_market_data(symbol, interval_minutes):
    sym = clean_symbol(symbol)

    if is_likely_stock_symbol(sym):
        try:
            return fetch_stock_1m_chart(sym)
        except Exception as stock_err:
            try:
                candidates = KRAKEN_PAIR_OVERRIDES.get(sym, [f"{sym}USD", f"X{sym}ZUSD"])
                for pair in candidates:
                    try:
                        info = fetch_kraken_ohlc(pair, interval_minutes)
                        return _attach_1m_series_to_crypto(info, pair)
                    except Exception:
                        continue
                return fetch_coingecko_coin_data(sym)
            except Exception:
                raise RuntimeError(f"{sym}: {stock_err}")

    candidates = KRAKEN_PAIR_OVERRIDES.get(sym, [f"{sym}USD", f"X{sym}ZUSD"])
    last_error = None
    for pair in candidates:
        try:
            info = fetch_kraken_ohlc(pair, interval_minutes)
            return _attach_1m_series_to_crypto(info, pair)
        except Exception as err:
            last_error = err

    try:
        return fetch_coingecko_coin_data(sym)
    except Exception as cg_err:
        try:
            return fetch_stock_1m_chart(sym)
        except Exception:
            raise RuntimeError(f"{sym}: {cg_err or last_error}")


def get_market_data(symbols, interval_minutes):
    results = {}
    errors = []

    for idx, symbol in enumerate(symbols):
        try:
            results[symbol] = fetch_coin_market_data(symbol, interval_minutes)
        except Exception as err:
            errors.append(str(err))
        if idx < len(symbols) - 1:
            time.sleep(0.5)

    return results, errors


def fetch_5m_history(symbol):
    """Returns a list of (unix_ts, close_price) tuples at 5-minute intervals for the Investments page."""
    sym = clean_symbol(symbol)

    def _fetch_yahoo_5m():
        url = f"https://query1.finance.yahoo.com/v8/finance/chart/{sym}"
        for rng in ("5d", "1d"):
            resp = requests.get(
                url,
                params={"interval": "5m", "range": rng},
                headers={"User-Agent": "Mozilla/5.0"},
                timeout=18
            )
            resp.raise_for_status()
            result = resp.json().get("chart", {}).get("result")
            if not result:
                continue
            entry = result[0]
            meta = entry.get("meta", {})
            timestamps = entry.get("timestamp") or []
            closes = ((entry.get("indicators") or {}).get("quote") or [{}])[0].get("close") or []
            bars = []
            for idx, ts in enumerate(timestamps):
                c = closes[idx] if idx < len(closes) else None
                if c is not None and float(c) > 0:
                    bars.append((int(ts), float(c)))
            if bars:
                spot = float(meta.get("regularMarketPrice") or 0.0)
                if spot > 0:
                    bars[-1] = (bars[-1][0], spot)
                return bars[-288:]  # up to 288 5m bars
        raise RuntimeError(f"No 5m stock data for {sym}")

    def _fetch_kraken_5m():
        pairs = KRAKEN_PAIR_OVERRIDES.get(sym, [f"{sym}USD", f"X{sym}ZUSD"])
        last_err = None
        for pair in pairs:
            try:
                candles = fetch_kraken_ohlc(pair, 5, return_candles=True)
                bars = [(int(c["t"]), float(c["c"])) for c in candles if float(c["c"]) > 0]
                if bars:
                    return bars[-288:]  # last 24 hours at 5m intervals
            except Exception as err:
                last_err = err
        raise RuntimeError(str(last_err or f"No 5m Kraken data for {sym}"))

    if is_likely_stock_symbol(sym):
        try:
            return _fetch_yahoo_5m()
        except Exception:
            return _fetch_kraken_5m()
    try:
        return _fetch_kraken_5m()
    except Exception:
        return _fetch_yahoo_5m()


# =================================
# COINGECKO TOP-100 CHARTS DATA
# =================================

def fetch_market_overview_charts():
    url = "https://api.coingecko.com/api/v3/coins/markets"
    params = {
        "vs_currency": "usd",
        "order": "market_cap_desc",
        "per_page": 100,
        "page": 1,
        "sparkline": "false",
        "price_change_percentage": "24h,7d"
    }

    response = requests.get(url, params=params, timeout=20)
    response.raise_for_status()
    raw_coins = response.json()

    valid_coins = []
    for coin in raw_coins:
        price = coin.get("current_price")
        mcap = coin.get("market_cap")
        if price is None or mcap is None or float(price) <= 0 or float(mcap) <= 0:
            continue

        symbol = clean_symbol(coin.get("symbol", ""))
        cg_id = coin.get("id")
        if symbol and cg_id and symbol not in COINGECKO_ID_CACHE:
            COINGECKO_ID_CACHE[symbol] = cg_id

        name = str(coin.get("name", symbol))
        chg_24h = coin.get("price_change_percentage_24h")
        chg_7d = coin.get("price_change_percentage_7d_in_currency")
        vol = float(coin.get("total_volume") or 0.0)
        ath_chg = float(coin.get("ath_change_percentage") or 0.0)

        valid_coins.append({
            "symbol": symbol,
            "name": name,
            "price": float(price),
            "market_cap": float(mcap),
            "volume": vol,
            "chg_24h": float(chg_24h) if chg_24h is not None else 0.0,
            "chg_7d": float(chg_7d) if chg_7d is not None else 0.0,
            "has_24h": chg_24h is not None,
            "ath_drop": abs(ath_chg),
            "is_stable": symbol.lower() in STABLECOIN_SYMBOLS
        })

    top_10 = valid_coins[:10]
    movers = [c for c in valid_coins if not c["is_stable"] and c["has_24h"]]

    top_5_gainers = sorted(movers, key=lambda c: c["chg_24h"], reverse=True)[:5]
    top_5_losers = sorted(movers, key=lambda c: c["chg_24h"])[:5]

    scored = []
    for coin in movers:
        vol_ratio = coin["volume"] / coin["market_cap"] if coin["market_cap"] > 0 else 0.0
        vol_pts = min(35.0, vol_ratio * 140.0)

        chg_24h = coin["chg_24h"]
        if chg_24h >= 0:
            mom_pts = min(35.0, chg_24h * 3.5)
        else:
            mom_pts = max(0.0, 10.0 + chg_24h * 2.0)

        trend_pts = min(15.0, max(0.0, (coin["chg_7d"] + 5.0) * 0.75))
        headroom_pts = min(15.0, coin["ath_drop"] * 0.20)
        score = round(min(99.0, vol_pts + mom_pts + trend_pts + headroom_pts), 1)

        item = coin.copy()
        item["potential_score"] = score
        item["vol_mcap_pct"] = round(vol_ratio * 100.0, 1)
        scored.append(item)

    top_10_potential = sorted(scored, key=lambda c: c["potential_score"], reverse=True)[:10]

    return {
        "updated": datetime.now().strftime("%H:%M:%S"),
        "top_10": top_10,
        "gainers": top_5_gainers,
        "losers": top_5_losers,
        "potential": top_10_potential
    }


# =================================
# DEEP THINKING GEMINI ENGINE
# =================================

def build_thinking_config(model, thinking_level):
    level = str(thinking_level).strip().upper()
    if level == "MINIMAL":
        level = "LOW"
    if model.startswith("gemini-2.5"):
        budget_map = {"LOW": 512, "MEDIUM": 2048, "HIGH": 8192}
        return {"thinkingBudget": budget_map.get(level, 4096)}
    if model.startswith("gemini-3") or model.startswith("gemini-4"):
        return {"thinkingLevel": level if level in VALID_THINKING_LEVELS else "MEDIUM"}
    return None


def extract_gemini_text(data):
    candidates = data.get("candidates", [])
    if not candidates:
        raise RuntimeError("Gemini returned no candidates.")

    parts = candidates[0].get("content", {}).get("parts", [])
    raw_text = ""
    for part in parts:
        if part.get("thought"):
            continue
        if "text" in part:
            raw_text += part["text"]
    return raw_text.strip()


def compute_risk_sized_usd(action, equity_usd, cash_usd, held_value_usd, risk_pct, settings_snapshot):
    if action == "HOLD":
        return 0.0

    risk_budget_pct = float(settings_snapshot.get("risk_per_trade_pct", 2.0)) / 100.0
    stop_pct = max(0.1, float(risk_pct)) / 100.0
    raw_position_usd = (max(0.0, equity_usd) * risk_budget_pct) / stop_pct

    if action == "BUY":
        fee_rate = float(settings_snapshot.get("fee_percent", 0.26)) / 100.0
        max_buy = float(settings_snapshot.get("max_buy_trade", 100.0))
        max_cash_spend = max(0.0, cash_usd / (1.0 + fee_rate))
        sized = min(raw_position_usd, max_buy, max_cash_spend)
        return round(sized, 2) if sized >= 1.0 else 0.0

    if action == "SELL":
        max_sell = float(settings_snapshot.get("max_sell_trade", 100.0))
        sized = min(raw_position_usd, max_sell, max(0.0, held_value_usd))
        return round(sized, 2) if sized >= 1.0 else 0.0

    return 0.0


def ask_gemini_decision(symbol, market_info, cash_usd, held_qty, settings_snapshot, api_key, equity_usd=None):
    model = settings_snapshot["gemini_model"].strip()
    thinking_level = settings_snapshot["thinking_level"].strip().upper()
    min_rr = float(settings_snapshot.get("min_rr_ratio", 1.35))
    risk_budget_pct = float(settings_snapshot.get("risk_per_trade_pct", 2.0))

    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    held_value = held_qty * market_info["price"]
    total_equity = float(equity_usd) if equity_usd is not None else (float(cash_usd) + held_value)
    sym_sl_pct, _ = get_coin_stop_loss_pct(symbol)
    sym_ts_pct, _ = get_coin_trailing_stop_pct(symbol)

    prompt_payload = {
        "asset": symbol,
        "data_source": market_info.get("source", "Kraken"),
        "candle_interval_minutes": market_info["interval"],
        "current_price_usd": round(market_info["price"], 6),
        "change_24h_percent": round(market_info["change"], 2),
        "indicators": {
            "ema_12": round(market_info["ema_12"], 5) if market_info["ema_12"] is not None else None,
            "ema_26": round(market_info["ema_26"], 5) if market_info["ema_26"] is not None else None,
            "sma_50": round(market_info["sma_50"], 5) if market_info["sma_50"] is not None else None,
            "rsi_14": round(market_info["rsi_14"], 2) if market_info["rsi_14"] is not None else None,
            "macd": round(market_info["macd"], 5) if market_info["macd"] is not None else None,
            "macd_signal": round(market_info["macd_signal"], 5) if market_info["macd_signal"] is not None else None,
            "macd_histogram": round(market_info["macd_hist"], 5) if market_info["macd_hist"] is not None else None,
            "volume_ratio_vs_20_avg": round(market_info["volume_ratio"], 2)
        },
        "last_10_closed_candles": market_info["recent_candles"],
        "account": {
            "total_equity_usd": round(total_equity, 2),
            "available_cash_usd": round(cash_usd, 2),
            "held_quantity": round(held_qty, 8),
            "held_value_usd": round(held_value, 2),
            "risk_per_trade_pct": risk_budget_pct,
            "stop_loss_pct": sym_sl_pct,
            "trailing_stop_pct": sym_ts_pct,
            "auto_sell_target_pct": float(settings_snapshot.get("auto_sell_target_pct", 4.0)),
            "max_buy_usd": float(settings_snapshot["max_buy_trade"]),
            "max_sell_usd": float(settings_snapshot["max_sell_trade"]),
            "fee_percent": float(settings_snapshot["fee_percent"]),
            "min_reward_to_risk": min_rr,
            "live_trading_enabled": bool(settings_snapshot.get("live_trading", False))
        }
    }

    system_text = (
        "You are a slightly-risk-tolerant quantitative risk/reward advisor. "
        "Look for actionable momentum, pullback, or breakout setups when momentum and trend support them, "
        "while still estimating realistic stop distance (risk_pct) and upside target (reward_pct). "
        "Rules: "
        "1) Choose HOLD if setups are completely flat/choppy, fee drag outweighs reward, or reward_pct / max(risk_pct, 0.1) < min_reward_to_risk. "
        "2) Estimate realistic risk_pct (stop distance in %, e.g. 2.0-5.0) and reward_pct (upside target in %, e.g. 3.0-8.0). "
        "3) Never recommend SELL if held_value_usd < 1.00. Never recommend BUY if available_cash_usd < 1.00. "
        "4) Return strict JSON matching the schema with concise 'plan', 'risk', and 'reason'."
    )

    generation_config = {
        "temperature": 0.3,
        "responseMimeType": "application/json",
        "responseSchema": {
            "type": "OBJECT",
            "properties": {
                "action": {
                    "type": "STRING",
                    "enum": ["BUY", "SELL", "HOLD"]
                },
                "confidence": {
                    "type": "NUMBER"
                },
                "risk_pct": {
                    "type": "NUMBER"
                },
                "reward_pct": {
                    "type": "NUMBER"
                },
                "plan": {
                    "type": "STRING"
                },
                "risk": {
                    "type": "STRING"
                },
                "reason": {
                    "type": "STRING"
                }
            },
            "required": [
                "action",
                "confidence",
                "risk_pct",
                "reward_pct",
                "plan",
                "risk",
                "reason"
            ]
        }
    }

    thinking_cfg = build_thinking_config(model, thinking_level)
    if thinking_cfg:
        generation_config["thinkingConfig"] = thinking_cfg

    body = {
        "systemInstruction": {
            "parts": [{"text": system_text}]
        },
        "contents": [
            {
                "role": "user",
                "parts": [
                    {
                        "text": "Perform a deep risk/reward evaluation for this asset snapshot:\n"
                        + json.dumps(prompt_payload)
                    }
                ]
            }
        ],
        "generationConfig": generation_config
    }

    headers = {
        "Content-Type": "application/json",
        "x-goog-api-key": api_key
    }

    response = requests.post(url, headers=headers, json=body, timeout=90)
    if response.status_code != 200:
        raise RuntimeError(f"Gemini HTTP {response.status_code}: {response.text[:160]}")

    raw_text = extract_gemini_text(response.json())
    if raw_text.startswith("```"):
        raw_text = raw_text.strip("`").replace("json\n", "", 1).strip()

    parsed = json.loads(raw_text)
    action = str(parsed.get("action", "HOLD")).upper().strip()
    if action not in ("BUY", "SELL", "HOLD"):
        action = "HOLD"

    confidence = max(0.0, min(1.0, float(parsed.get("confidence", 0.0))))
    risk_pct = max(0.25, min(50.0, float(parsed.get("risk_pct", 2.5))))
    reward_pct = max(0.0, min(100.0, float(parsed.get("reward_pct", 0.0))))
    rr_ratio = round(reward_pct / risk_pct, 2) if risk_pct > 0 else 0.0

    plan = str(parsed.get("plan", "No tactical step provided.")).strip()[:200]
    risk_text = str(parsed.get("risk", "Standard volatility risk.")).strip()[:200]
    reason = str(parsed.get("reason", "No reason provided.")).strip()[:240]

    if action in ("BUY", "SELL") and rr_ratio < min_rr:
        reason = f"R:R {rr_ratio:.2f} < min {min_rr:.2f} (Risk -{risk_pct:.1f}% / Reward +{reward_pct:.1f}%). {reason}"[:240]
        action = "HOLD"

    if action in ("BUY", "SELL"):
        suggested_usd = compute_risk_sized_usd(
            action=action,
            equity_usd=total_equity,
            cash_usd=cash_usd,
            held_value_usd=held_value,
            risk_pct=risk_pct,
            settings_snapshot=settings_snapshot,
        )
        if suggested_usd <= 0.0:
            action = "HOLD"
            reason = f"Risk-sized notional < $1.00 (Risk -{risk_pct:.1f}%, R:R {rr_ratio:.2f}x). {reason}"[:240]
    else:
        suggested_usd = 0.0

    return {
        "action": action,
        "confidence": confidence,
        "risk_pct": round(risk_pct, 2),
        "reward_pct": round(reward_pct, 2),
        "reward_to_risk": rr_ratio,
        "suggested_usd": round(suggested_usd, 2),
        "plan": plan,
        "risk": risk_text,
        "reason": reason,
        "time": datetime.now().strftime("%H:%M:%S")
    }


def ask_gemini_potential_summary(potential_list, settings_snapshot, api_key):
    model = settings_snapshot["gemini_model"].strip()
    thinking_level = settings_snapshot["thinking_level"].strip().upper()
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"

    compact_list = [
        {
            "symbol": c["symbol"],
            "name": c["name"],
            "price": round(c["price"], 4),
            "mcap_b": round(c["market_cap"] / 1e9, 2),
            "chg_24h": round(c["chg_24h"], 2),
            "chg_7d": round(c["chg_7d"], 2),
            "vol_mcap_pct": c["vol_mcap_pct"],
            "score": c["potential_score"]
        }
        for c in potential_list
    ]

    generation_config = {"temperature": 0.3}
    thinking_cfg = build_thinking_config(model, thinking_level)
    if thinking_cfg:
        generation_config["thinkingConfig"] = thinking_cfg

    body = {
        "systemInstruction": {
            "parts": [
                {
                    "text": (
                        "You are a concise crypto market screener. Given 10 coins ranked by "
                        "momentum and volume/market-cap activity, pick the top 3 watchlist "
                        "candidates and give 1 short line each explaining the setup and main risk. "
                        "Plain text only, no markdown, under 650 characters total."
                    )
                }
            ]
        },
        "contents": [
            {
                "role": "user",
                "parts": [{"text": json.dumps(compact_list)}]
            }
        ],
        "generationConfig": generation_config
    }

    headers = {
        "Content-Type": "application/json",
        "x-goog-api-key": api_key
    }

    response = requests.post(url, headers=headers, json=body, timeout=60)
    if response.status_code != 200:
        raise RuntimeError(f"Gemini HTTP {response.status_code}: {response.text[:160]}")

    return extract_gemini_text(response.json())[:700]


# =================================
# KRAKEN + ALPACA + PAPER EXECUTION ENGINE
# =================================

def kill_switch_active():
    return Path(KILL_SWITCH_FILE).exists()


def clear_kill_switch():
    try:
        Path(KILL_SWITCH_FILE).unlink(missing_ok=True)
        return not Path(KILL_SWITCH_FILE).exists()
    except Exception:
        try:
            if os.path.exists(KILL_SWITCH_FILE):
                os.remove(KILL_SWITCH_FILE)
            return not os.path.exists(KILL_SWITCH_FILE)
        except Exception:
            return False


def build_live_kraken_exchange():
    if ccxt is None:
        raise RuntimeError("ccxt is not installed. Run: pip install ccxt")
    api_key, api_secret = load_kraken_credentials()
    if not api_key or not api_secret:
        raise RuntimeError("Missing Kraken API key/secret in secrets.json or environment.")
    exchange = ccxt.kraken({
        "apiKey": api_key,
        "secret": api_secret,
        "enableRateLimit": True,
        "timeout": 20000
    })
    exchange.load_markets()
    return exchange


def resolve_ccxt_symbol(exchange, symbol):
    sym = clean_symbol(symbol)
    for candidate in CCXT_SYMBOL_OVERRIDES.get(sym, [f"{sym}/USD", f"{sym}/USDT"]):
        if candidate in exchange.markets:
            return candidate
    raise RuntimeError(f"Market pair for {sym} not found on Kraken.")


def cancel_alpaca_order(order_id):
    api_key, api_secret = load_alpaca_credentials()
    if not api_key or not api_secret or not order_id:
        return False
    is_paper = parse_bool_setting(SETTINGS.get("alpaca_paper", True))
    base_url = "https://paper-api.alpaca.markets" if is_paper else "https://api.alpaca.markets"
    headers = {
        "APCA-API-KEY-ID": api_key,
        "APCA-API-SECRET-KEY": api_secret
    }
    try:
        requests.delete(f"{base_url}/v2/orders/{order_id}", headers=headers, timeout=15)
        return True
    except Exception:
        return False


def submit_alpaca_stock_order(symbol, side, qty, notional_usd=None, order_type="market", trail_percent=None, time_in_force="day"):
    api_key, api_secret = load_alpaca_credentials()
    if not api_key or not api_secret:
        raise RuntimeError("Missing Alpaca API key/secret in secrets.json.")
    is_paper = parse_bool_setting(SETTINGS.get("alpaca_paper", True))
    sym = clean_symbol(symbol)
    s_lower = side.lower()
    o_type = str(order_type).lower().strip()
    tif = "gtc" if o_type == "trailing_stop" else str(time_in_force).lower()

    if o_type == "market" and parse_bool_setting(SETTINGS.get("use_alpaca_cli", True)) and find_alpaca_cli_binary():
        cli_args = ["order", "submit", "--symbol", sym, "--side", s_lower, "--type", "market", "--time-in-force", tif]
        if notional_usd is not None and float(notional_usd) >= 1.0 and s_lower == "buy" and (qty is None or float(qty) <= 0):
            cli_args.extend(["--notional", str(round(float(notional_usd), 2))])
        else:
            cli_args.extend(["--qty", str(round(float(qty), 6))])
        ok, out = run_alpaca_cli_args(cli_args)
        if not ok:
            raise RuntimeError(out)
        try:
            parsed = json.loads(out)
            if isinstance(parsed, dict):
                return parsed
        except Exception:
            pass
        return {"id": "alpaca-cli", "filled_qty": qty}

    base_url = "https://paper-api.alpaca.markets" if is_paper else "https://api.alpaca.markets"
    url = f"{base_url}/v2/orders"

    payload = {
        "symbol": sym,
        "side": s_lower,
        "type": o_type,
        "time_in_force": tif
    }
    if o_type == "trailing_stop":
        payload["qty"] = str(round(float(qty), 6))
        payload["trail_percent"] = str(round(float(trail_percent), 2))
    elif notional_usd is not None and float(notional_usd) >= 1.0 and s_lower == "buy" and (qty is None or float(qty) <= 0):
        payload["notional"] = round(float(notional_usd), 2)
    else:
        payload["qty"] = round(float(qty), 6)

    headers = {
        "APCA-API-KEY-ID": api_key,
        "APCA-API-SECRET-KEY": api_secret,
        "Content-Type": "application/json"
    }
    resp = requests.post(url, headers=headers, json=payload, timeout=20)
    if resp.status_code not in (200, 201):
        raise RuntimeError(f"Alpaca HTTP {resp.status_code}: {resp.text[:140]}")
    return resp.json()


def submit_broker_trailing_stop_sell(symbol, qty, trail_pct):
    """Submits a native trailing-stop sell order to Alpaca or Kraken when live_trading is ON."""
    if not parse_bool_setting(SETTINGS.get("live_trading", False)):
        return ""
    sym = clean_symbol(symbol)
    t_pct = round(float(trail_pct), 2)
    if qty <= 0 or t_pct <= 0:
        return ""

    if is_likely_stock_symbol(sym):
        resp = submit_alpaca_stock_order(
            symbol=sym,
            side="sell",
            qty=qty,
            order_type="trailing_stop",
            trail_percent=t_pct,
            time_in_force="gtc"
        )
        return str(resp.get("id", ""))

    exchange = build_live_kraken_exchange()
    ccxt_sym = resolve_ccxt_symbol(exchange, sym)
    adj_qty = float(exchange.amount_to_precision(ccxt_sym, qty))
    if adj_qty <= 0:
        return ""
    order_resp = exchange.create_order(
        ccxt_sym,
        "market",
        "sell",
        adj_qty,
        None,
        {"trailingPercent": str(t_pct), "reduceOnly": True}
    )
    return str(order_resp.get("id", ""))


def sync_live_balances_from_kraken(prices=None):
    global CASH
    if not parse_bool_setting(SETTINGS.get("live_trading", False)):
        return False, "Live trading mode is OFF."

    try:
        exchange = build_live_kraken_exchange()
        balance = exchange.fetch_balance()
        usd_free = float(balance.get("USD", {}).get("free") or 0.0)
        CASH = usd_free

        for sym in list(tracked_coins):
            if is_likely_stock_symbol(sym):
                continue
            ccxt_sym = resolve_ccxt_symbol(exchange, sym)
            base_code = ccxt_sym.split("/")[0]
            base_free = float(balance.get(base_code, {}).get("free") or 0.0)
            portfolio[sym] = base_free

        save_data()
        return True, f"Synced Kraken live balances (USD cash: ${CASH:,.2f})"
    except Exception as err:
        return False, f"Kraken sync error: {str(err)[:90]}"


def current_equity(prices=None):
    holdings_value = 0.0
    if prices:
        for symbol, qty in portfolio.items():
            if symbol in prices and qty > 0:
                holdings_value += qty * prices[symbol]["price"]
    return CASH + holdings_value


def refresh_daily_baseline(prices=None):
    today = datetime.now().strftime("%Y-%m-%d")
    if DAILY_STATE.get("date") != today:
        DAILY_STATE["date"] = today
        DAILY_STATE["start_equity"] = current_equity(prices)
        save_data()


def daily_loss_reached(prices):
    refresh_daily_baseline(prices)
    start_equity = float(DAILY_STATE.get("start_equity", STARTING_BALANCE))
    loss = max(0.0, start_equity - current_equity(prices))
    return loss >= float(SETTINGS["daily_loss_limit"])


def _compute_buy_allocation(price, custom_amount=None, suggested_usd=None, custom_units=None):
    fee_rate = float(SETTINGS["fee_percent"]) / 100.0
    max_buy = float(SETTINGS["max_buy_trade"])

    if custom_units is not None:
        units = float(custom_units)
        if units <= 0 or price <= 0:
            return 0.0, 0.0
        desired_cost = units * price
        max_affordable_cost = max(0.0, CASH / (1.0 + fee_rate))
        allocation = min(desired_cost, max_affordable_cost)
        actual_units = allocation / price if price > 0 else 0.0
        return round(allocation, 2), actual_units

    if custom_amount is not None:
        desired = float(custom_amount)
    elif suggested_usd is not None and float(suggested_usd) > 0:
        desired = float(suggested_usd)
    else:
        desired = CASH * (float(SETTINGS.get("risk_per_trade_pct", 2.0)) / 100.0) * 5.0

    allocation = min(desired, max_buy, CASH / (1.0 + fee_rate))
    est_units = (allocation * (1.0 - fee_rate)) / price if price > 0 else 0.0
    return round(allocation, 2), est_units


def _compute_sell_gross_value(symbol, price, custom_amount=None, suggested_usd=None, sell_all=False, custom_units=None):
    held_quantity = portfolio.get(symbol, 0.0)
    if held_quantity <= 0 or price <= 0:
        return 0.0, 0.0

    held_value = held_quantity * price
    if sell_all:
        quantity = held_quantity
    elif custom_units is not None:
        quantity = min(held_quantity, max(0.0, float(custom_units)))
    elif custom_amount is not None:
        gross_value = min(held_value, float(custom_amount))
        quantity = min(held_quantity, gross_value / price)
    elif suggested_usd is not None and float(suggested_usd) > 0:
        gross_value = min(held_value, float(suggested_usd), float(SETTINGS["max_sell_trade"]))
        quantity = min(held_quantity, gross_value / price)
    else:
        gross_value = min(held_value, float(SETTINGS["max_sell_trade"]))
        quantity = min(held_quantity, gross_value / price)

    return quantity, quantity * price


def execute_buy_order(
    symbol,
    price,
    confidence=None,
    reason="",
    custom_amount=None,
    suggested_usd=None,
    custom_units=None,
    trailing_stop_pct=None
):
    global CASH

    if kill_switch_active():
        return False, "KILL_SWITCH active; order blocked."

    is_live = parse_bool_setting(SETTINGS.get("live_trading", False))
    allocation, _ = _compute_buy_allocation(
        price=price,
        custom_amount=custom_amount,
        suggested_usd=suggested_usd,
        custom_units=custom_units
    )
    if allocation < 0.01 or price <= 0:
        return False, "Buy amount too small or insufficient cash."
    if custom_units is None and allocation < 1.0:
        return False, "Buy allocation below $1 minimum or invalid price."

    if trailing_stop_pct is not None and float(trailing_stop_pct) > 0:
        eff_trail_pct = float(trailing_stop_pct)
    elif parse_bool_setting(SETTINGS.get("trailing_stop_enabled", True)):
        eff_trail_pct, _ = get_coin_trailing_stop_pct(symbol)
    else:
        eff_trail_pct = 0.0

    hours_tag = ""
    if is_likely_stock_symbol(symbol) and not is_us_market_open_now():
        hours_tag = " [US MKT CLOSED]"

    fee_rate = float(SETTINGS["fee_percent"]) / 100.0
    fee = allocation * fee_rate
    quantity = (allocation - fee) / price

    if is_live:
        try:
            if is_likely_stock_symbol(symbol):
                raw_qty = custom_units if custom_units is not None else (allocation / price)
                order_resp = submit_alpaca_stock_order(symbol, "buy", raw_qty, notional_usd=allocation)
                filled_qty = float(order_resp.get("filled_qty") or raw_qty)
                avg_price = float(order_resp.get("filled_avg_price") or price)
                spent_usd = filled_qty * avg_price if filled_qty > 0 else allocation
                venue = "ALPACA-CLI" if parse_bool_setting(SETTINGS.get("use_alpaca_cli", True)) and find_alpaca_cli_binary() else "ALPACA"
            else:
                exchange = build_live_kraken_exchange()
                ccxt_sym = resolve_ccxt_symbol(exchange, symbol)
                raw_qty = custom_units if custom_units is not None else (allocation / price)
                adj_qty = float(exchange.amount_to_precision(ccxt_sym, raw_qty))
                if adj_qty <= 0:
                    return False, "Order quantity too small after Kraken precision rounding."
                order_resp = exchange.create_order(ccxt_sym, "market", "buy", adj_qty)
                filled_qty = float(order_resp.get("filled") or adj_qty)
                avg_price = float(order_resp.get("average") or price)
                spent_usd = float(order_resp.get("cost") or (filled_qty * avg_price))
                venue = "LIVE"

            prev_qty = portfolio.get(symbol, 0.0)
            prev_entry = entry_prices.get(symbol, avg_price)
            new_total_qty = prev_qty + filled_qty
            if new_total_qty > 0:
                entry_prices[symbol] = ((prev_qty * prev_entry) + (filled_qty * avg_price)) / new_total_qty

            portfolio[symbol] = new_total_qty
            CASH = max(0.0, CASH - spent_usd)

            ts_tag = ""
            broker_ts_id = ""
            if eff_trail_pct > 0 and new_total_qty > 0:
                try:
                    broker_ts_id = submit_broker_trailing_stop_sell(symbol, new_total_qty, eff_trail_pct)
                except Exception:
                    broker_ts_id = ""
                ts_state = register_trailing_stop(
                    symbol=symbol,
                    reference_price=avg_price,
                    trail_pct=eff_trail_pct,
                    qty=new_total_qty,
                    broker_order_id=broker_ts_id,
                    source="MARKET_BUY"
                )
                if ts_state:
                    ts_tag = f" +TS -{eff_trail_pct:.2f}% (trig {format_price(ts_state['trigger_price'])})"

            trades.append({
                "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
                "coin": symbol,
                "action": "BUY",
                "order_type": "MARKET+TRAIL" if eff_trail_pct > 0 else "MARKET",
                "mode": venue,
                "order_id": order_resp.get("id", ""),
                "trailing_order_id": broker_ts_id,
                "trail_pct": eff_trail_pct if eff_trail_pct > 0 else None,
                "price": avg_price,
                "quantity": filled_qty,
                "value": spent_usd,
                "fee": fee,
                "confidence": confidence,
                "reason": (reason + ts_tag + hours_tag).strip()
            })
            save_data()
            msg = f"{venue} MKT BUY {format_units(filled_qty)} {symbol} (${spent_usd:,.2f}) @ {format_price(avg_price)}{ts_tag}{hours_tag}"
            send_alert_notification("CryptoNode Buy + Trail", msg)
            return True, msg
        except Exception as err:
            return False, f"LIVE BUY FAILED: {str(err)[:90]}"

    prev_qty = portfolio.get(symbol, 0.0)
    prev_entry = entry_prices.get(symbol, price)
    new_total_qty = prev_qty + quantity
    if new_total_qty > 0:
        entry_prices[symbol] = ((prev_qty * prev_entry) + (quantity * price)) / new_total_qty

    CASH -= allocation
    portfolio[symbol] = new_total_qty

    ts_tag = ""
    if eff_trail_pct > 0 and new_total_qty > 0:
        ts_state = register_trailing_stop(
            symbol=symbol,
            reference_price=price,
            trail_pct=eff_trail_pct,
            qty=new_total_qty,
            source="MARKET_BUY"
        )
        if ts_state:
            ts_tag = f" +TS -{eff_trail_pct:.2f}% (trig {format_price(ts_state['trigger_price'])})"

    trades.append({
        "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
        "coin": symbol,
        "action": "BUY",
        "order_type": "MARKET+TRAIL" if eff_trail_pct > 0 else "MARKET",
        "mode": "PAPER",
        "trail_pct": eff_trail_pct if eff_trail_pct > 0 else None,
        "price": price,
        "quantity": quantity,
        "value": allocation,
        "fee": fee,
        "confidence": confidence,
        "reason": (reason + ts_tag + hours_tag).strip()
    })
    save_data()
    msg = f"PAPER MKT BUY {format_units(quantity)} {symbol} (${allocation:,.2f}) @ {format_price(price)}{ts_tag}{hours_tag}"
    send_alert_notification("CryptoNode Paper Buy + Trail", msg)
    return True, msg


def execute_trailing_sell_order(
    symbol,
    current_price,
    trail_pct=None,
    custom_units=None,
    reason="Trailing stop sell order armed"
):
    """Arms a trailing-stop sell order on an existing position (native on broker in LIVE mode + local HWM tracker)."""
    if kill_switch_active():
        return False, "KILL_SWITCH active; trailing stop blocked."

    sym = clean_symbol(symbol)
    held = float(portfolio.get(sym, 0.0))
    if held <= 0 or float(current_price or 0.0) <= 0:
        return False, f"Hold 0 {sym} or invalid price to place trailing stop sell."

    if trail_pct is None or float(trail_pct) <= 0:
        eff_trail, _ = get_coin_trailing_stop_pct(sym)
    else:
        eff_trail = float(trail_pct)

    if eff_trail <= 0.05 or eff_trail > 95.0:
        return False, "Trailing stop % must be between 0.05 and 95.0."

    qty_to_trail = min(held, float(custom_units)) if (custom_units is not None and float(custom_units) > 0) else held
    clear_trailing_stop(sym, cancel_broker=True)

    broker_id = ""
    mode_lbl = "LIVE" if parse_bool_setting(SETTINGS.get("live_trading", False)) else "PAPER"
    if mode_lbl == "LIVE":
        try:
            broker_id = submit_broker_trailing_stop_sell(sym, qty_to_trail, eff_trail)
        except Exception as err:
            return False, f"LIVE TRAIL STOP FAILED: {str(err)[:90]}"

    state = register_trailing_stop(
        symbol=sym,
        reference_price=float(current_price),
        trail_pct=eff_trail,
        qty=qty_to_trail,
        broker_order_id=broker_id,
        source="TRAIL_SELL_ORDER"
    )
    trades.append({
        "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
        "coin": sym,
        "action": "TRAIL-STOP",
        "order_type": "TRAILING_STOP_SELL",
        "mode": mode_lbl,
        "order_id": broker_id,
        "trail_pct": eff_trail,
        "price": float(current_price),
        "quantity": qty_to_trail,
        "value": qty_to_trail * float(current_price),
        "fee": 0.0,
        "reason": f"{reason} (-{eff_trail:.2f}% from HWM {format_price(current_price)}, trig {format_price(state['trigger_price'])})"
    })
    save_data()
    msg = (
        f"{mode_lbl} TRAIL SELL {format_units(qty_to_trail)} {sym} "
        f"-{eff_trail:.2f}% (trig {format_price(state['trigger_price'])})"
    )
    send_alert_notification("Trailing Stop Armed", msg)
    return True, msg


def execute_sell_order(
    symbol,
    price,
    confidence=None,
    reason="",
    custom_amount=None,
    suggested_usd=None,
    sell_all=False,
    custom_units=None,
    order_type="MARKET"
):
    global CASH

    if kill_switch_active():
        return False, "KILL_SWITCH active; order blocked."

    is_live = parse_bool_setting(SETTINGS.get("live_trading", False))
    quantity, gross_value = _compute_sell_gross_value(
        symbol=symbol,
        price=price,
        custom_amount=custom_amount,
        suggested_usd=suggested_usd,
        sell_all=sell_all,
        custom_units=custom_units
    )

    if quantity <= 0 or gross_value < 0.01 or (not sell_all and custom_units is None and gross_value < 1.0):
        return False, "Sell amount below minimum or insufficient units held."

    hours_tag = ""
    if is_likely_stock_symbol(symbol) and not is_us_market_open_now():
        hours_tag = " [US MKT CLOSED]"

    fee_rate = float(SETTINGS["fee_percent"]) / 100.0

    if is_live:
        try:
            clear_trailing_stop(symbol, cancel_broker=True)

            if is_likely_stock_symbol(symbol):
                order_resp = submit_alpaca_stock_order(symbol, "sell", quantity)
                filled_qty = float(order_resp.get("filled_qty") or quantity)
                avg_price = float(order_resp.get("filled_avg_price") or price)
                gross_usd = filled_qty * avg_price if filled_qty > 0 else gross_value
                est_fee = gross_usd * fee_rate
                net_usd = max(0.0, gross_usd - est_fee)
                venue = "ALPACA-CLI" if parse_bool_setting(SETTINGS.get("use_alpaca_cli", True)) and find_alpaca_cli_binary() else "ALPACA"
            else:
                exchange = build_live_kraken_exchange()
                ccxt_sym = resolve_ccxt_symbol(exchange, symbol)
                adj_qty = float(exchange.amount_to_precision(ccxt_sym, quantity))
                if adj_qty <= 0:
                    return False, "Sell quantity too small after Kraken precision rounding."
                order_resp = exchange.create_order(ccxt_sym, "market", "sell", adj_qty)
                filled_qty = float(order_resp.get("filled") or adj_qty)
                avg_price = float(order_resp.get("average") or price)
                gross_usd = float(order_resp.get("cost") or (filled_qty * avg_price))
                est_fee = gross_usd * fee_rate
                net_usd = max(0.0, gross_usd - est_fee)
                venue = "LIVE"

            remaining = max(0.0, portfolio.get(symbol, 0.0) - filled_qty)
            if remaining * avg_price < 0.01:
                portfolio[symbol] = 0.0
                entry_prices.pop(symbol, None)
                trailing_stops.pop(symbol, None)
            else:
                portfolio[symbol] = remaining
            CASH += net_usd

            trades.append({
                "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
                "coin": symbol,
                "action": "SELL",
                "order_type": order_type,
                "mode": venue,
                "order_id": order_resp.get("id", ""),
                "price": avg_price,
                "quantity": filled_qty,
                "value": gross_usd,
                "fee": est_fee,
                "net_value": net_usd,
                "confidence": confidence,
                "reason": (reason + hours_tag).strip()
            })
            save_data()
            msg = f"{venue} {order_type} SELL {format_units(filled_qty)} {symbol} (${gross_usd:,.2f}) @ {format_price(avg_price)}{hours_tag}"
            send_alert_notification("CryptoNode Sell Fill", msg)
            return True, msg
        except Exception as err:
            return False, f"LIVE SELL FAILED: {str(err)[:90]}"

    fee = gross_value * fee_rate
    net_value = gross_value - fee
    CASH += net_value
    remaining = max(0.0, portfolio.get(symbol, 0.0) - quantity)
    if remaining * price < 0.01:
        portfolio[symbol] = 0.0
        entry_prices.pop(symbol, None)
        trailing_stops.pop(symbol, None)
    else:
        portfolio[symbol] = remaining
        if symbol in trailing_stops:
            trailing_stops[symbol]["qty"] = round(remaining, 8)

    trades.append({
        "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
        "coin": symbol,
        "action": "SELL",
        "order_type": order_type,
        "mode": "PAPER",
        "price": price,
        "quantity": quantity,
        "value": gross_value,
        "fee": fee,
        "net_value": net_value,
        "confidence": confidence,
        "reason": (reason + hours_tag).strip()
    })
    save_data()
    msg = f"PAPER {order_type} SELL {format_units(quantity)} {symbol} (${gross_value:,.2f}) @ {format_price(price)}{hours_tag}"
    send_alert_notification("CryptoNode Paper Sell", msg)
    return True, msg


# =================================
# CHART WIDGETS (NATIVE KIVY CANVAS)
# =================================

class PortfolioChart(Widget):

    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.values = []
        self.bind(pos=self.draw_chart, size=self.draw_chart)

    def set_values(self, values):
        self.values = list(values[-100:])
        self.draw_chart()

    def draw_chart(self, *args):
        self.canvas.clear()

        left = self.x + dp(10)
        right = self.right - dp(10)
        bottom = self.y + dp(12)
        top = self.top - dp(12)
        width = max(dp(1), right - left)
        height = max(dp(1), top - bottom)

        with self.canvas:
            Color(*THEME["bg_card"])
            RoundedRectangle(pos=self.pos, size=self.size, radius=[dp(10)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(self.x, self.y, self.width, self.height, dp(10)),
                width=dp(1)
            )
            Color(1, 1, 1, 0.05)
            for frac in (0.25, 0.5, 0.75):
                gy = bottom + height * frac
                Line(points=[left, gy, right, gy], width=dp(0.8))

        if len(self.values) < 2:
            return

        low = min(self.values)
        high = max(self.values)
        if high == low:
            high = low + 1

        line_color = THEME["green"] if self.values[-1] >= self.values[0] else THEME["red"]
        points = []
        for index, value in enumerate(self.values):
            x = left + width * index / (len(self.values) - 1)
            y = bottom + height * (value - low) / (high - low)
            points.extend([x, y])

        with self.canvas:
            Color(*line_color)
            Line(points=points, width=dp(2.2))


class MinuteChart(BoxLayout):

    def __init__(self, **kwargs):
        super().__init__(
            orientation="vertical",
            size_hint_y=None,
            height=dp(106),
            padding=[dp(8), dp(6)],
            spacing=dp(2),
            **kwargs
        )
        self.series = []
        self.header_lbl = Label(
            text="1M CHART: Waiting for minute candles...",
            font_size="10sp",
            bold=True,
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(16),
            halign="left",
            valign="middle"
        )
        self.header_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        self.add_widget(self.header_lbl)

        self.plot_area = Widget(size_hint_y=1)
        self.add_widget(self.plot_area)

        self.bind(pos=self._redraw, size=self._redraw)
        self.plot_area.bind(pos=self._redraw, size=self._redraw)

    def set_series(self, series, session_tag=""):
        cleaned = [float(v) for v in (series or []) if v is not None and float(v) > 0]
        self.series = cleaned[-90:]
        suffix = f"  [{session_tag}]" if session_tag else ""
        if len(self.series) >= 2:
            first_px = self.series[0]
            last_px = self.series[-1]
            low_px = min(self.series)
            high_px = max(self.series)
            diff_pct = ((last_px - first_px) / first_px * 100.0) if first_px > 0 else 0.0
            self.header_lbl.text = (
                f"1M ({len(self.series)}m): {diff_pct:+.2f}%  •  "
                f"L {format_price(low_px)}  H {format_price(high_px)}{suffix}"
            )
            self.header_lbl.color = THEME["green"] if diff_pct >= 0 else THEME["red"]
        elif len(self.series) == 1:
            self.header_lbl.text = f"1M: {format_price(self.series[0])} (building minute bars...){suffix}"
            self.header_lbl.color = THEME["text_secondary"]
        else:
            self.header_lbl.text = f"1M CHART: No minute series yet{suffix}"
            self.header_lbl.color = THEME["text_secondary"]
        self._redraw()

    def _redraw(self, *args):
        self.canvas.before.clear()
        with self.canvas.before:
            Color(*THEME["bg_input"])
            RoundedRectangle(pos=self.pos, size=self.size, radius=[dp(8)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(self.x, self.y, self.width, self.height, dp(8)),
                width=dp(0.9)
            )

        self.plot_area.canvas.clear()
        left = self.plot_area.x + dp(4)
        right = self.plot_area.right - dp(4)
        bottom = self.plot_area.y + dp(4)
        top = self.plot_area.top - dp(4)
        width = max(dp(1), right - left)
        height = max(dp(1), top - bottom)

        with self.plot_area.canvas:
            Color(1, 1, 1, 0.05)
            for frac in (0.25, 0.75):
                gy = bottom + height * frac
                Line(points=[left, gy, right, gy], width=dp(0.7))

        if len(self.series) < 2:
            return

        low = min(self.series)
        high = max(self.series)
        if high == low:
            pad = max(abs(low) * 0.001, 1e-6)
            low -= pad
            high += pad

        line_color = THEME["green"] if self.series[-1] >= self.series[0] else THEME["red"]
        points = []
        for idx, val in enumerate(self.series):
            x = left + width * idx / (len(self.series) - 1)
            y = bottom + height * (val - low) / (high - low)
            points.extend([x, y])

        with self.plot_area.canvas:
            Color(*line_color)
            Line(points=points, width=dp(1.9))


class BarTrack(Widget):

    def __init__(self, ratio=0.0, bar_color=None, **kwargs):
        super().__init__(**kwargs)
        self.ratio = max(0.04, min(1.0, float(ratio)))
        self.bar_color = bar_color or THEME["purple_primary"]
        self.bind(pos=self.redraw, size=self.redraw)

    def redraw(self, *args):
        self.canvas.clear()
        bar_h = min(dp(14), self.height * 0.62)
        bar_y = self.y + (self.height - bar_h) / 2.0
        fill_w = max(dp(4), self.width * self.ratio)

        with self.canvas:
            Color(*THEME["bg_input"])
            RoundedRectangle(
                pos=(self.x, bar_y),
                size=(self.width, bar_h),
                radius=[dp(4)]
            )
            Color(*self.bar_color)
            RoundedRectangle(
                pos=(self.x, bar_y),
                size=(fill_w, bar_h),
                radius=[dp(4)]
            )


class MarketBarChart(BoxLayout):

    def __init__(self, title_text, subtitle_text, bar_color, on_add=None, on_ai=None, **kwargs):
        super().__init__(
            orientation="vertical",
            size_hint_y=None,
            spacing=dp(5),
            padding=dp(12),
            **kwargs
        )
        self.title_text = title_text
        self.subtitle_text = subtitle_text
        self.bar_color = bar_color
        self.on_add = on_add
        self.on_ai = on_ai
        self.bind(minimum_height=self.setter("height"))
        self.bind(pos=self.draw_bg, size=self.draw_bg)
        self.set_placeholder("Loading live market chart...")

    def draw_bg(self, *args):
        self.canvas.before.clear()
        with self.canvas.before:
            Color(*THEME["bg_card"])
            RoundedRectangle(pos=self.pos, size=self.size, radius=[dp(10)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(self.x, self.y, self.width, self.height, dp(10)),
                width=dp(1)
            )

    def _add_header(self):
        title_lbl = Label(
            text=self.title_text,
            font_size="13sp",
            bold=True,
            color=THEME["text_primary"],
            size_hint_y=None,
            height=dp(24),
            halign="left",
            valign="middle"
        )
        title_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        self.add_widget(title_lbl)

        sub_lbl = Label(
            text=self.subtitle_text,
            font_size="11sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(18),
            halign="left",
            valign="middle"
        )
        sub_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        self.add_widget(sub_lbl)

    def set_placeholder(self, message):
        self.clear_widgets()
        self._add_header()
        msg_lbl = Label(
            text=message,
            font_size="12sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(32),
            halign="left"
        )
        msg_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        self.add_widget(msg_lbl)

    def set_rows(self, rows):
        self.clear_widgets()
        self._add_header()

        if not rows:
            self.set_placeholder("No market data available.")
            return

        max_val = max(abs(float(r["value"])) for r in rows)
        if max_val <= 0:
            max_val = 1.0

        for item in rows:
            row_box = BoxLayout(
                orientation="horizontal",
                size_hint_y=None,
                height=dp(28),
                spacing=dp(4)
            )

            left_lbl = Label(
                text=item["label"],
                font_size="11sp",
                bold=True,
                color=THEME["text_primary"],
                size_hint_x=0.25,
                halign="left",
                valign="middle",
                shorten=True,
                shorten_from="right"
            )
            left_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

            ratio = abs(float(item["value"])) / max_val
            color = item.get("color", self.bar_color)
            bar = BarTrack(ratio=ratio, bar_color=color, size_hint_x=0.27)

            right_lbl = Label(
                text=item["right_text"],
                font_size="10sp",
                color=THEME["text_secondary"],
                size_hint_x=0.30,
                halign="right",
                valign="middle",
                shorten=True
            )
            right_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

            row_box.add_widget(left_lbl)
            row_box.add_widget(bar)
            row_box.add_widget(right_lbl)

            sym = item.get("symbol", "")
            if sym and self.on_add:
                add_btn = Button(
                    text="+",
                    font_size="12sp",
                    bold=True,
                    size_hint_x=None,
                    width=dp(28)
                )
                style_button(add_btn, fill_color=THEME["green"], radius=dp(6))
                add_btn.bind(on_release=lambda inst, s=sym: self.on_add(s))
                row_box.add_widget(add_btn)

            if sym and self.on_ai:
                ai_btn = Button(
                    text="AI",
                    font_size="11sp",
                    bold=True,
                    size_hint_x=None,
                    width=dp(32)
                )
                style_button(ai_btn, fill_color=THEME["purple_primary"], radius=dp(6))
                ai_btn.bind(on_release=lambda inst, s=sym: self.on_ai(s, source="charts"))
                row_box.add_widget(ai_btn)

            self.add_widget(row_box)


class FiveMinChart(BoxLayout):
    """Interactive 5-minute interval chart with touch/drag crosshair scrubbing and zoom ranges."""

    WINDOW_BARS = {
        "1H": 12,
        "3H": 36,
        "6H": 72,
        "ALL": 288,
    }

    def __init__(self, symbol="", initial_window="6H", on_window_change=None, **kwargs):
        super().__init__(
            orientation="vertical",
            size_hint_y=None,
            height=dp(192),
            padding=[dp(8), dp(6)],
            spacing=dp(4),
            **kwargs
        )
        self.symbol = symbol
        self.all_bars = []
        self.bars = []
        self.entry_price = 0.0
        self.qty = 0.0
        self.window_key = initial_window if initial_window in self.WINDOW_BARS else "6H"
        self.on_window_change = on_window_change
        self.selected_index = None
        self._dragging = False
        self._point_coords = []

        # Top row: timeframe zoom pills + LIVE reset pill
        ctrl_row = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(24),
            spacing=dp(4)
        )
        self.range_btns = {}
        for wk in ("1H", "3H", "6H", "ALL"):
            b = Button(text=wk, font_size="9sp", bold=True)
            self.range_btns[wk] = b
            b.bind(on_release=lambda inst, k=wk: self.set_window(k))
            ctrl_row.add_widget(b)

        self.live_reset_btn = Button(
            text="LIVE",
            font_size="9sp",
            bold=True,
            size_hint_x=1.2
        )
        self.live_reset_btn.bind(on_release=lambda inst: self.clear_selection())
        ctrl_row.add_widget(self.live_reset_btn)
        self.add_widget(ctrl_row)

        # Interactive readout banner (shows live range summary OR scrubbed 5m point details)
        self.top_lbl = Label(
            text="5M CHART: Loading 5-minute prices...",
            font_size="10sp",
            bold=True,
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(28),
            halign="left",
            valign="middle"
        )
        self.top_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        self.add_widget(self.top_lbl)

        self.plot = Widget(size_hint_y=1)
        self.add_widget(self.plot)

        axis_row = BoxLayout(orientation="horizontal", size_hint_y=None, height=dp(14))
        self.start_lbl = Label(
            text="",
            font_size="9sp",
            color=THEME["text_secondary"],
            halign="left",
            valign="middle"
        )
        self.start_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        self.mid_lbl = Label(
            text="Drag chart to inspect 5m bars",
            font_size="9sp",
            color=THEME["text_secondary"],
            halign="center",
            valign="middle"
        )

        self.end_lbl = Label(
            text="",
            font_size="9sp",
            color=THEME["text_secondary"],
            halign="right",
            valign="middle"
        )
        self.end_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        axis_row.add_widget(self.start_lbl)
        axis_row.add_widget(self.mid_lbl)
        axis_row.add_widget(self.end_lbl)
        self.add_widget(axis_row)

        self.bind(pos=self._redraw, size=self._redraw)
        self.plot.bind(pos=self._redraw, size=self._redraw)
        self._refresh_button_styles()

    def _refresh_button_styles(self):
        for wk, btn in self.range_btns.items():
            active = (wk == self.window_key)
            style_button(
                btn,
                fill_color=THEME["purple_primary"] if active else THEME["bg_card_alt"],
                border_color=THEME["purple_primary"] if active else THEME["border_subtle"],
                text_color=THEME["text_primary"] if active else THEME["text_secondary"],
                radius=dp(5)
            )
        pinned = self.selected_index is not None
        self.live_reset_btn.text = "RESET" if pinned else "LIVE"
        style_button(
            self.live_reset_btn,
            fill_color=THEME["amber"] if pinned else THEME["bg_card_alt"],
            border_color=THEME["amber"] if pinned else THEME["green"],
            text_color=(0.06, 0.06, 0.09, 1) if pinned else THEME["green"],
            radius=dp(5)
        )

    def set_window(self, window_key):
        if window_key not in self.WINDOW_BARS:
            return
        self.window_key = window_key
        self.selected_index = None
        if self.on_window_change and self.symbol:
            self.on_window_change(self.symbol, window_key)
        self._apply_window_slice()
        self._refresh_button_styles()
        self._update_readout()
        self._redraw()

    def clear_selection(self):
        self.selected_index = None
        self._refresh_button_styles()
        self._update_readout()
        self._redraw()

    def set_data(self, bars, entry_price=0.0, qty=0.0):
        self.all_bars = list(bars or [])[-288:]
        self.entry_price = float(entry_price or 0.0)
        self.qty = float(qty or 0.0)
        self._apply_window_slice()
        if self.selected_index is not None and self.selected_index >= len(self.bars):
            self.selected_index = None
        self._refresh_button_styles()
        self._update_readout()
        self._redraw()

    def _apply_window_slice(self):
        limit = self.WINDOW_BARS.get(self.window_key, 72)
        self.bars = self.all_bars[-limit:] if self.all_bars else []

    def _update_readout(self):
        if not self.bars:
            self.top_lbl.text = "5M CHART: Tap REFRESH 5M or wait for 5m sync..."
            self.top_lbl.color = THEME["text_secondary"]
            self.start_lbl.text = ""
            self.end_lbl.text = ""
            return

        self.start_lbl.text = datetime.fromtimestamp(self.bars[0][0]).strftime("%m/%d %H:%M")
        self.end_lbl.text = datetime.fromtimestamp(self.bars[-1][0]).strftime("%H:%M")

        if self.selected_index is not None and 0 <= self.selected_index < len(self.bars):
            ts, px = self.bars[self.selected_index]
            t_str = datetime.fromtimestamp(ts).strftime("%m/%d %H:%M")
            first_px = self.bars[0][1]
            win_pct = ((px - first_px) / first_px * 100.0) if first_px > 0 else 0.0

            if self.entry_price > 0 and self.qty > 0:
                pnl_usd = (px - self.entry_price) * self.qty
                pnl_pct = ((px - self.entry_price) / self.entry_price) * 100.0
                tag = "GAIN" if pnl_usd >= 0 else "LOSS"
                self.top_lbl.text = (
                    f"INSPECT {t_str}  •  {format_price(px)} ({win_pct:+.2f}% window)\n"
                    f"At Bar {tag}: ${pnl_usd:+,.2f} ({pnl_pct:+.2f}%)  •  Tap RESET for live"
                )
                self.top_lbl.color = THEME["green"] if pnl_usd >= 0 else THEME["red"]
            else:
                self.top_lbl.text = (
                    f"INSPECT {t_str}  •  {format_price(px)} ({win_pct:+.2f}%)\n"
                    f"5-minute bar #{self.selected_index + 1}/{len(self.bars)}  •  Tap RESET"
                )
                self.top_lbl.color = THEME["amber"]
            return

        if len(self.bars) >= 2:
            first_px = self.bars[0][1]
            last_px = self.bars[-1][1]
            low_px = min(p for _, p in self.bars)
            high_px = max(p for _, p in self.bars)
            pct = ((last_px - first_px) / first_px * 100.0) if first_px > 0 else 0.0
            span_mins = len(self.bars) * 5
            hrs, mins = divmod(span_mins, 60)
            span_txt = f"{hrs}h {mins}m" if hrs else f"{mins}m"
            self.top_lbl.text = (
                f"5M ({self.window_key} / {span_txt}): {pct:+.2f}%  •  "
                f"L {format_price(low_px)}  H {format_price(high_px)}\n"
                f"Latest: {format_price(last_px)}  •  Amber line = Avg Entry"
            )
            self.top_lbl.color = THEME["green"] if pct >= 0 else THEME["red"]
        else:
            self.top_lbl.text = f"5M: {format_price(self.bars[0][1])} (waiting for next 5m bar)"
            self.top_lbl.color = THEME["text_secondary"]

    def _scrub_from_x(self, touch_x):
        if len(self.bars) < 2:
            return
        left = self.plot.x + dp(6)
        right = self.plot.right - dp(6)
        width = max(dp(1), right - left)
        frac = max(0.0, min(1.0, (touch_x - left) / width))
        idx = int(round(frac * (len(self.bars) - 1)))
        idx = max(0, min(len(self.bars) - 1, idx))
        if idx != self.selected_index:
            self.selected_index = idx
            self._refresh_button_styles()
            self._update_readout()
            self._redraw()

    def on_touch_down(self, touch):
        if self.plot.collide_point(*touch.pos) and len(self.bars) >= 2:
            if getattr(touch, "is_double_tap", False):
                self.clear_selection()
                return True
            touch.grab(self)
            self._dragging = True
            self._scrub_from_x(touch.x)
            return True
        return super().on_touch_down(touch)

    def on_touch_move(self, touch):
        if touch.grab_current is self and self._dragging:
            self._scrub_from_x(touch.x)
            return True
        return super().on_touch_move(touch)

    def on_touch_up(self, touch):
        if touch.grab_current is self:
            touch.ungrab(self)
            self._dragging = False
            self._scrub_from_x(touch.x)
            return True
        return super().on_touch_up(touch)

    def _redraw(self, *args):
        self.canvas.before.clear()
        with self.canvas.before:
            Color(*THEME["bg_input"])
            RoundedRectangle(pos=self.pos, size=self.size, radius=[dp(8)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(self.x, self.y, self.width, self.height, dp(8)),
                width=dp(0.9)
            )

        self.plot.canvas.clear()
        left = self.plot.x + dp(6)
        right = self.plot.right - dp(6)
        bottom = self.plot.y + dp(6)
        top = self.plot.top - dp(6)
        width = max(dp(1), right - left)
        height = max(dp(1), top - bottom)

        with self.plot.canvas:
            Color(1, 1, 1, 0.05)
            for frac in (0.25, 0.5, 0.75):
                gy = bottom + height * frac
                Line(points=[left, gy, right, gy], width=dp(0.7))

        if len(self.bars) < 2:
            self._point_coords = []
            return

        prices = [p for _, p in self.bars]
        low = min(prices)
        high = max(prices)
        if self.entry_price > 0:
            low = min(low, self.entry_price)
            high = max(high, self.entry_price)
        if high == low:
            pad = max(abs(low) * 0.002, 1e-6)
            low -= pad
            high += pad

        points = []
        coords = []
        for idx, val in enumerate(prices):
            x = left + width * idx / (len(prices) - 1)
            y = bottom + height * (val - low) / (high - low)
            points.extend([x, y])
            coords.append((x, y))
        self._point_coords = coords

        with self.plot.canvas:
            # Horizontal average entry cost reference line
            if self.entry_price > 0:
                ey = bottom + height * (self.entry_price - low) / (high - low)
                Color(THEME["amber"][0], THEME["amber"][1], THEME["amber"][2], 0.55)
                Line(points=[left, ey, right, ey], width=dp(1.1))

            # Main 5-minute price line (green if above entry or up over window, else red)
            ref_base = self.entry_price if self.entry_price > 0 else prices[0]
            line_color = THEME["green"] if prices[-1] >= ref_base else THEME["red"]
            Color(*line_color)
            Line(points=points, width=dp(2.1))

            # Interactive crosshair & marker dot when user touches/drags a bar
            if self.selected_index is not None and 0 <= self.selected_index < len(coords):
                sx, sy = coords[self.selected_index]
                Color(THEME["text_primary"][0], THEME["text_primary"][1], THEME["text_primary"][2], 0.45)
                Line(points=[sx, bottom, sx, top], width=dp(1.1))
                Line(points=[left, sy, right, sy], width=dp(0.8))
                dot_r = dp(5.5)
                Color(*THEME["amber"])
                Ellipse(pos=(sx - dot_r, sy - dot_r), size=(dot_r * 2, dot_r * 2))
            else:
                # Highlight latest 5m price point with a subtle live dot
                lx, ly = coords[-1]
                dot_r = dp(4.0)
                Color(*line_color)
                Ellipse(pos=(lx - dot_r, ly - dot_r), size=(dot_r * 2, dot_r * 2))


class InvestmentsScreen(Screen):
    """Streamlined INVEST tab combining 5-minute Holdings (Gains & Losses) + Performance & Trade Logs."""

    FILTERS = ("ALL", "STOCKS", "CRYPTO", "GAINS", "LOSSES")

    def __init__(self, get_state, on_prices_updated=None, perf_widget=None, **kwargs):
        super().__init__(**kwargs)
        self.get_state = get_state
        self.on_prices_updated = on_prices_updated
        self.bars_5m = {}
        self.chart_windows = {}
        self.fetching_5m = False
        self.active_filter = "ALL"
        self.active_subview = "holdings"
        self.last_sync_ts = 0.0
        self.filter_btns = {}
        self.subview_btns = {}

        outer = BoxLayout(orientation="vertical", spacing=dp(8), padding=[dp(2), dp(2)])

        # Clean 2-pill sub-switcher: 5M HOLDINGS | PERF & LOGS
        sub_bar = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(36),
            spacing=dp(6),
            padding=[dp(4), dp(4)]
        )
        sub_bar.bind(pos=self._draw_dock_bg, size=self._draw_dock_bg)

        for key, label_txt in (("holdings", "5M HOLDINGS"), ("perf", "PERF & LOGS")):
            btn = Button(text=label_txt, font_size="10.5sp", bold=True)
            self.subview_btns[key] = btn
            btn.bind(on_release=lambda inst, k=key: self.set_subview(k))
            sub_bar.add_widget(btn)

        outer.add_widget(sub_bar)

        self.sub_sm = ScreenManager()

        # --- Sub-screen 1: 5M HOLDINGS (clean gains/losses + amount of stock + 5m interactive charts) ---
        holdings_scr = Screen(name="holdings")
        scroll = ScrollView()
        self.content = BoxLayout(
            orientation="vertical",
            spacing=dp(10),
            padding=dp(4),
            size_hint_y=None
        )
        self.content.bind(minimum_height=self.content.setter("height"))

        summary_card = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            padding=dp(12),
            size_hint_y=None
        )
        summary_card.bind(minimum_height=summary_card.setter("height"))
        summary_card.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        hdr_row = BoxLayout(orientation="horizontal", size_hint_y=None, height=dp(30), spacing=dp(6))
        hdr_title = Label(
            text="INVESTMENTS  •  GAINS & LOSSES",
            font_size="13sp",
            bold=True,
            color=THEME["text_primary"],
            halign="left",
            valign="middle"
        )
        hdr_title.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        self.refresh_btn = Button(
            text="REFRESH 5M",
            font_size="10sp",
            bold=True,
            size_hint_x=None,
            width=dp(98)
        )
        style_button(self.refresh_btn, fill_color=THEME["purple_primary"], radius=dp(8))
        self.refresh_btn.bind(on_release=lambda inst: self.refresh_view(fetch_5m=True))

        hdr_row.add_widget(hdr_title)
        hdr_row.add_widget(self.refresh_btn)
        summary_card.add_widget(hdr_row)

        self.total_gains_lbl = Label(
            text="Invested Value: $0.00  •  Cost Basis: $0.00\nTotal Gain / Loss: $0.00 (+0.00%)",
            font_size="13sp",
            bold=True,
            color=THEME["text_primary"],
            size_hint_y=None,
            height=dp(44),
            halign="left",
            valign="middle"
        )
        self.total_gains_lbl.bind(
            texture_size=lambda inst, sz: setattr(inst, "height", max(dp(38), sz[1] + dp(6)))
        )
        self.total_gains_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        summary_card.add_widget(self.total_gains_lbl)

        self.holdings_summary_lbl = Label(
            text="Stock Shares: 0  •  Crypto Units: 0  •  Positions: 0",
            font_size="11sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(20),
            halign="left",
            valign="middle"
        )
        self.holdings_summary_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        summary_card.add_widget(self.holdings_summary_lbl)

        self.sync_timer_lbl = Label(
            text="Auto-updates every 5 minutes  •  Waiting for first 5m sync...",
            font_size="10sp",
            color=THEME["cyan"],
            size_hint_y=None,
            height=dp(18),
            halign="left",
            valign="middle"
        )
        self.sync_timer_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        summary_card.add_widget(self.sync_timer_lbl)

        filter_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(28)
        )
        for flt in self.FILTERS:
            btn = Button(text=flt, font_size="9sp", bold=True)
            self.filter_btns[flt] = btn
            btn.bind(on_release=lambda inst, f=flt: self.set_filter(f))
            filter_row.add_widget(btn)
        summary_card.add_widget(filter_row)

        self.content.add_widget(summary_card)

        self.cards_box = BoxLayout(
            orientation="vertical",
            spacing=dp(10),
            size_hint_y=None
        )
        self.cards_box.bind(minimum_height=self.cards_box.setter("height"))
        self.content.add_widget(self.cards_box)

        scroll.add_widget(self.content)
        holdings_scr.add_widget(scroll)
        self.sub_sm.add_widget(holdings_scr)

        # --- Sub-screen 2: PERF & LOGS (Performance + Exports + Full Order History) ---
        perf_scr = Screen(name="perf")
        if perf_widget is not None:
            perf_scr.add_widget(perf_widget)
        self.sub_sm.add_widget(perf_scr)

        self.sub_sm.current = "holdings"
        outer.add_widget(self.sub_sm)
        self.add_widget(outer)
        self._refresh_subview_styles()
        self._refresh_filter_styles()

    def _draw_dock_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_dock"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(10)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(10)),
                width=dp(0.9)
            )

    def _draw_card_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_card"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(12)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(12)),
                width=dp(1)
            )

    def set_subview(self, key):
        if key in ("holdings", "perf"):
            self.active_subview = key
            self.sub_sm.current = key
            self._refresh_subview_styles()

    def _refresh_subview_styles(self):
        for key, btn in self.subview_btns.items():
            active = (key == self.active_subview)
            style_button(
                btn,
                fill_color=THEME["purple_primary"] if active else (0, 0, 0, 0),
                border_color=THEME["purple_primary"] if active else (0, 0, 0, 0),
                text_color=THEME["text_primary"] if active else THEME["text_secondary"],
                radius=dp(8)
            )

    def _refresh_filter_styles(self):
        for flt, btn in self.filter_btns.items():
            active = (flt == self.active_filter)
            if active:
                if flt == "GAINS":
                    fill = THEME["green"]
                elif flt == "LOSSES":
                    fill = THEME["red"]
                elif flt == "STOCKS":
                    fill = THEME["cyan"]
                else:
                    fill = THEME["purple_primary"]
                fg = (0.05, 0.08, 0.14, 1) if flt in ("STOCKS", "GAINS") else THEME["text_primary"]
            else:
                fill = THEME["bg_card_alt"]
                fg = THEME["text_secondary"]
            style_button(
                btn,
                fill_color=fill,
                border_color=fill if active else THEME["border_subtle"],
                text_color=fg,
                radius=dp(7)
            )

    def set_filter(self, flt):
        self.active_filter = flt
        self._refresh_filter_styles()
        self.refresh_view(fetch_5m=False)

    def _on_chart_window_change(self, symbol, window_key):
        self.chart_windows[symbol] = window_key

    def update_countdown_label(self):
        if self.fetching_5m:
            self.sync_timer_lbl.text = "Syncing live 5-minute prices..."
            return
        if self.last_sync_ts <= 0:
            self.sync_timer_lbl.text = "Auto-updates every 5 minutes  •  Tap REFRESH 5M to sync now"
            return
        elapsed = max(0, int(time.time() - self.last_sync_ts))
        remaining = max(0, INVESTMENTS_REFRESH_SECONDS - elapsed)
        mins, secs = divmod(remaining, 60)
        stamp = datetime.fromtimestamp(self.last_sync_ts).strftime("%H:%M:%S")
        self.sync_timer_lbl.text = f"5m prices synced {stamp}  •  Next auto-update in {mins:02d}:{secs:02d}"

    def refresh_view(self, fetch_5m=False):
        portfolio_map, entry_map, prices_map = self.get_state()
        held_symbols = [sym for sym, qty in portfolio_map.items() if float(qty or 0.0) > 0]
        self._render_cards(held_symbols, portfolio_map, entry_map, prices_map)
        self.update_countdown_label()

        if fetch_5m and held_symbols and not self.fetching_5m:
            self.fetching_5m = True
            self.refresh_btn.text = "LOADING..."
            self.update_countdown_label()
            threading.Thread(
                target=self._fetch_worker,
                args=(list(held_symbols),),
                daemon=True
            ).start()

    def _fetch_worker(self, symbols):
        updated = {}
        for idx, sym in enumerate(symbols):
            try:
                updated[sym] = fetch_5m_history(sym)
            except Exception:
                pass
            if idx < len(symbols) - 1:
                time.sleep(0.35)
        Clock.schedule_once(lambda dt: self._finish_fetch(updated))

    def _finish_fetch(self, updated):
        self.fetching_5m = False
        self.refresh_btn.text = "REFRESH 5M"
        if updated:
            self.bars_5m.update(updated)
            self.last_sync_ts = time.time()
            if self.on_prices_updated:
                latest_map = {sym: bars[-1][1] for sym, bars in updated.items() if bars}
                self.on_prices_updated(latest_map)
        elif self.last_sync_ts <= 0:
            self.last_sync_ts = time.time()

        portfolio_map, entry_map, prices_map = self.get_state()
        held_symbols = [sym for sym, qty in portfolio_map.items() if float(qty or 0.0) > 0]
        self._render_cards(held_symbols, portfolio_map, entry_map, prices_map)
        self.update_countdown_label()

    def _render_cards(self, held_symbols, portfolio_map, entry_map, prices_map):
        self.cards_box.clear_widgets()

        if not held_symbols:
            self.total_gains_lbl.text = (
                "Invested Value: $0.00  •  Cost Basis: $0.00\n"
                "Total Gain / Loss: $0.00 (+0.00%)"
            )
            self.total_gains_lbl.color = THEME["text_secondary"]
            self.holdings_summary_lbl.text = "Stock Shares: 0  •  Crypto Units: 0  •  Positions: 0"

            empty = Label(
                text="No active investments yet.\nBuy a stock or crypto in TRADE or DISCOVER to view your shares, gains/losses, and interactive 5-minute charts here.",
                font_size="12sp",
                color=THEME["text_secondary"],
                size_hint_y=None,
                height=dp(78),
                padding=[dp(12), dp(12)],
                halign="left",
                valign="middle"
            )
            empty.bind(pos=self._draw_card_bg, size=self._draw_card_bg)
            empty.bind(width=lambda inst, w: setattr(inst, "text_size", (max(dp(40), w - dp(24)), None)))
            self.cards_box.add_widget(empty)
            return

        total_value = 0.0
        total_cost = 0.0
        total_stock_shares = 0.0
        total_crypto_units = 0.0
        stock_count = 0
        crypto_count = 0
        items = []

        for sym in held_symbols:
            qty = float(portfolio_map.get(sym, 0.0))
            bars = self.bars_5m.get(sym) or []
            live_px = float((prices_map.get(sym) or {}).get("price", 0.0) or 0.0)
            if live_px <= 0 and bars:
                live_px = bars[-1][1]
            elif bars and live_px > 0:
                bars = list(bars)
                bars[-1] = (bars[-1][0], live_px)

            entry_px = float(entry_map.get(sym, 0.0) or 0.0)
            if entry_px <= 0:
                entry_px = live_px

            cur_val = qty * live_px
            cost_val = qty * entry_px
            pnl_usd = cur_val - cost_val
            pnl_pct = ((pnl_usd / cost_val) * 100.0) if cost_val > 0 else 0.0
            is_stock = is_likely_stock_symbol(sym)

            total_value += cur_val
            total_cost += cost_val
            if is_stock:
                stock_count += 1
                total_stock_shares += qty
            else:
                crypto_count += 1
                total_crypto_units += qty

            items.append({
                "sym": sym,
                "qty": qty,
                "live_px": live_px,
                "entry_px": entry_px,
                "cur_val": cur_val,
                "cost_val": cost_val,
                "pnl_usd": pnl_usd,
                "pnl_pct": pnl_pct,
                "is_stock": is_stock,
                "bars": bars
            })

        total_pnl = total_value - total_cost
        total_pct = ((total_pnl / total_cost) * 100.0) if total_cost > 0 else 0.0
        total_tag = "TOTAL GAIN" if total_pnl >= 0 else "TOTAL LOSS"
        self.total_gains_lbl.text = (
            f"Invested Value: ${total_value:,.2f}  •  Cost Basis: ${total_cost:,.2f}\n"
            f"{total_tag}: ${total_pnl:+,.2f} ({total_pct:+.2f}%)"
        )
        self.total_gains_lbl.color = THEME["green"] if total_pnl >= 0 else THEME["red"]
        self.holdings_summary_lbl.text = (
            f"Stock Shares: {format_units(total_stock_shares)} ({stock_count} pos)  •  "
            f"Crypto Units: {format_units(total_crypto_units)} ({crypto_count} pos)"
        )

        filtered = []
        for it in items:
            if self.active_filter == "STOCKS" and not it["is_stock"]:
                continue
            if self.active_filter == "CRYPTO" and it["is_stock"]:
                continue
            if self.active_filter == "GAINS" and it["pnl_usd"] < 0:
                continue
            if self.active_filter == "LOSSES" and it["pnl_usd"] >= 0:
                continue
            filtered.append(it)

        if not filtered:
            none_lbl = Label(
                text=f"No held investments match the '{self.active_filter}' filter.",
                font_size="12sp",
                color=THEME["text_secondary"],
                size_hint_y=None,
                height=dp(56),
                padding=[dp(12), dp(10)],
                halign="left",
                valign="middle"
            )
            none_lbl.bind(pos=self._draw_card_bg, size=self._draw_card_bg)
            none_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (max(dp(40), w - dp(24)), None)))
            self.cards_box.add_widget(none_lbl)
            return

        for it in filtered:
            sym = it["sym"]
            card = BoxLayout(
                orientation="vertical",
                spacing=dp(5),
                padding=dp(10),
                size_hint_y=None
            )
            card.bind(minimum_height=card.setter("height"))
            card.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

            asset_badge = "STOCK" if it["is_stock"] else "CRYPTO"
            unit_label = "Shares" if it["is_stock"] else "Units"
            badge_color = THEME["cyan"] if it["is_stock"] else THEME["purple_primary"]

            header_lbl = Label(
                text=f"{sym}  [{asset_badge}]   •   {format_price(it['live_px'])}",
                font_size="13sp",
                bold=True,
                color=badge_color,
                size_hint_y=None,
                height=dp(22),
                halign="left",
                valign="middle"
            )
            header_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

            qty_lbl = Label(
                text=(
                    f"Amount of {('Stock' if it['is_stock'] else 'Crypto')}: "
                    f"{format_units(it['qty'])} {unit_label}   •   Value: ${it['cur_val']:,.2f}"
                ),
                font_size="12sp",
                bold=True,
                color=THEME["text_primary"],
                size_hint_y=None,
                height=dp(20),
                halign="left",
                valign="middle"
            )
            qty_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

            pnl_is_gain = it["pnl_usd"] >= 0
            pnl_word = "GAIN" if pnl_is_gain else "LOSS"
            pnl_color = THEME["green"] if pnl_is_gain else THEME["red"]
            gain_lbl = Label(
                text=(
                    f"{pnl_word}: ${it['pnl_usd']:+,.2f} ({it['pnl_pct']:+.2f}%)   •   "
                    f"Avg Entry: {format_price(it['entry_px'])}  (Cost: ${it['cost_val']:,.2f})"
                ),
                font_size="11.5sp",
                bold=True,
                color=pnl_color,
                size_hint_y=None,
                height=dp(22),
                halign="left",
                valign="middle"
            )
            gain_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

            chart = FiveMinChart(
                symbol=sym,
                initial_window=self.chart_windows.get(sym, "6H"),
                on_window_change=self._on_chart_window_change
            )
            chart.set_data(it["bars"], entry_price=it["entry_px"], qty=it["qty"])

            card.add_widget(header_lbl)
            card.add_widget(qty_lbl)
            card.add_widget(gain_lbl)
            card.add_widget(chart)
            self.cards_box.add_widget(card)


# =================================
# MAIN APPLICATION
# =================================

class CryptoNodeAI(App):

    def build(self):

        Window.clearcolor = THEME["bg_app"]

        load_data()

        self.fetching = False
        self.charts_fetching = False
        self.explore_fetching = False
        self.ai_busy = False
        self.single_ai_busy = False
        self.chart_ai_busy = False
        self.cli_busy = False
        self.sim_running = False
        self.last_ai_run = 0.0
        self.sort_index = 0
        self.alerted_coins = set()
        self.prices = {}
        self.explore_prices = {}
        self.explore_stock_cat = "ALL"
        self.explore_crypto_cat = "ALL"
        self.explore_stock_cat_btns = {}
        self.explore_crypto_cat_btns = {}
        self.market_overview = None
        self.settings = SETTINGS
        self.setting_inputs = {}
        self.coin_card_labels = {}
        self.coin_card_charts = {}
        self.coin_card_unit_inputs = {}
        self.coin_card_sl_inputs = {}
        self.coin_card_ts_inputs = {}
        self.last_rendered_coins = []
        self.nav_buttons = {}
        self.discover_sub_btns = {}
        self.system_sub_btns = {}
        self.active_discover_sub = "stocks"
        self.active_system_sub = "settings"

        root = BoxLayout(
            orientation="vertical",
            padding=dp(10),
            spacing=dp(6)
        )

        # =================================
        # MODERN TOP HEADER BAR (WITH LIVE EQUITY & MODE PILL)
        # =================================

        header_bar = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(42),
            padding=[dp(12), dp(5)],
            spacing=dp(8)
        )
        header_bar.bind(pos=self._draw_header_bg, size=self._draw_header_bg)

        title = Label(
            text="CRYPTONODE",
            font_size="17sp",
            bold=True,
            color=THEME["text_primary"],
            size_hint_x=0.44,
            halign="left",
            valign="middle"
        )
        title.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        self.header_equity_lbl = Label(
            text=f"${STARTING_BALANCE:,.2f}",
            font_size="13sp",
            bold=True,
            color=THEME["green"],
            size_hint_x=0.36,
            halign="right",
            valign="middle"
        )
        self.header_equity_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        self.mode_badge = Label(
            text="PAPER",
            font_size="10sp",
            bold=True,
            color=THEME["purple_primary"],
            size_hint_x=None,
            width=dp(58),
            halign="center",
            valign="middle"
        )

        header_bar.add_widget(title)
        header_bar.add_widget(self.header_equity_lbl)
        header_bar.add_widget(self.mode_badge)

        self.status = Label(
            text="Connecting to Kraken, Yahoo 1m & CoinGecko...",
            font_size="11sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(22),
            halign="left",
            valign="middle"
        )
        self.status.bind(width=lambda inst, w: setattr(inst, "text_size", (w - dp(6), None)))

        # =================================
        # SCREEN MANAGER (4 STREAMLINED TABS)
        # =================================

        self.screens = ScreenManager()
        self.screens.bind(current=self._on_screen_changed)

        key_loaded = bool(load_gemini_api_key())
        k_key, k_sec = load_kraken_credentials()
        kraken_ready = bool(k_key and k_sec)
        a_key, a_sec = load_alpaca_credentials()
        alpaca_ready = bool(a_key and a_sec)
        cli_found = bool(find_alpaca_cli_binary())

        # =================================
        # TAB 1: TRADE (PORTFOLIO + ORDER DESK + AI ADVISOR)
        # =================================

        dashboard = Screen(name="dashboard")
        dash_scroll = ScrollView()
        dash_content = BoxLayout(
            orientation="vertical",
            spacing=dp(10),
            padding=dp(4),
            size_hint_y=None
        )
        dash_content.bind(minimum_height=dash_content.setter("height"))

        # Compact live status strip (replaces old Home menu screen)
        status_strip = BoxLayout(
            orientation="horizontal",
            padding=[dp(12), dp(6)],
            spacing=dp(6),
            size_hint_y=None,
            height=dp(36)
        )
        status_strip.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        self.key_status_label = Label(
            text=(
                f"AI: {'ON' if key_loaded else 'KEY?'}  •  "
                f"Kraken: {'OK' if kraken_ready else 'OFF'}  •  "
                f"Alpaca: {'OK' if alpaca_ready else 'OFF'}{' (CLI)' if cli_found else ''}"
            ),
            font_size="10.5sp",
            bold=True,
            color=THEME["green"] if key_loaded else THEME["amber"],
            halign="left",
            valign="middle"
        )
        self.key_status_label.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        quick_sys_btn = Button(
            text="KEYS",
            font_size="9.5sp",
            bold=True,
            size_hint_x=None,
            width=dp(56)
        )
        style_button(quick_sys_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(7))
        quick_sys_btn.bind(on_release=lambda inst: self.open_system_subview("settings"))

        status_strip.add_widget(self.key_status_label)
        status_strip.add_widget(quick_sys_btn)
        dash_content.add_widget(status_strip)

        manager_box = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            padding=dp(10),
            size_hint_y=None
        )
        manager_box.bind(minimum_height=manager_box.setter("height"))
        manager_box.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        mgr_title = Label(
            text="MARKET ORDER + TRAILING STOP DESK",
            font_size="12sp",
            bold=True,
            color=THEME["text_primary"],
            size_hint_y=None,
            height=dp(22),
            halign="left"
        )
        mgr_title.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        manager_box.add_widget(mgr_title)

        preset_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(30)
        )
        for p_sym in QUICK_PRESETS:
            p_btn = Button(text=f"+{p_sym}", font_size="10sp", bold=True)
            style_button(p_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(7))
            p_btn.bind(on_release=lambda inst, s=p_sym: self.add_coin_to_portfolio(s))
            preset_row.add_widget(p_btn)

        self.sort_button = Button(
            text=f"SORT: {SORT_MODES[self.sort_index]}",
            font_size="9sp",
            bold=True,
            size_hint_x=1.35
        )
        style_button(self.sort_button, fill_color=THEME["purple_dark"], radius=dp(7))
        self.sort_button.bind(on_release=self.cycle_sort_mode)
        preset_row.add_widget(self.sort_button)
        manager_box.add_widget(preset_row)

        input_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(5),
            size_hint_y=None,
            height=dp(42)
        )
        self.symbol_input = TextInput(
            hint_text="Ticker (AAPL, BTC)",
            multiline=False,
            font_size="13sp",
            size_hint_x=0.38
        )
        style_input(self.symbol_input)

        self.amount_input = TextInput(
            hint_text="USD",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.20
        )
        style_input(self.amount_input)

        self.quick_units_input = TextInput(
            hint_text="Units",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.20
        )
        style_input(self.quick_units_input)

        self.quick_trail_input = TextInput(
            text=str(self.settings.get("trailing_stop_pct", 2.0)),
            hint_text="Trail%",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.22
        )
        style_input(self.quick_trail_input)

        input_row.add_widget(self.symbol_input)
        input_row.add_widget(self.amount_input)
        input_row.add_widget(self.quick_units_input)
        input_row.add_widget(self.quick_trail_input)
        manager_box.add_widget(input_row)

        action_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(40)
        )
        add_coin_btn = Button(text="+ADD", font_size="10sp", bold=True)
        style_button(add_coin_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(8))
        add_coin_btn.bind(on_release=self.on_add_coin_press)

        buy_coin_btn = Button(text="BUY+TS", font_size="10sp", bold=True)
        style_button(buy_coin_btn, fill_color=THEME["green"], text_color=(0.04, 0.09, 0.08, 1), radius=dp(8))
        buy_coin_btn.bind(on_release=self.on_manual_buy_bar)

        sell_coin_btn = Button(text="MKT SELL", font_size="10sp", bold=True)
        style_button(sell_coin_btn, fill_color=THEME["red"], radius=dp(8))
        sell_coin_btn.bind(on_release=self.on_manual_sell_bar)

        trail_sell_btn = Button(text="TRAIL SELL", font_size="10sp", bold=True)
        style_button(trail_sell_btn, fill_color=THEME["amber"], text_color=(0.08, 0.07, 0.04, 1), radius=dp(8))
        trail_sell_btn.bind(on_release=self.on_manual_trail_sell_bar)

        ask_coin_btn = Button(text="ASK AI", font_size="10sp", bold=True)
        style_button(ask_coin_btn, fill_color=THEME["purple_primary"], radius=dp(8))
        ask_coin_btn.bind(on_release=self.on_ask_gemini_bar)

        action_row.add_widget(add_coin_btn)
        action_row.add_widget(buy_coin_btn)
        action_row.add_widget(sell_coin_btn)
        action_row.add_widget(trail_sell_btn)
        action_row.add_widget(ask_coin_btn)
        manager_box.add_widget(action_row)

        dash_content.add_widget(manager_box)

        # TRAILING STOP & EXIT RULES CARD
        exit_box = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            padding=dp(10),
            size_hint_y=None
        )
        exit_box.bind(minimum_height=exit_box.setter("height"))
        exit_box.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        exit_header_row = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(26),
            spacing=dp(5)
        )
        exit_title = Label(
            text="TRAILING STOP & EXIT RULES",
            font_size="11sp",
            bold=True,
            color=THEME["text_primary"],
            halign="left",
            valign="middle"
        )
        exit_title.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        trail_on = parse_bool_setting(self.settings.get("trailing_stop_enabled", True))
        self.trail_toggle_btn = Button(
            text="TRAIL: ON" if trail_on else "TRAIL: OFF",
            font_size="9sp",
            bold=True,
            size_hint_x=None,
            width=dp(86)
        )
        style_button(
            self.trail_toggle_btn,
            fill_color=THEME["amber"] if trail_on else THEME["bg_card_alt"],
            border_color=THEME["amber"] if trail_on else THEME["border_subtle"],
            text_color=(0.06, 0.06, 0.09, 1) if trail_on else THEME["text_primary"],
            radius=dp(7)
        )
        self.trail_toggle_btn.bind(on_release=self.toggle_trailing_stop_enabled)

        auto_sell_on = parse_bool_setting(self.settings.get("auto_sell_enabled", True))
        self.auto_sell_toggle_btn = Button(
            text="AUTO-SELL: ON" if auto_sell_on else "AUTO-SELL: OFF",
            font_size="9sp",
            bold=True,
            size_hint_x=None,
            width=dp(102)
        )
        style_button(
            self.auto_sell_toggle_btn,
            fill_color=THEME["green"] if auto_sell_on else THEME["bg_card_alt"],
            border_color=THEME["green"] if auto_sell_on else THEME["border_subtle"],
            text_color=(0.04, 0.09, 0.08, 1) if auto_sell_on else THEME["text_primary"],
            radius=dp(7)
        )
        self.auto_sell_toggle_btn.bind(on_release=self.toggle_auto_sell_enabled)

        exit_header_row.add_widget(exit_title)
        exit_header_row.add_widget(self.trail_toggle_btn)
        exit_header_row.add_widget(self.auto_sell_toggle_btn)
        exit_box.add_widget(exit_header_row)

        exit_fields_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(38)
        )
        ts_lbl = Label(
            text="Trail%:",
            font_size="10sp",
            bold=True,
            color=THEME["amber"],
            size_hint_x=None,
            width=dp(44),
            valign="middle"
        )
        self.trailing_stop_input = TextInput(
            text=str(self.settings.get("trailing_stop_pct", 2.0)),
            hint_text="Trail %",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.22
        )
        style_input(self.trailing_stop_input, radius=dp(7))

        sl_lbl = Label(
            text="Stop%:",
            font_size="10sp",
            bold=True,
            color=THEME["red"],
            size_hint_x=None,
            width=dp(44),
            valign="middle"
        )
        self.stop_loss_input = TextInput(
            text=str(self.settings.get("stop_loss_pct", 2.5)),
            hint_text="Stop %",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.22
        )
        style_input(self.stop_loss_input, radius=dp(7))

        tp_lbl = Label(
            text="TP%:",
            font_size="10sp",
            bold=True,
            color=THEME["green"],
            size_hint_x=None,
            width=dp(34),
            valign="middle"
        )
        self.auto_sell_pct_input = TextInput(
            text=str(self.settings.get("auto_sell_target_pct", 4.0)),
            hint_text="TP %",
            multiline=False,
            input_filter="float",
            font_size="12sp",
            size_hint_x=0.22
        )
        style_input(self.auto_sell_pct_input, radius=dp(7))

        save_exit_btn = Button(
            text="APPLY",
            font_size="10sp",
            bold=True,
            size_hint_x=0.34
        )
        style_button(save_exit_btn, fill_color=THEME["purple_dark"], radius=dp(7))
        save_exit_btn.bind(on_release=self.apply_stop_and_autosell_rules)

        exit_fields_row.add_widget(ts_lbl)
        exit_fields_row.add_widget(self.trailing_stop_input)
        exit_fields_row.add_widget(sl_lbl)
        exit_fields_row.add_widget(self.stop_loss_input)
        exit_fields_row.add_widget(tp_lbl)
        exit_fields_row.add_widget(self.auto_sell_pct_input)
        exit_fields_row.add_widget(save_exit_btn)
        exit_box.add_widget(exit_fields_row)

        self.exit_rules_status = Label(
            text=self._format_exit_rules_summary(),
            font_size="10sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(18),
            halign="left",
            valign="middle"
        )
        self.exit_rules_status.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        exit_box.add_widget(self.exit_rules_status)

        dash_content.add_widget(exit_box)

        self.individual_ai_label = self.make_card_label(
            "GEMINI R:R ADVISOR\n"
            "Enter a stock or coin ticker (e.g. AAPL, NVDA, BTC) and tap ASK AI "
            "to inspect risk %, reward %, R:R ratio, and trade sizing."
        )
        dash_content.add_widget(self.individual_ai_label)

        self.coins_container = BoxLayout(
            orientation="vertical",
            spacing=dp(8),
            size_hint_y=None
        )
        self.coins_container.bind(minimum_height=self.coins_container.setter("height"))
        dash_content.add_widget(self.coins_container)

        self.account_label = self.make_card_label("PORTFOLIO\nLoading...")
        self.strategy_label = self.make_card_label("GEMINI AI ENGINE\nReady")
        self.chart = PortfolioChart(size_hint_y=None, height=dp(170))

        dash_content.add_widget(self.account_label)
        dash_content.add_widget(self.strategy_label)
        dash_content.add_widget(self.make_section_label("PORTFOLIO VALUE CURVE"))
        dash_content.add_widget(self.chart)

        dash_scroll.add_widget(dash_content)
        dashboard.add_widget(dash_scroll)

        # =================================
        # TAB 2: INVEST (5M HOLDINGS + PERFORMANCE & ORDER HISTORY)
        # =================================

        perf_scroll = ScrollView()
        perf_content = BoxLayout(
            orientation="vertical",
            spacing=dp(10),
            padding=dp(6),
            size_hint_y=None
        )
        perf_content.bind(minimum_height=perf_content.setter("height"))

        export_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(6),
            size_hint_y=None,
            height=dp(40)
        )
        export_csv_btn = Button(text="EXPORT CSV", font_size="11sp", bold=True)
        style_button(export_csv_btn, fill_color=THEME["purple_dark"], radius=dp(9))
        export_csv_btn.bind(on_press=self.on_export_csv)

        backup_snap_btn = Button(text="BACKUP SNAPSHOT", font_size="11sp", bold=True)
        style_button(backup_snap_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(9))
        backup_snap_btn.bind(on_press=self.on_backup_snapshot)

        export_row.add_widget(export_csv_btn)
        export_row.add_widget(backup_snap_btn)
        perf_content.add_widget(export_row)

        self.performance_label = self.make_card_label("PERFORMANCE\nWaiting for account data...")
        self.trade_label = self.make_card_label("RECENT TRADES\nNo trades yet.")
        self.history_label = self.make_card_label("No trades yet.")

        perf_content.add_widget(self.make_section_label("ACCOUNT PERFORMANCE"))
        perf_content.add_widget(self.performance_label)
        perf_content.add_widget(self.make_section_label("RECENT FILLS"))
        perf_content.add_widget(self.trade_label)
        perf_content.add_widget(self.make_section_label("FULL ORDER & FILL LOG"))
        perf_content.add_widget(self.history_label)

        perf_scroll.add_widget(perf_content)

        self.investments_screen = InvestmentsScreen(
            get_state=lambda: (portfolio, entry_prices, self.prices),
            on_prices_updated=self._on_investments_5m_prices,
            perf_widget=perf_scroll,
            name="investments"
        )

        # =================================
        # TAB 3: DISCOVER (SEPARATE STOCKS | CRYPTO | MARKET SCREENER)
        # =================================

        discover_screen = Screen(name="discover")
        discover_root = BoxLayout(orientation="vertical", spacing=dp(8), padding=[dp(2), dp(2)])

        # Clean 3-pill sub-switcher keeping Stocks, Crypto & Screener strictly separate
        disc_sub_bar = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(36),
            spacing=dp(5),
            padding=[dp(4), dp(4)]
        )
        disc_sub_bar.bind(pos=self._draw_dock_bg, size=self._draw_dock_bg)

        for key, label_txt in (("stocks", "STOCKS"), ("crypto", "CRYPTO"), ("screener", "SCREENER")):
            b = Button(text=label_txt, font_size="10sp", bold=True)
            self.discover_sub_btns[key] = b
            b.bind(on_release=lambda inst, k=key: self.set_discover_subview(k))
            disc_sub_bar.add_widget(b)

        discover_root.add_widget(disc_sub_bar)

        self.discover_sm = ScreenManager()

        # Shared search & sync strip inside Stocks & Crypto explore views
        self.explore_search_input = TextInput(
            hint_text="Filter ticker, name, or sector...",
            multiline=False,
            font_size="13sp",
            size_hint_x=0.68
        )
        style_input(self.explore_search_input, radius=dp(8))
        self.explore_search_input.bind(text=lambda inst, val: self.render_explore_sections())

        self.explore_sync_btn = Button(
            text="SYNC PRICES",
            font_size="10sp",
            bold=True,
            size_hint_x=0.32
        )
        style_button(self.explore_sync_btn, fill_color=THEME["purple_primary"], radius=dp(8))
        self.explore_sync_btn.bind(on_release=self.on_refresh_explore_prices)

        self.explore_search_bar = BoxLayout(
            orientation="horizontal",
            spacing=dp(6),
            size_hint_y=None,
            height=dp(40)
        )
        self.explore_search_bar.add_widget(self.explore_search_input)
        self.explore_search_bar.add_widget(self.explore_sync_btn)

        self.explore_status_label = Label(
            text="Browse Stocks & Crypto separately. Tap +ADD, BUY+TS, or AI.",
            font_size="10sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(22),
            halign="left",
            valign="middle"
        )
        self.explore_status_label.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        # Sub-screen 3A: STOCKS (Equities & ETFs only)
        disc_stocks_scr = Screen(name="stocks")
        stocks_scroll = ScrollView()
        self.disc_stocks_content = BoxLayout(
            orientation="vertical",
            spacing=dp(8),
            padding=dp(4),
            size_hint_y=None
        )
        self.disc_stocks_content.bind(minimum_height=self.disc_stocks_content.setter("height"))

        stocks_section_card = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            padding=dp(10),
            size_hint_y=None
        )
        stocks_section_card.bind(minimum_height=stocks_section_card.setter("height"))
        stocks_section_card.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        stocks_hdr = Label(
            text="EQUITIES & ETFS  (ALPACA / YAHOO 1M)",
            font_size="12.5sp",
            bold=True,
            color=THEME["cyan"],
            size_hint_y=None,
            height=dp(24),
            halign="left",
            valign="middle"
        )
        stocks_hdr.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        stocks_section_card.add_widget(stocks_hdr)

        stock_cat_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(30)
        )
        for cat in EXPLORE_STOCK_CATEGORIES:
            short_lbl = cat.replace("FINANCE & BLUE CHIP", "BLUE CHIP").replace("CONSUMER & ENERGY", "CONS/ENG")
            c_btn = Button(text=short_lbl, font_size="9sp", bold=True)
            self.explore_stock_cat_btns[cat] = c_btn
            c_btn.bind(on_release=lambda inst, c=cat: self.set_explore_stock_category(c))
            stock_cat_row.add_widget(c_btn)
        stocks_section_card.add_widget(stock_cat_row)

        self.explore_stocks_list = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            size_hint_y=None
        )
        self.explore_stocks_list.bind(minimum_height=self.explore_stocks_list.setter("height"))
        stocks_section_card.add_widget(self.explore_stocks_list)

        self.disc_stocks_content.add_widget(self.explore_search_bar)
        self.disc_stocks_content.add_widget(self.explore_status_label)
        self.disc_stocks_content.add_widget(stocks_section_card)
        stocks_scroll.add_widget(self.disc_stocks_content)
        disc_stocks_scr.add_widget(stocks_scroll)

        # Sub-screen 3B: CRYPTO (Cryptocurrencies only)
        disc_crypto_scr = Screen(name="crypto")
        crypto_scroll = ScrollView()
        self.disc_crypto_content = BoxLayout(
            orientation="vertical",
            spacing=dp(8),
            padding=dp(4),
            size_hint_y=None
        )
        self.disc_crypto_content.bind(minimum_height=self.disc_crypto_content.setter("height"))

        crypto_section_card = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            padding=dp(10),
            size_hint_y=None
        )
        crypto_section_card.bind(minimum_height=crypto_section_card.setter("height"))
        crypto_section_card.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

        crypto_hdr = Label(
            text="CRYPTOCURRENCIES  (KRAKEN / COINGECKO)",
            font_size="12.5sp",
            bold=True,
            color=THEME["purple_primary"],
            size_hint_y=None,
            height=dp(24),
            halign="left",
            valign="middle"
        )
        crypto_hdr.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        crypto_section_card.add_widget(crypto_hdr)

        crypto_cat_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(4),
            size_hint_y=None,
            height=dp(30)
        )
        for cat in EXPLORE_CRYPTO_CATEGORIES:
            short_lbl = cat.replace("MEME & HIGH BETA", "MEME/BETA").replace("DEFI & INFRA", "DEFI")
            c_btn = Button(text=short_lbl, font_size="9sp", bold=True)
            self.explore_crypto_cat_btns[cat] = c_btn
            c_btn.bind(on_release=lambda inst, c=cat: self.set_explore_crypto_category(c))
            crypto_cat_row.add_widget(c_btn)
        crypto_section_card.add_widget(crypto_cat_row)

        self.explore_crypto_list = BoxLayout(
            orientation="vertical",
            spacing=dp(6),
            size_hint_y=None
        )
        self.explore_crypto_list.bind(minimum_height=self.explore_crypto_list.setter("height"))
        crypto_section_card.add_widget(self.explore_crypto_list)

        self.disc_crypto_content.add_widget(crypto_section_card)
        crypto_scroll.add_widget(self.disc_crypto_content)
        disc_crypto_scr.add_widget(crypto_scroll)

        # Sub-screen 3C: SCREENER (All 4 Live Market Charts + AI Scan)
        disc_screener_scr = Screen(name="screener")
        charts_scroll = ScrollView()
        charts_content = BoxLayout(
            orientation="vertical",
            spacing=dp(10),
            padding=dp(4),
            size_hint_y=None
        )
        charts_content.bind(minimum_height=charts_content.setter("height"))

        chart_actions = BoxLayout(
            orientation="horizontal",
            spacing=dp(6),
            size_hint_y=None,
            height=dp(40)
        )
        refresh_charts_btn = Button(text="REFRESH CHARTS", font_size="11sp", bold=True)
        style_button(refresh_charts_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(8))
        refresh_charts_btn.bind(on_press=self.manual_refresh_charts)

        self.scan_potential_btn = Button(text="AI SCAN TOP 10", font_size="11sp", bold=True)
        style_button(self.scan_potential_btn, fill_color=THEME["purple_primary"], radius=dp(8))
        self.scan_potential_btn.bind(on_press=self.run_potential_ai_scan)

        chart_actions.add_widget(refresh_charts_btn)
        chart_actions.add_widget(self.scan_potential_btn)
        charts_content.add_widget(chart_actions)

        self.charts_status_label = Label(
            text="Loading Top 10, Gainers, Losers & Momentum Score...",
            font_size="11sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(22),
            halign="left"
        )
        self.charts_status_label.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
        charts_content.add_widget(self.charts_status_label)

        self.charts_ai_label = self.make_card_label(
            "GEMINI MARKET SCREENER\n"
            "Tap 'AI' next to any coin below for an individual setup, or tap 'AI SCAN TOP 10'."
        )
        charts_content.add_widget(self.charts_ai_label)

        self.top10_chart = MarketBarChart(
            title_text="TOP 10 BY MARKET CAP",
            subtitle_text="Tap + to add to portfolio  •  Tap AI for Gemini setup",
            bar_color=THEME["purple_primary"],
            on_add=self.add_coin_to_portfolio,
            on_ai=self.ask_gemini_single_coin
        )
        self.gainers_chart = MarketBarChart(
            title_text="TOP 5 GAINERS (24H)",
            subtitle_text="Strongest 24h movers in Top 100 (non-stablecoin)",
            bar_color=THEME["green"],
            on_add=self.add_coin_to_portfolio,
            on_ai=self.ask_gemini_single_coin
        )
        self.losers_chart = MarketBarChart(
            title_text="TOP 5 LOSERS (24H)",
            subtitle_text="Steepest 24h pullbacks in Top 100 (non-stablecoin)",
            bar_color=THEME["red"],
            on_add=self.add_coin_to_portfolio,
            on_ai=self.ask_gemini_single_coin
        )
        self.potential_chart = MarketBarChart(
            title_text="TOP 10 MOMENTUM & LIQUIDITY SCORE",
            subtitle_text="Score 0-100: Vol/MCap + 24h/7d momentum + ATH room",
            bar_color=THEME["amber"],
            on_add=self.add_coin_to_portfolio,
            on_ai=self.ask_gemini_single_coin
        )

        charts_content.add_widget(self.top10_chart)
        charts_content.add_widget(self.gainers_chart)
        charts_content.add_widget(self.losers_chart)
        charts_content.add_widget(self.potential_chart)

        charts_scroll.add_widget(charts_content)
        disc_screener_scr.add_widget(charts_scroll)

        self.discover_sm.add_widget(disc_stocks_scr)
        self.discover_sm.add_widget(disc_crypto_scr)
        self.discover_sm.add_widget(disc_screener_scr)
        self.discover_sm.current = "stocks"

        discover_root.add_widget(self.discover_sm)
        discover_screen.add_widget(discover_root)

        # =================================
        # TAB 4: SYSTEM (SETTINGS & API KEYS | ALPACA CLI)
        # =================================

        system_screen = Screen(name="system")
        system_root = BoxLayout(orientation="vertical", spacing=dp(8), padding=[dp(2), dp(2)])

        sys_sub_bar = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(36),
            spacing=dp(6),
            padding=[dp(4), dp(4)]
        )
        sys_sub_bar.bind(pos=self._draw_dock_bg, size=self._draw_dock_bg)

        for key, label_txt in (("settings", "SETTINGS & KEYS"), ("cli", "ALPACA CLI")):
            b = Button(text=label_txt, font_size="10.5sp", bold=True)
            self.system_sub_btns[key] = b
            b.bind(on_release=lambda inst, k=key: self.set_system_subview(k))
            sys_sub_bar.add_widget(b)

        system_root.add_widget(sys_sub_bar)

        self.system_sm = ScreenManager()

        # Sub-screen 4A: SETTINGS & API KEYS
        sys_settings_scr = Screen(name="settings")
        settings_scroll = ScrollView()
        settings_layout = BoxLayout(
            orientation="vertical",
            padding=dp(8),
            spacing=dp(8),
            size_hint_y=None
        )
        settings_layout.bind(minimum_height=settings_layout.setter("height"))

        settings_layout.add_widget(self.make_section_label("API CREDENTIALS (secrets.json)"))

        settings_layout.add_widget(self.make_field_label("Gemini API Key"))
        api_row = BoxLayout(
            orientation="horizontal",
            spacing=dp(6),
            size_hint_y=None,
            height=dp(44)
        )
        self.api_key_input = TextInput(
            text=load_gemini_api_key(),
            hint_text="Paste AIza... key here",
            multiline=False,
            password=True,
            font_size="14sp"
        )
        style_input(self.api_key_input)

        self.toggle_key_btn = Button(
            text="SHOW",
            size_hint_x=None,
            width=dp(72),
            font_size="11sp",
            bold=True
        )
        style_button(self.toggle_key_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(8))
        self.toggle_key_btn.bind(on_press=self.toggle_api_key_visibility)
        api_row.add_widget(self.api_key_input)
        api_row.add_widget(self.toggle_key_btn)
        settings_layout.add_widget(api_row)

        settings_layout.add_widget(self.make_field_label("Kraken API Key (withdrawals disabled)"))
        self.kraken_key_input = TextInput(
            text=k_key,
            hint_text="Kraken API Key",
            multiline=False,
            password=True,
            size_hint_y=None,
            height=dp(44),
            font_size="14sp"
        )
        style_input(self.kraken_key_input)
        settings_layout.add_widget(self.kraken_key_input)

        settings_layout.add_widget(self.make_field_label("Kraken Private Secret"))
        self.kraken_secret_input = TextInput(
            text=k_sec,
            hint_text="Kraken Private Secret",
            multiline=False,
            password=True,
            size_hint_y=None,
            height=dp(44),
            font_size="14sp"
        )
        style_input(self.kraken_secret_input)
        settings_layout.add_widget(self.kraken_secret_input)

        settings_layout.add_widget(self.make_field_label("Alpaca API Key (ALPACA_API_KEY)"))
        self.alpaca_key_input = TextInput(
            text=a_key,
            hint_text="Alpaca API Key ID",
            multiline=False,
            password=True,
            size_hint_y=None,
            height=dp(44),
            font_size="14sp"
        )
        style_input(self.alpaca_key_input)
        settings_layout.add_widget(self.alpaca_key_input)

        settings_layout.add_widget(self.make_field_label("Alpaca API Secret (ALPACA_SECRET_KEY)"))
        self.alpaca_secret_input = TextInput(
            text=a_sec,
            hint_text="Alpaca API Secret Key",
            multiline=False,
            password=True,
            size_hint_y=None,
            height=dp(44),
            font_size="14sp"
        )
        style_input(self.alpaca_secret_input)
        settings_layout.add_widget(self.alpaca_secret_input)

        save_key_button = Button(
            text="SAVE API KEYS",
            font_size="12sp",
            bold=True,
            size_hint_y=None,
            height=dp(44)
        )
        style_button(save_key_button, fill_color=THEME["purple_dark"], radius=dp(9))
        save_key_button.bind(on_press=self.save_api_key_only)
        settings_layout.add_widget(save_key_button)

        def add_setting(label_text, key, input_filter="float"):
            settings_layout.add_widget(self.make_field_label(label_text))
            field = TextInput(
                text=str(self.settings[key]),
                multiline=False,
                input_filter=input_filter,
                size_hint_y=None,
                height=dp(44),
                font_size="15sp"
            )
            style_input(field)
            self.setting_inputs[key] = field
            settings_layout.add_widget(field)

        settings_layout.add_widget(self.make_section_label("TRAILING STOP %, STOP-LOSS & AUTO-SELL"))
        add_setting("Auto-attach Trailing Stop on Market Buys (true/false)", "trailing_stop_enabled", None)
        add_setting("Default Trailing Stop (% below HWM, e.g. 2.0)", "trailing_stop_pct", "float")
        add_setting("Default Fixed Stop-Loss (% below entry, e.g. 2.5)", "stop_loss_pct", "float")
        add_setting("Auto-Sell enabled (true or false)", "auto_sell_enabled", None)
        add_setting("Auto-Sell target profit (% above entry, 0 = off)", "auto_sell_target_pct", "float")
        add_setting("Minimum Reward/Risk ratio (e.g. 1.35)", "min_rr_ratio", "float")
        add_setting("Account risk per trade (% equity, e.g. 2.0)", "risk_per_trade_pct", "float")
        add_setting("Minimum confidence (0.0 to 1.0)", "min_confidence", "float")
        add_setting("Candle timeframe (1,5,15,30,60,240,1440)", "candle_interval", "int")
        add_setting("AI decision interval (minutes)", "ai_interval_minutes", "int")
        add_setting("Gemini model ID", "gemini_model", None)
        add_setting("Thinking level (LOW, MEDIUM, HIGH)", "thinking_level", None)

        settings_layout.add_widget(self.make_section_label("ALPACA CLI, EXECUTION & GUARDRAILS"))
        add_setting("Live broker trading (true or false)", "live_trading", None)
        add_setting("Alpaca paper mode (true or false)", "alpaca_paper", None)
        add_setting("Use alpacahq/cli binary when available (true or false)", "use_alpaca_cli", None)
        add_setting("Android push alerts (true or false)", "push_alerts", None)
        add_setting("Trading fee (%)", "fee_percent", "float")
        add_setting("Max buy per trade ($)", "max_buy_trade", "float")
        add_setting("Max sell per trade ($)", "max_sell_trade", "float")
        add_setting("Daily loss limit ($)", "daily_loss_limit", "float")

        save_settings_button = Button(
            text="SAVE SETTINGS",
            font_size="13sp",
            bold=True,
            size_hint_y=None,
            height=dp(48)
        )
        style_button(save_settings_button, fill_color=THEME["purple_primary"], radius=dp(10))
        save_settings_button.bind(on_press=self.save_settings)
        settings_layout.add_widget(save_settings_button)

        settings_scroll.add_widget(settings_layout)
        sys_settings_scr.add_widget(settings_scroll)

        # Sub-screen 4B: ALPACA CLI
        sys_cli_scr = Screen(name="cli")
        cli_scroll = ScrollView()
        cli_layout = BoxLayout(
            orientation="vertical",
            padding=dp(8),
            spacing=dp(8),
            size_hint_y=None
        )
        cli_layout.bind(minimum_height=cli_layout.setter("height"))

        cli_layout.add_widget(self.make_section_label("ALPACA CLI (github.com/alpacahq/cli)"))

        cli_quick_1 = BoxLayout(orientation="horizontal", spacing=dp(5), size_hint_y=None, height=dp(38))
        for label_txt, cmd_list in [
            ("DOCTOR", ["doctor"]),
            ("ACCOUNT", ["account", "get"]),
            ("POSITIONS", ["position", "list"]),
            ("CLOCK", ["clock"]),
        ]:
            b = Button(text=label_txt, font_size="10sp", bold=True)
            style_button(b, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(8))
            b.bind(on_release=lambda inst, c=cmd_list: self.run_alpaca_cli_async(c))
            cli_quick_1.add_widget(b)
        cli_layout.add_widget(cli_quick_1)

        cli_order_row = BoxLayout(orientation="horizontal", spacing=dp(5), size_hint_y=None, height=dp(40))
        self.cli_sym_input = TextInput(
            text="AAPL",
            hint_text="Symbol",
            multiline=False,
            font_size="13sp",
            size_hint_x=0.28
        )
        style_input(self.cli_sym_input, radius=dp(8))

        self.cli_qty_input = TextInput(
            text="1",
            hint_text="Qty",
            multiline=False,
            input_filter="float",
            font_size="13sp",
            size_hint_x=0.22
        )
        style_input(self.cli_qty_input, radius=dp(8))

        cli_buy_btn = Button(text="CLI BUY", font_size="10sp", bold=True, size_hint_x=0.25)
        style_button(cli_buy_btn, fill_color=THEME["green"], text_color=(0.04, 0.09, 0.08, 1), radius=dp(8))
        cli_buy_btn.bind(on_release=lambda inst: self.on_cli_order_press("buy"))

        cli_sell_btn = Button(text="CLI SELL", font_size="10sp", bold=True, size_hint_x=0.25)
        style_button(cli_sell_btn, fill_color=THEME["red"], radius=dp(8))
        cli_sell_btn.bind(on_release=lambda inst: self.on_cli_order_press("sell"))

        cli_order_row.add_widget(self.cli_sym_input)
        cli_order_row.add_widget(self.cli_qty_input)
        cli_order_row.add_widget(cli_buy_btn)
        cli_order_row.add_widget(cli_sell_btn)
        cli_layout.add_widget(cli_order_row)

        cli_custom_row = BoxLayout(orientation="horizontal", spacing=dp(5), size_hint_y=None, height=dp(40))
        self.cli_cmd_input = TextInput(
            hint_text="Args (e.g. order list --status open)",
            multiline=False,
            font_size="12sp"
        )
        style_input(self.cli_cmd_input, radius=dp(8))
        run_cli_btn = Button(text="RUN", font_size="10sp", bold=True, size_hint_x=None, width=dp(64))
        style_button(run_cli_btn, fill_color=THEME["purple_primary"], radius=dp(8))
        run_cli_btn.bind(on_release=self.on_run_custom_cli)

        cli_custom_row.add_widget(self.cli_cmd_input)
        cli_custom_row.add_widget(run_cli_btn)
        cli_layout.add_widget(cli_custom_row)

        self.cli_output_label = self.make_card_label(
            "ALPACA CLI OUTPUT\n"
            "Uses `alpaca` binary when installed with ALPACA_API_KEY, ALPACA_SECRET_KEY, and ALPACA_LIVE_TRADE.\n"
            "If `alpaca` is not installed, CLI order buttons fall back to Alpaca's Trading API."
        )
        cli_layout.add_widget(self.cli_output_label)

        cli_scroll.add_widget(cli_layout)
        sys_cli_scr.add_widget(cli_scroll)

        self.system_sm.add_widget(sys_settings_scr)
        self.system_sm.add_widget(sys_cli_scr)
        self.system_sm.current = "settings"

        system_root.add_widget(self.system_sm)
        system_screen.add_widget(system_root)

        # =================================
        # REGISTER THE 4 STREAMLINED TABS
        # =================================

        self.screens.add_widget(dashboard)
        self.screens.add_widget(self.investments_screen)
        self.screens.add_widget(discover_screen)
        self.screens.add_widget(system_screen)
        self.screens.current = "dashboard"

        # =================================
        # COMPACT EXECUTION CONTROLS BAR
        # =================================

        controls = BoxLayout(
            spacing=dp(6),
            size_hint_y=None,
            height=dp(38)
        )

        self.sim_button = Button(text="AUTO: OFF", font_size="10.5sp", bold=True)
        style_button(self.sim_button, fill_color=THEME["purple_primary"], radius=dp(9))
        self.sim_button.bind(on_press=self.toggle_sim)

        self.ai_button = Button(text="RUN AI", font_size="10.5sp", bold=True)
        style_button(self.ai_button, fill_color=THEME["bg_card_alt"], border_color=THEME["purple_primary"], radius=dp(9))
        self.ai_button.bind(on_press=self.manual_ai_run)

        refresh_button = Button(text="SYNC", font_size="10.5sp", bold=True)
        style_button(refresh_button, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(9))
        refresh_button.bind(on_press=self.manual_refresh)

        self.stop_button = Button(text="KILL", font_size="10.5sp", bold=True)
        style_button(self.stop_button, fill_color=THEME["red"], radius=dp(9))
        self.stop_button.bind(on_press=self.emergency_stop)

        controls.add_widget(self.sim_button)
        controls.add_widget(self.ai_button)
        controls.add_widget(refresh_button)
        controls.add_widget(self.stop_button)

        # =================================
        # SPACIOUS 4-TAB BOTTOM DOCK
        # =================================

        nav = BoxLayout(
            spacing=dp(6),
            padding=[dp(6), dp(5)],
            size_hint_y=None,
            height=dp(48)
        )
        nav.bind(pos=self._draw_dock_bg, size=self._draw_dock_bg)

        navigation_items = [
            ("TRADE", "dashboard"),
            ("INVEST", "investments"),
            ("DISCOVER", "discover"),
            ("SYSTEM", "system")
        ]

        for button_text, screen_name in navigation_items:
            btn = Button(text=button_text, font_size="11sp", bold=True)
            self.nav_buttons[screen_name] = btn
            btn.bind(
                on_press=lambda instance, s=screen_name:
                setattr(self.screens, "current", s)
            )
            nav.add_widget(btn)

        self._refresh_nav_styles()
        self._refresh_discover_sub_styles()
        self._refresh_system_sub_styles()

        # =================================
        # ROOT LAYOUT
        # =================================

        root.add_widget(header_bar)
        root.add_widget(self.status)
        root.add_widget(self.screens)
        root.add_widget(controls)
        root.add_widget(nav)

        self._refresh_mode_badge()
        self._refresh_kill_button()
        self._refresh_explore_category_styles()
        self.render_explore_sections()
        self.render_coin_cards()

        self.refresh_event = Clock.schedule_interval(
            self.refresh_prices,
            REFRESH_SECONDS
        )
        self.charts_event = Clock.schedule_interval(
            self.refresh_market_charts,
            CHARTS_REFRESH_SECONDS
        )
        self.investments_5m_event = Clock.schedule_interval(
            self.auto_refresh_investments_5m,
            INVESTMENTS_REFRESH_SECONDS
        )
        self.investments_tick_event = Clock.schedule_interval(
            self._tick_investments_countdown,
            1
        )

        Clock.schedule_once(self.refresh_prices, 1)
        Clock.schedule_once(self.refresh_market_charts, 2)
        Clock.schedule_once(self.auto_refresh_investments_5m, 3)

        return root

    # =================================
    # EXPLORE PAGE (SEPARATE STOCKS & CRYPTO)
    # =================================

    def set_explore_stock_category(self, category):
        self.explore_stock_cat = category
        self._refresh_explore_category_styles()
        self.render_explore_sections()

    def set_explore_crypto_category(self, category):
        self.explore_crypto_cat = category
        self._refresh_explore_category_styles()
        self.render_explore_sections()

    def _refresh_explore_category_styles(self):
        for cat, btn in self.explore_stock_cat_btns.items():
            active = (cat == self.explore_stock_cat)
            style_button(
                btn,
                fill_color=THEME["cyan"] if active else THEME["bg_card_alt"],
                border_color=THEME["cyan"] if active else THEME["border_subtle"],
                text_color=(0.05, 0.06, 0.09, 1) if active else THEME["text_secondary"],
                radius=dp(6)
            )
        for cat, btn in self.explore_crypto_cat_btns.items():
            active = (cat == self.explore_crypto_cat)
            style_button(
                btn,
                fill_color=THEME["purple_primary"] if active else THEME["bg_card_alt"],
                border_color=THEME["purple_primary"] if active else THEME["border_subtle"],
                text_color=THEME["text_primary"] if active else THEME["text_secondary"],
                radius=dp(6)
            )

    def _get_explore_quote(self, symbol):
        if symbol in self.prices:
            return self.prices[symbol]
        if symbol in self.explore_prices:
            return self.explore_prices[symbol]
        return None

    def _draw_explore_row_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_input"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(7)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(7)),
                width=dp(0.8)
            )

    def _build_explore_item_row(self, item, accent_color):
        sym = item["symbol"]
        quote = self._get_explore_quote(sym)
        in_port = sym in tracked_coins

        row = BoxLayout(
            orientation="horizontal",
            size_hint_y=None,
            height=dp(44),
            padding=[dp(8), dp(4)],
            spacing=dp(4)
        )
        row.bind(pos=self._draw_explore_row_bg, size=self._draw_explore_row_bg)

        if quote:
            px_str = format_price(quote["price"])
            chg = float(quote.get("change", 0.0))
            sub_line = f"{item['name']}  •  {px_str} ({chg:+.2f}%)"
        else:
            sub_line = f"{item['name']}  •  {item['note']}"

        text_col = BoxLayout(orientation="vertical", size_hint_x=0.54)
        top_lbl = Label(
            text=f"{sym}  [{item['category']}]" + ("  • TRACKED" if in_port else ""),
            font_size="11sp",
            bold=True,
            color=accent_color if not in_port else THEME["green"],
            halign="left",
            valign="middle",
            shorten=True
        )
        top_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        bot_lbl = Label(
            text=sub_line,
            font_size="10sp",
            color=THEME["text_secondary"],
            halign="left",
            valign="middle",
            shorten=True
        )
        bot_lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))

        text_col.add_widget(top_lbl)
        text_col.add_widget(bot_lbl)
        row.add_widget(text_col)

        add_btn = Button(
            text="ADDED" if in_port else "+ ADD",
            font_size="9sp",
            bold=True,
            size_hint_x=0.15
        )
        style_button(
            add_btn,
            fill_color=THEME["bg_card_alt"] if in_port else THEME["green"],
            border_color=THEME["green"],
            radius=dp(6)
        )
        add_btn.bind(on_release=lambda inst, s=sym: self.on_explore_add(s))

        buy_ts_btn = Button(
            text="BUY+TS",
            font_size="9sp",
            bold=True,
            size_hint_x=0.18
        )
        style_button(buy_ts_btn, fill_color=THEME["purple_dark"], radius=dp(6))
        buy_ts_btn.bind(on_release=lambda inst, s=sym: self.on_explore_buy_with_trail(s))

        ai_btn = Button(
            text="AI",
            font_size="9sp",
            bold=True,
            size_hint_x=0.13
        )
        style_button(ai_btn, fill_color=THEME["purple_primary"], radius=dp(6))
        ai_btn.bind(on_release=lambda inst, s=sym: self.on_explore_ai(s))

        row.add_widget(add_btn)
        row.add_widget(buy_ts_btn)
        row.add_widget(ai_btn)
        return row

    def render_explore_sections(self):
        if not hasattr(self, "explore_stocks_list") or not hasattr(self, "explore_crypto_list"):
            return

        q = self.explore_search_input.text.strip().lower() if hasattr(self, "explore_search_input") else ""

        # 1. Stocks & ETFs Section (strictly separate)
        self.explore_stocks_list.clear_widgets()
        filtered_stocks = [
            item for item in EXPLORE_STOCKS_CATALOG
            if (self.explore_stock_cat == "ALL" or item["category"] == self.explore_stock_cat)
            and (
                not q
                or q in item["symbol"].lower()
                or q in item["name"].lower()
                or q in item["category"].lower()
                or q in item["note"].lower()
            )
        ]
        if not filtered_stocks:
            empty_s = Label(
                text="No matching stocks in this category.",
                font_size="11sp",
                color=THEME["text_secondary"],
                size_hint_y=None,
                height=dp(28),
                halign="left"
            )
            empty_s.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
            self.explore_stocks_list.add_widget(empty_s)
        else:
            for item in filtered_stocks:
                self.explore_stocks_list.add_widget(self._build_explore_item_row(item, THEME["cyan"]))

        # 2. Cryptocurrencies Section (strictly separate)
        self.explore_crypto_list.clear_widgets()
        filtered_crypto = [
            item for item in EXPLORE_CRYPTO_CATALOG
            if (self.explore_crypto_cat == "ALL" or item["category"] == self.explore_crypto_cat)
            and (
                not q
                or q in item["symbol"].lower()
                or q in item["name"].lower()
                or q in item["category"].lower()
                or q in item["note"].lower()
            )
        ]
        if not filtered_crypto:
            empty_c = Label(
                text="No matching cryptocurrencies in this category.",
                font_size="11sp",
                color=THEME["text_secondary"],
                size_hint_y=None,
                height=dp(28),
                halign="left"
            )
            empty_c.bind(width=lambda inst, w: setattr(inst, "text_size", (w, None)))
            self.explore_crypto_list.add_widget(empty_c)
        else:
            for item in filtered_crypto:
                self.explore_crypto_list.add_widget(self._build_explore_item_row(item, THEME["purple_primary"]))

    def on_explore_add(self, symbol):
        self.add_coin_to_portfolio(symbol)
        self.explore_status_label.text = f"Added {symbol} to Portfolio (open DASH to manage & trade)."
        self.render_explore_sections()

    def on_explore_ai(self, symbol):
        self.screens.current = "dashboard"
        self.ask_gemini_single_coin(symbol, source="dashboard")

    def on_explore_buy_with_trail(self, symbol):
        sym = clean_symbol(symbol)
        if sym not in tracked_coins:
            tracked_coins.append(sym)
            portfolio.setdefault(sym, 0.0)
            ai_decisions.setdefault(sym, default_ai_decision())
            save_data()
            self.render_coin_cards()
            self.render_explore_sections()

        quote = self._get_explore_quote(sym)
        trail_pct, _ = get_coin_trailing_stop_pct(sym)
        if quote and float(quote.get("price", 0.0)) > 0:
            self.prices[sym] = quote
            ok, msg = execute_buy_order(
                sym,
                float(quote["price"]),
                reason="Explore Market Buy + Trailing Stop",
                trailing_stop_pct=trail_pct
            )
            self.status.text = msg
            self.explore_status_label.text = msg
            if ok:
                self._sync_exit_rule_widgets()
                self.render_coin_cards()
                self.update_account()
                write_status_bridge(self.prices, self.sim_running, msg)
        else:
            self.explore_status_label.text = f"Fetching {sym} live quote & executing market buy + -{trail_pct:.2f}% trailing stop..."
            self.status.text = self.explore_status_label.text
            interval = int(self.settings["candle_interval"])
            threading.Thread(
                target=self._explore_buy_fetch_worker,
                args=(sym, interval, trail_pct),
                daemon=True
            ).start()

    def _explore_buy_fetch_worker(self, symbol, interval, trail_pct):
        try:
            info = fetch_coin_market_data(symbol, interval)
            Clock.schedule_once(lambda dt: self._finish_explore_buy(symbol, info, trail_pct, None))
        except Exception as err:
            msg = str(err)
            Clock.schedule_once(lambda dt: self._finish_explore_buy(symbol, None, trail_pct, msg))

    def _finish_explore_buy(self, symbol, info, trail_pct, error):
        if error or not info:
            err_msg = f"Explore buy failed ({symbol}): {(error or 'No quote')[:65]}"
            self.status.text = err_msg
            self.explore_status_label.text = err_msg
            return
        self.prices[symbol] = info
        self.explore_prices[symbol] = info
        ok, msg = execute_buy_order(
            symbol,
            float(info["price"]),
            reason="Explore Market Buy + Trailing Stop",
            trailing_stop_pct=trail_pct
        )
        self.status.text = msg
        self.explore_status_label.text = msg
        self._sync_exit_rule_widgets()
        self.render_explore_sections()
        self.render_coin_cards()
        self.update_account()

    def on_refresh_explore_prices(self, instance):
        if self.explore_fetching:
            return
        q = self.explore_search_input.text.strip().lower()
        visible_stocks = [
            i["symbol"] for i in EXPLORE_STOCKS_CATALOG
            if (self.explore_stock_cat == "ALL" or i["category"] == self.explore_stock_cat)
            and (not q or q in i["symbol"].lower() or q in i["name"].lower())
        ][:6]
        visible_crypto = [
            i["symbol"] for i in EXPLORE_CRYPTO_CATALOG
            if (self.explore_crypto_cat == "ALL" or i["category"] == self.explore_crypto_cat)
            and (not q or q in i["symbol"].lower() or q in i["name"].lower())
        ][:6]
        if self.active_discover_sub == "stocks":
            targets = list(dict.fromkeys(visible_stocks))
        elif self.active_discover_sub == "crypto":
            targets = list(dict.fromkeys(visible_crypto))
        else:
            targets = list(dict.fromkeys(visible_stocks + visible_crypto))
        if not targets:
            return

        self.explore_fetching = True
        self.explore_sync_btn.text = "SYNCING..."
        self.explore_status_label.text = f"Syncing live quotes for {len(targets)} Stocks & Crypto..."
        interval = int(self.settings["candle_interval"])
        threading.Thread(
            target=self._explore_prices_worker,
            args=(targets, interval),
            daemon=True
        ).start()

    def _explore_prices_worker(self, symbols, interval):
        res, errs = get_market_data(symbols, interval)
        Clock.schedule_once(lambda dt: self._finish_explore_prices(res, errs))

    def _finish_explore_prices(self, res, errs):
        self.explore_fetching = False
        self.explore_sync_btn.text = "SYNC PRICES"
        if res:
            self.explore_prices.update(res)
            for sym, data in res.items():
                if sym in tracked_coins:
                    self.prices[sym] = data
        self.render_explore_sections()
        self.explore_status_label.text = (
            f"Updated {len(res)} Stocks & Crypto quotes at {datetime.now().strftime('%H:%M:%S')}."
            if res else f"Explore sync error: {(errs[0] if errs else 'Unknown')[:60]}"
        )

    # =================================
    # TRAILING STOP %, STOP-LOSS % & AUTO-SELL CONTROLS
    # =================================

    def _format_exit_rules_summary(self):
        trail_on = parse_bool_setting(self.settings.get("trailing_stop_enabled", True))
        ts_pct = float(self.settings.get("trailing_stop_pct", 2.0))
        enabled = parse_bool_setting(self.settings.get("auto_sell_enabled", True))
        sl = float(self.settings.get("stop_loss_pct", 2.5))
        tp = float(self.settings.get("auto_sell_target_pct", 4.0))
        tp_str = f"+{tp:.2f}%" if tp > 0 else "OFF"
        return (
            f"Trail: {'ON' if trail_on else 'OFF'} (-{ts_pct:.2f}%, {len(trailing_stops)} armed)  •  "
            f"Stop: -{sl:.2f}%  •  TP: {tp_str} ({'ON' if enabled else 'OFF'})"
        )

    def _sync_exit_rule_widgets(self):
        trail_on = parse_bool_setting(self.settings.get("trailing_stop_enabled", True))
        ts_pct = float(self.settings.get("trailing_stop_pct", 2.0))
        enabled = parse_bool_setting(self.settings.get("auto_sell_enabled", True))
        sl = float(self.settings.get("stop_loss_pct", 2.5))
        tp = float(self.settings.get("auto_sell_target_pct", 4.0))

        if hasattr(self, "trail_toggle_btn"):
            self.trail_toggle_btn.text = "TRAIL: ON" if trail_on else "TRAIL: OFF"
            style_button(
                self.trail_toggle_btn,
                fill_color=THEME["amber"] if trail_on else THEME["bg_card_alt"],
                border_color=THEME["amber"] if trail_on else THEME["border_subtle"],
                text_color=(0.06, 0.06, 0.09, 1) if trail_on else THEME["text_primary"],
                radius=dp(6)
            )
        if hasattr(self, "auto_sell_toggle_btn"):
            self.auto_sell_toggle_btn.text = "AUTO-SELL: ON" if enabled else "AUTO-SELL: OFF"
            style_button(
                self.auto_sell_toggle_btn,
                fill_color=THEME["green"] if enabled else THEME["bg_card_alt"],
                border_color=THEME["green"] if enabled else THEME["border_subtle"],
                radius=dp(6)
            )
        if hasattr(self, "trailing_stop_input"):
            self.trailing_stop_input.text = str(ts_pct)
        if hasattr(self, "quick_trail_input"):
            self.quick_trail_input.text = str(ts_pct)
        if hasattr(self, "stop_loss_input"):
            self.stop_loss_input.text = str(sl)
        if hasattr(self, "auto_sell_pct_input"):
            self.auto_sell_pct_input.text = str(tp)
        if hasattr(self, "exit_rules_status"):
            self.exit_rules_status.text = self._format_exit_rules_summary()
        if "trailing_stop_enabled" in self.setting_inputs:
            self.setting_inputs["trailing_stop_enabled"].text = "true" if trail_on else "false"
        if "trailing_stop_pct" in self.setting_inputs:
            self.setting_inputs["trailing_stop_pct"].text = str(ts_pct)
        if "stop_loss_pct" in self.setting_inputs:
            self.setting_inputs["stop_loss_pct"].text = str(sl)
        if "auto_sell_enabled" in self.setting_inputs:
            self.setting_inputs["auto_sell_enabled"].text = "true" if enabled else "false"
        if "auto_sell_target_pct" in self.setting_inputs:
            self.setting_inputs["auto_sell_target_pct"].text = str(tp)

    def toggle_trailing_stop_enabled(self, instance):
        current = parse_bool_setting(self.settings.get("trailing_stop_enabled", True))
        self.settings["trailing_stop_enabled"] = not current
        self._sync_exit_rule_widgets()
        save_data()
        write_status_bridge(self.prices, self.sim_running, self.status.text)
        self.status.text = f"Auto-attach trailing stop {'ENABLED' if self.settings['trailing_stop_enabled'] else 'DISABLED'}."

    def toggle_auto_sell_enabled(self, instance):
        current = parse_bool_setting(self.settings.get("auto_sell_enabled", True))
        self.settings["auto_sell_enabled"] = not current
        self._sync_exit_rule_widgets()
        save_data()
        write_status_bridge(self.prices, self.sim_running, self.status.text)
        self.status.text = f"Auto-sell {'ENABLED' if self.settings['auto_sell_enabled'] else 'DISABLED'}."

    def apply_stop_and_autosell_rules(self, instance):
        try:
            ts_val = float(self.trailing_stop_input.text.strip())
            sl_val = float(self.stop_loss_input.text.strip())
            tp_val = float(self.auto_sell_pct_input.text.strip())
            if ts_val <= 0.05 or ts_val > 95.0:
                raise ValueError("Trailing Stop % must be between 0.05 and 95.0.")
            if sl_val <= 0.05 or sl_val > 95.0:
                raise ValueError("Stop-Loss % must be between 0.05 and 95.0.")
            if tp_val < 0.0 or tp_val > 500.0:
                raise ValueError("Auto-Sell % must be 0 or between 0 and 500.")

            self.settings["trailing_stop_pct"] = round(ts_val, 2)
            self.settings["stop_loss_pct"] = round(sl_val, 2)
            self.settings["auto_sell_target_pct"] = round(tp_val, 2)
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            save_data()
            write_status_bridge(self.prices, self.sim_running, self.status.text)
            self.status.text = (
                f"Saved: Trail -{ts_val:.2f}%, Stop -{sl_val:.2f}%, "
                f"TP {'+' + format(tp_val, '.2f') + '%' if tp_val > 0 else 'OFF'}."
            )
        except Exception as err:
            self.status.text = "EXIT RULE ERROR: " + str(err)[:75]

    def on_set_coin_stop_loss(self, symbol):
        sym = clean_symbol(symbol)
        inp = self.coin_card_sl_inputs.get(sym)
        if not inp:
            return
        raw = inp.text.strip()
        try:
            val = float(raw) if raw else 0.0
            if val < 0.0 or val > 95.0 or (0.0 < val < 0.05):
                raise ValueError("Use 0 (default) or 0.05-95.0%.")
            if val == 0.0:
                coin_stop_losses.pop(sym, None)
                self.status.text = f"{sym} stop-loss reset to global ({float(self.settings.get('stop_loss_pct', 2.5)):.2f}%)."
            else:
                coin_stop_losses[sym] = round(val, 2)
                self.status.text = f"{sym} custom stop-loss set to -{round(val, 2):.2f}%."
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            save_data()
            write_status_bridge(self.prices, self.sim_running, self.status.text)
        except Exception as err:
            self.status.text = f"{sym} SL ERROR: " + str(err)[:65]

    def on_set_coin_trailing_stop(self, symbol):
        sym = clean_symbol(symbol)
        inp = self.coin_card_ts_inputs.get(sym)
        if not inp:
            return
        raw = inp.text.strip()
        try:
            val = float(raw) if raw else 0.0
            if val < 0.0 or val > 95.0 or (0.0 < val < 0.05):
                raise ValueError("Use 0 (clear) or 0.05-95.0%.")
            if val == 0.0:
                coin_trailing_stops.pop(sym, None)
                clear_trailing_stop(sym, cancel_broker=True)
                self.status.text = f"{sym} trailing stop cleared."
            else:
                coin_trailing_stops[sym] = round(val, 2)
                held = float(portfolio.get(sym, 0.0))
                cur_px = float(self.prices.get(sym, {}).get("price", 0.0) or 0.0)
                if held > 0 and cur_px > 0:
                    ok, msg = execute_trailing_sell_order(
                        sym,
                        cur_px,
                        trail_pct=round(val, 2),
                        reason="Card trailing stop updated"
                    )
                    self.status.text = msg if ok else f"{sym} trail % saved: -{val:.2f}%"
                else:
                    self.status.text = f"{sym} default trailing stop set to -{round(val, 2):.2f}%."
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            save_data()
            write_status_bridge(self.prices, self.sim_running, self.status.text)
        except Exception as err:
            self.status.text = f"{sym} TRAIL ERROR: " + str(err)[:65]

    # =================================
    # ALPACA CLI HANDLERS
    # =================================

    def run_alpaca_cli_async(self, args_list):
        if self.cli_busy:
            self.status.text = "Alpaca CLI command already running..."
            return
        self.cli_busy = True
        cmd_preview = "alpaca " + " ".join(args_list)
        self.cli_output_label.text = f"$ {cmd_preview}\nRunning..."
        self.status.text = f"Running {cmd_preview}..."
        threading.Thread(target=self._alpaca_cli_worker, args=(args_list, cmd_preview), daemon=True).start()

    def _alpaca_cli_worker(self, args_list, cmd_preview):
        ok, output = run_alpaca_cli_args(args_list)
        Clock.schedule_once(lambda dt: self._finish_alpaca_cli(ok, output, cmd_preview))

    def _finish_alpaca_cli(self, ok, output, cmd_preview):
        self.cli_busy = False
        trimmed = output[:1800] + ("\n...(truncated)" if len(output) > 1800 else "")
        prefix = "OK" if ok else "ERR"
        self.cli_output_label.text = f"$ {cmd_preview} [{prefix}]\n{trimmed}"
        self.status.text = f"CLI {prefix}: {cmd_preview}"

    def on_cli_order_press(self, side):
        sym = clean_symbol(self.cli_sym_input.text) or "AAPL"
        raw_qty = self.cli_qty_input.text.strip()
        try:
            qty = float(raw_qty)
            if qty <= 0:
                raise ValueError("Qty must be > 0")
        except Exception:
            self.status.text = "Enter a valid positive quantity for CLI order."
            return

        if find_alpaca_cli_binary():
            self.run_alpaca_cli_async(["order", "submit", "--symbol", sym, "--side", side, "--qty", str(qty), "--type", "market", "--time-in-force", "day"])
        else:
            px = float(self.prices.get(sym, {}).get("price", 0.0) or 0.0)
            if px <= 0:
                try:
                    info = fetch_coin_market_data(sym, int(self.settings["candle_interval"]))
                    self.prices[sym] = info
                    px = float(info.get("price", 0.0))
                except Exception as e:
                    self.cli_output_label.text = f"Alpaca CLI not found and price lookup failed: {e}"
                    return
            try:
                resp = submit_alpaca_stock_order(sym, side, qty)
                self.cli_output_label.text = f"Alpaca API {side.upper()} {qty} {sym}:\n" + json.dumps(resp, indent=2)[:1200]
                self.status.text = f"Alpaca {side.upper()} {qty} {sym} submitted"
            except Exception as e:
                self.cli_output_label.text = f"Alpaca order error: {e}"
                self.status.text = f"Alpaca error: {str(e)[:60]}"

    def on_run_custom_cli(self, instance):
        raw = self.cli_cmd_input.text.strip()
        if not raw:
            self.status.text = "Enter Alpaca CLI arguments (e.g. account get)."
            return
        parts = raw.split()
        if parts[0] == "alpaca":
            parts = parts[1:]
        self.run_alpaca_cli_async(parts)

    # =================================
    # THEME & NAVIGATION HELPERS
    # =================================

    def _draw_header_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_card"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(10)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(10)),
                width=dp(1)
            )

    def _draw_dock_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_dock"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(12)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(12)),
                width=dp(0.9)
            )

    def _draw_card_bg(self, widget, *args):
        widget.canvas.before.clear()
        with widget.canvas.before:
            Color(*THEME["bg_card"])
            RoundedRectangle(pos=widget.pos, size=widget.size, radius=[dp(12)])
            Color(*THEME["border_subtle"])
            Line(
                rounded_rectangle=(widget.x, widget.y, widget.width, widget.height, dp(12)),
                width=dp(1)
            )

    def open_system_subview(self, sub_key="settings"):
        self.screens.current = "system"
        self.set_system_subview(sub_key)

    def set_discover_subview(self, key):
        if key not in ("stocks", "crypto", "screener"):
            return
        self.active_discover_sub = key
        # Re-parent shared search bar & status label cleanly onto active explore sub-tab
        if key in ("stocks", "crypto"):
            target = self.disc_stocks_content if key == "stocks" else self.disc_crypto_content
            for w in (self.explore_status_label, self.explore_search_bar):
                if w.parent is not None:
                    w.parent.remove_widget(w)
            target.add_widget(self.explore_search_bar, index=len(target.children))
            target.add_widget(self.explore_status_label, index=len(target.children) - 1)
            self.render_explore_sections()
        self.discover_sm.current = key
        self._refresh_discover_sub_styles()

    def _refresh_discover_sub_styles(self):
        for key, btn in self.discover_sub_btns.items():
            active = (key == self.active_discover_sub)
            if active:
                fill = THEME["cyan"] if key == "stocks" else (THEME["amber"] if key == "screener" else THEME["purple_primary"])
                fg = (0.05, 0.08, 0.14, 1) if key in ("stocks", "screener") else THEME["text_primary"]
            else:
                fill = (0, 0, 0, 0)
                fg = THEME["text_secondary"]
            style_button(btn, fill_color=fill, border_color=fill, text_color=fg, radius=dp(8))

    def set_system_subview(self, key):
        if key not in ("settings", "cli"):
            return
        self.active_system_sub = key
        self.system_sm.current = key
        self._refresh_system_sub_styles()

    def _refresh_system_sub_styles(self):
        for key, btn in self.system_sub_btns.items():
            active = (key == self.active_system_sub)
            style_button(
                btn,
                fill_color=THEME["purple_primary"] if active else (0, 0, 0, 0),
                border_color=THEME["purple_primary"] if active else (0, 0, 0, 0),
                text_color=THEME["text_primary"] if active else THEME["text_secondary"],
                radius=dp(8)
            )

    def _on_screen_changed(self, screen_manager, screen_name):
        self._refresh_nav_styles()
        if screen_name == "discover":
            self.render_explore_sections()
        elif screen_name == "investments" and hasattr(self, "investments_screen"):
            self.investments_screen.refresh_view(fetch_5m=True)

    def _refresh_nav_styles(self):
        active_screen = getattr(self.screens, "current", "dashboard")
        for s_name, btn in self.nav_buttons.items():
            is_active = (s_name == active_screen)
            style_button(
                btn,
                fill_color=THEME["purple_primary"] if is_active else (0, 0, 0, 0),
                border_color=THEME["purple_primary"] if is_active else (0, 0, 0, 0),
                text_color=THEME["text_primary"] if is_active else THEME["text_secondary"],
                radius=dp(9)
            )

    def _refresh_mode_badge(self):
        is_live = parse_bool_setting(self.settings.get("live_trading", False))
        self.mode_badge.text = "LIVE" if is_live else "PAPER"
        self.mode_badge.color = THEME["green"] if is_live else THEME["purple_primary"]

    def make_section_label(self, text):
        lbl = Label(
            text=text,
            font_size="11sp",
            bold=True,
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(22),
            halign="left",
            valign="middle"
        )
        lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w - dp(4), None)))
        return lbl

    def make_field_label(self, text):
        lbl = Label(
            text=text,
            font_size="12sp",
            color=THEME["text_secondary"],
            size_hint_y=None,
            height=dp(24),
            halign="left",
            valign="middle"
        )
        lbl.bind(width=lambda inst, w: setattr(inst, "text_size", (w - dp(4), None)))
        return lbl

    def make_card_label(self, text):
        label = Label(
            text=text,
            font_size="12sp",
            color=THEME["text_primary"],
            size_hint_y=None,
            height=dp(76),
            padding=[dp(10), dp(8)],
            halign="left",
            valign="middle"
        )
        label.bind(pos=self._draw_card_bg, size=self._draw_card_bg)
        label.bind(
            texture_size=lambda instance, size:
            setattr(instance, "height", max(dp(64), size[1] + dp(18)))
        )
        label.bind(
            width=lambda instance, width:
            setattr(instance, "text_size", (max(dp(40), width - dp(20)), None))
        )
        return label

    # =================================
    # SORTING & EXPORTS
    # =================================

    def cycle_sort_mode(self, instance):
        self.sort_index = (self.sort_index + 1) % len(SORT_MODES)
        mode_name = SORT_MODES[self.sort_index]
        self.sort_button.text = f"SORT: {mode_name}"
        self.render_coin_cards()
        self.status.text = f"Sorted portfolio cards by {mode_name}."

    def _ordered_symbols(self):
        mode_name = SORT_MODES[self.sort_index]
        if mode_name == "DEFAULT":
            return list(tracked_coins)
        if mode_name == "VALUE $":
            return sorted(
                tracked_coins,
                key=lambda s: portfolio.get(s, 0.0) * float(self.prices.get(s, {}).get("price", 0.0)),
                reverse=True
            )
        if mode_name == "UNITS":
            return sorted(
                tracked_coins,
                key=lambda s: float(portfolio.get(s, 0.0)),
                reverse=True
            )
        if mode_name == "1M %":
            def _m1_pct(sym):
                ser = (self.prices.get(sym, {}).get("minute_series") or [])
                if len(ser) >= 2 and ser[0] > 0:
                    return ((ser[-1] - ser[0]) / ser[0]) * 100.0
                return -9999.0
            return sorted(tracked_coins, key=_m1_pct, reverse=True)
        return list(tracked_coins)

    def on_export_csv(self, instance):
        try:
            t_path, e_path = export_logs_to_csv()
            self.status.text = f"Exported CSVs to {os.path.basename(BACKUP_DIR)}/"
            send_alert_notification("CryptoNode CSV Export", f"Saved {os.path.basename(t_path)} & {os.path.basename(e_path)}")
        except Exception as err:
            self.status.text = "CSV EXPORT ERROR: " + str(err)[:70]

    def on_backup_snapshot(self, instance):
        try:
            snap_path = create_snapshot_backup("manual")
            self.status.text = f"Backup saved: {os.path.basename(snap_path)}"
            send_alert_notification("CryptoNode Backup", os.path.basename(snap_path))
        except Exception as err:
            self.status.text = "BACKUP ERROR: " + str(err)[:70]

    # =================================
    # PORTFOLIO ADD / REMOVE / MANUAL TRADE
    # =================================

    def get_optional_usd_amount(self):
        raw = self.amount_input.text.strip()
        if not raw:
            return None
        try:
            val = float(raw)
            return val if val > 0 else None
        except ValueError:
            return None

    def get_quick_units_amount(self):
        raw = self.quick_units_input.text.strip()
        if not raw:
            return None
        try:
            val = float(raw)
            return val if val > 0 else None
        except ValueError:
            return None

    def get_quick_trail_pct(self):
        if not hasattr(self, "quick_trail_input"):
            return None
        raw = self.quick_trail_input.text.strip()
        if not raw:
            return None
        try:
            val = float(raw)
            return val if val > 0 else None
        except ValueError:
            return None

    def get_card_units_input(self, symbol):
        inp = self.coin_card_unit_inputs.get(symbol)
        if not inp:
            return None
        raw = inp.text.strip()
        if not raw:
            return None
        try:
            val = float(raw)
            return val if val > 0 else None
        except ValueError:
            return None

    def get_card_trail_input(self, symbol):
        inp = self.coin_card_ts_inputs.get(symbol)
        if not inp:
            return None
        raw = inp.text.strip()
        if not raw:
            return None
        try:
            val = float(raw)
            return val if val > 0 else None
        except ValueError:
            return None

    def on_add_coin_press(self, instance):
        sym = clean_symbol(self.symbol_input.text)
        if not sym:
            self.status.text = "Enter a stock or coin ticker first (e.g. AAPL, SOL, DOGE)."
            return
        self.add_coin_to_portfolio(sym)
        self.symbol_input.text = ""

    def add_coin_to_portfolio(self, symbol):
        sym = clean_symbol(symbol)
        if not sym:
            return

        if sym in tracked_coins:
            self.status.text = f"{sym} is already in your portfolio."
            return

        tracked_coins.append(sym)
        portfolio.setdefault(sym, 0.0)
        ai_decisions.setdefault(sym, default_ai_decision())
        save_data()

        self.render_coin_cards()
        self.render_explore_sections()
        self.status.text = f"Added {sym}. Loading live 1m chart..."
        self.charts_status_label.text = f"Added {sym} to portfolio (open DASH tab)."

        interval = int(self.settings["candle_interval"])
        threading.Thread(
            target=self.fetch_single_coin_worker,
            args=(sym, interval),
            daemon=True
        ).start()

    def fetch_single_coin_worker(self, symbol, interval):
        try:
            info = fetch_coin_market_data(symbol, interval)
            Clock.schedule_once(lambda dt: self.on_single_coin_loaded(symbol, info, None))
        except Exception as err:
            msg = str(err)
            Clock.schedule_once(lambda dt: self.on_single_coin_loaded(symbol, None, msg))

    def on_single_coin_loaded(self, symbol, info, error):
        if error:
            self.status.text = f"DATA ERROR ({symbol}): " + error[:70]
            return

        self.prices[symbol] = info
        self.explore_prices[symbol] = info
        self.status.text = f"{symbol} {format_price(info['price'])} ({info['source']})"
        self.render_coin_cards()
        self.render_explore_sections()
        self.update_account()
        save_data()

    def remove_coin_from_portfolio(self, symbol):
        sym = clean_symbol(symbol)
        if sym not in tracked_coins:
            return

        held = portfolio.get(sym, 0.0)
        if held > 0:
            if sym in self.prices and self.prices[sym]["price"] > 0:
                execute_sell_order(
                    sym,
                    self.prices[sym]["price"],
                    reason="Removed asset from portfolio (liquidated).",
                    sell_all=True
                )
            else:
                portfolio[sym] = 0.0
                entry_prices.pop(sym, None)

        clear_trailing_stop(sym, cancel_broker=True)
        tracked_coins.remove(sym)
        portfolio.pop(sym, None)
        entry_prices.pop(sym, None)
        coin_stop_losses.pop(sym, None)
        coin_trailing_stops.pop(sym, None)
        ai_decisions.pop(sym, None)
        self.prices.pop(sym, None)
        save_data()

        self.render_coin_cards()
        self.render_explore_sections()
        self.update_account()
        self.status.text = f"Removed {sym} from portfolio."

    def on_manual_buy_bar(self, instance):
        sym = clean_symbol(self.symbol_input.text)
        if not sym:
            self.status.text = "Enter a ticker to buy (e.g. AAPL or BTC)."
            return
        if sym not in tracked_coins:
            self.add_coin_to_portfolio(sym)
            self.status.text = f"Added {sym}. Wait 2s for price, then tap BUY+TS again."
            return
        units = self.get_quick_units_amount()
        amt = self.get_optional_usd_amount() if units is None else None
        trail_pct = self.get_quick_trail_pct()
        self.manual_buy_coin(sym, custom_amount=amt, custom_units=units, trailing_stop_pct=trail_pct)

    def on_manual_sell_bar(self, instance):
        sym = clean_symbol(self.symbol_input.text)
        if not sym:
            self.status.text = "Enter a ticker to sell (e.g. AAPL or BTC)."
            return
        units = self.get_quick_units_amount()
        amt = self.get_optional_usd_amount() if units is None else None
        self.manual_sell_coin(sym, custom_amount=amt, custom_units=units)

    def on_manual_trail_sell_bar(self, instance):
        sym = clean_symbol(self.symbol_input.text)
        if not sym:
            self.status.text = "Enter a held ticker to arm a trailing-stop sell."
            return
        if sym not in self.prices:
            self.status.text = f"Waiting for {sym} live price..."
            return
        units = self.get_quick_units_amount()
        trail_pct = self.get_quick_trail_pct()
        ok, msg = execute_trailing_sell_order(
            sym,
            self.prices[sym]["price"],
            trail_pct=trail_pct,
            custom_units=units,
            reason="Manual trailing-stop sell order"
        )
        self.status.text = msg
        if ok:
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            write_status_bridge(self.prices, self.sim_running, msg)

    def manual_buy_coin(self, symbol, custom_amount=None, custom_units=None, trailing_stop_pct=None):
        if symbol not in self.prices:
            self.status.text = f"Waiting for {symbol} live price before buying..."
            return

        if trailing_stop_pct is None:
            trailing_stop_pct = self.get_card_trail_input(symbol)

        price = self.prices[symbol]["price"]
        if custom_units is not None:
            ok, msg = execute_buy_order(
                symbol,
                price,
                reason="Manual unit market buy",
                custom_units=custom_units,
                trailing_stop_pct=trailing_stop_pct
            )
        else:
            amt = custom_amount if custom_amount is not None else float(self.settings["max_buy_trade"])
            ok, msg = execute_buy_order(
                symbol,
                price,
                reason="Manual market buy",
                custom_amount=amt,
                trailing_stop_pct=trailing_stop_pct
            )
        self.status.text = msg
        if ok:
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            self.update_account()
            write_status_bridge(self.prices, self.sim_running, msg)

    def manual_sell_coin(self, symbol, custom_amount=None, custom_units=None):
        if symbol not in self.prices:
            self.status.text = f"Waiting for {symbol} live price before selling..."
            return

        held = portfolio.get(symbol, 0.0)
        if held <= 0:
            self.status.text = f"You hold 0 {symbol} to sell."
            return

        price = self.prices[symbol]["price"]
        if custom_units is not None:
            ok, msg = execute_sell_order(
                symbol,
                price,
                reason="Manual unit market sell",
                custom_units=custom_units
            )
        else:
            amt = custom_amount if custom_amount is not None else float(self.settings["max_sell_trade"])
            ok, msg = execute_sell_order(
                symbol,
                price,
                reason="Manual market sell",
                custom_amount=amt
            )
        self.status.text = msg
        if ok:
            self._sync_exit_rule_widgets()
            self.render_coin_cards()
            self.update_account()
            write_status_bridge(self.prices, self.sim_running, msg)

    def on_card_buy_units(self, symbol, units_override=None):
        entered = units_override if units_override is not None else self.get_card_units_input(symbol)
        if entered is None or entered <= 0:
            self.status.text = f"Enter a unit count in {symbol}'s box first (e.g. 1 or 0.5)."
            return
        self.manual_buy_coin(symbol, custom_units=entered, trailing_stop_pct=self.get_card_trail_input(symbol))

    def on_card_sell_units(self, symbol, units_override=None):
        entered = units_override if units_override is not None else self.get_card_units_input(symbol)
        if entered is None or entered <= 0:
            self.status.text = f"Enter a unit count in {symbol}'s box first (e.g. 1 or 0.5)."
            return
        self.manual_sell_coin(symbol, custom_units=entered)

    # =================================
    # INDIVIDUAL COIN GEMINI ADVISOR
    # =================================

    def on_ask_gemini_bar(self, instance):
        sym = clean_symbol(self.symbol_input.text)
        if not sym:
            self.status.text = "Type a ticker (e.g. AAPL, NVDA, BTC) before tapping ASK AI."
            return
        self.ask_gemini_single_coin(sym, source="dashboard")

    def ask_gemini_single_coin(self, symbol, source="dashboard"):
        sym = clean_symbol(symbol)
        if not sym:
            return

        if self.single_ai_busy:
            self.status.text = "Gemini is already analyzing an asset..."
            return

        api_key = load_gemini_api_key()
        self._refresh_key_banner()
        if not api_key:
            msg = "MISSING API KEY: Paste your Gemini key in Settings and tap SAVE."
            self.status.text = msg
            self.individual_ai_label.text = msg
            self.charts_ai_label.text = msg
            return

        self.single_ai_busy = True
        thinking = self.settings["thinking_level"]
        wait_msg = f"Deep thinking ({thinking}) analyzing R:R for {sym}..."
        self.status.text = wait_msg
        self.individual_ai_label.text = f"GEMINI R:R ADVISOR ({sym})\n{wait_msg}"
        if source == "charts":
            self.charts_ai_label.text = f"GEMINI SETUP ({sym})\n{wait_msg}"

        cached_info = json.loads(json.dumps(self.prices[sym])) if sym in self.prices else None
        settings_snapshot = self.settings.copy()
        held_qty = float(portfolio.get(sym, 0.0))
        cash_snapshot = CASH
        equity_snapshot = current_equity(self.prices)

        threading.Thread(
            target=self.single_coin_ai_worker,
            args=(
                sym,
                cached_info,
                cash_snapshot,
                held_qty,
                settings_snapshot,
                api_key,
                source,
                equity_snapshot
            ),
            daemon=True
        ).start()

    def single_coin_ai_worker(
        self,
        symbol,
        cached_info,
        cash_snapshot,
        held_qty,
        settings_snapshot,
        api_key,
        source,
        equity_snapshot
    ):
        try:
            market_info = cached_info
            if market_info is None:
                market_info = fetch_coin_market_data(symbol, int(settings_snapshot["candle_interval"]))

            decision = ask_gemini_decision(
                symbol=symbol,
                market_info=market_info,
                cash_usd=cash_snapshot,
                held_qty=held_qty,
                settings_snapshot=settings_snapshot,
                api_key=api_key,
                equity_usd=equity_snapshot
            )
            Clock.schedule_once(
                lambda dt: self.finish_single_coin_ai(symbol, market_info, decision, None, source)
            )
        except Exception as err:
            msg = str(err)
            Clock.schedule_once(
                lambda dt: self.finish_single_coin_ai(symbol, None, None, msg, source)
            )

    def finish_single_coin_ai(self, symbol, market_info, decision, error, source):
        self.single_ai_busy = False

        if error:
            err_text = f"GEMINI ERROR ({symbol}): {error[:140]}"
            self.status.text = err_text[:80]
            self.individual_ai_label.text = err_text
            if source == "charts":
                self.charts_ai_label.text = err_text
            return

        if symbol in tracked_coins:
            self.prices[symbol] = market_info
            ai_decisions[symbol] = decision
            save_data()
            self.render_coin_cards()

        in_port = "In Portfolio" if symbol in tracked_coins else "Watchlist"
        held_qty = portfolio.get(symbol, 0.0)
        held_val = held_qty * market_info["price"]
        rsi_str = f"{market_info['rsi_14']:.1f}" if market_info["rsi_14"] is not None else "N/A"

        advice_text = (
            f"GEMINI R:R: {symbol}  •  {format_price(market_info['price'])} ({market_info['change']:+.2f}% 24h)\n"
            f"Signal: {decision['action']} ({decision['confidence']:.0%} conf)  •  R:R {decision['reward_to_risk']:.2f}x "
            f"(-{decision['risk_pct']:.1f}% stop / +{decision['reward_pct']:.1f}% target)\n"
            f"Sized: ${decision['suggested_usd']:,.2f}  •  {in_port} ({format_units(held_qty)} u / ${held_val:,.2f})\n"
            f"Plan: {decision['plan']}\n"
            f"Risk: {decision['risk']}\n"
            f"Indicators (RSI {rsi_str}): {decision['reason']}"
        )

        self.individual_ai_label.text = advice_text
        if source == "charts":
            self.charts_ai_label.text = advice_text

        self.status.text = f"GEMINI ({symbol}): {decision['action']} R:R {decision['reward_to_risk']:.2f}x ({decision['confidence']:.0%})"

    # =================================
    # API KEY & SETTINGS HANDLERS
    # =================================

    def _refresh_key_banner(self):
        gem_ok = bool(load_gemini_api_key())
        k_key, k_sec = load_kraken_credentials()
        k_ok = bool(k_key and k_sec)
        a_key, a_sec = load_alpaca_credentials()
        a_ok = bool(a_key and a_sec)
        cli_ok = bool(find_alpaca_cli_binary())
        is_live = parse_bool_setting(self.settings.get("live_trading"))
        self.key_status_label.text = (
            f"AI: {'ON' if gem_ok else 'KEY?'}  •  "
            f"Kraken: {'OK' if k_ok else 'OFF'}  •  "
            f"Alpaca: {'OK' if a_ok else 'OFF'}{' (CLI)' if cli_ok else ''}"
        )
        self.key_status_label.color = THEME["green"] if gem_ok else THEME["amber"]
        self._refresh_mode_badge()

    def toggle_api_key_visibility(self, instance):
        hidden = not self.api_key_input.password
        self.api_key_input.password = hidden
        self.kraken_key_input.password = hidden
        self.kraken_secret_input.password = hidden
        self.alpaca_key_input.password = hidden
        self.alpaca_secret_input.password = hidden
        self.toggle_key_btn.text = "SHOW" if hidden else "HIDE"

    def save_api_key_only(self, instance):
        try:
            saved = save_secrets(
                gemini_key=self.api_key_input.text,
                kraken_key=self.kraken_key_input.text,
                kraken_secret=self.kraken_secret_input.text,
                alpaca_key=self.alpaca_key_input.text,
                alpaca_secret=self.alpaca_secret_input.text
            )
            self.api_key_input.text = saved.get("gemini_api_key", "")
            self.kraken_key_input.text = saved.get("kraken_api_key", "")
            self.kraken_secret_input.text = saved.get("kraken_api_secret", "")
            self.alpaca_key_input.text = saved.get("alpaca_api_key", "")
            self.alpaca_secret_input.text = saved.get("alpaca_api_secret", "")
            self._refresh_key_banner()
            self.status.text = "API KEYS SAVED TO secrets.json"
        except Exception as error:
            self.status.text = "KEY SAVE ERROR: " + str(error)[:70]

    def save_settings(self, instance):
        global SETTINGS

        try:
            candle_interval = int(self.setting_inputs["candle_interval"].text)
            ai_interval = int(self.setting_inputs["ai_interval_minutes"].text)
            min_conf = float(self.setting_inputs["min_confidence"].text)
            min_rr = float(self.setting_inputs["min_rr_ratio"].text)
            risk_per_trade = float(self.setting_inputs["risk_per_trade_pct"].text)
            trailing_stop_flag = parse_bool_setting(self.setting_inputs["trailing_stop_enabled"].text)
            trailing_stop_pct = float(self.setting_inputs["trailing_stop_pct"].text)
            stop_loss_pct = float(self.setting_inputs["stop_loss_pct"].text)
            auto_sell_flag = parse_bool_setting(self.setting_inputs["auto_sell_enabled"].text)
            auto_sell_target_pct = float(self.setting_inputs["auto_sell_target_pct"].text)
            model = self.setting_inputs["gemini_model"].text.strip()
            thinking = self.setting_inputs["thinking_level"].text.strip().upper()
            live_flag = parse_bool_setting(self.setting_inputs["live_trading"].text)
            alpaca_paper_flag = parse_bool_setting(self.setting_inputs["alpaca_paper"].text)
            use_cli_flag = parse_bool_setting(self.setting_inputs["use_alpaca_cli"].text)
            push_alerts_flag = parse_bool_setting(self.setting_inputs["push_alerts"].text)
            fee = float(self.setting_inputs["fee_percent"].text)
            max_buy = float(self.setting_inputs["max_buy_trade"].text)
            max_sell = float(self.setting_inputs["max_sell_trade"].text)
            daily_loss = float(self.setting_inputs["daily_loss_limit"].text)

            if candle_interval not in VALID_CANDLE_INTERVALS:
                raise ValueError("Candle timeframe must be 1, 5, 15, 30, 60, 240, or 1440.")
            if ai_interval < 1:
                raise ValueError("AI decision interval must be at least 1 minute.")
            if min_conf < 0.0 or min_conf > 1.0:
                raise ValueError("Minimum confidence must be between 0.0 and 1.0.")
            if min_rr <= 0.0:
                raise ValueError("Minimum R:R ratio must be greater than 0.")
            if risk_per_trade <= 0.0 or risk_per_trade > 25.0:
                raise ValueError("Account risk per trade (%) must be between 0.0 and 25.0.")
            if trailing_stop_pct <= 0.05 or trailing_stop_pct > 95.0:
                raise ValueError("Trailing Stop % must be between 0.05 and 95.0.")
            if stop_loss_pct <= 0.05 or stop_loss_pct > 95.0:
                raise ValueError("Stop-Loss % must be between 0.05 and 95.0.")
            if auto_sell_target_pct < 0.0 or auto_sell_target_pct > 500.0:
                raise ValueError("Auto-Sell target % must be 0 or between 0 and 500.")
            if not model:
                raise ValueError("Gemini model ID cannot be empty.")
            if thinking not in VALID_THINKING_LEVELS:
                raise ValueError("Thinking level must be LOW, MEDIUM, or HIGH.")
            if fee < 0 or fee >= 100:
                raise ValueError("Fee must be at least 0 and below 100%.")
            if max_buy <= 0 or max_sell <= 0 or daily_loss <= 0:
                raise ValueError("Trade and daily loss limits must be positive.")

            updated = {
                "candle_interval": candle_interval,
                "ai_interval_minutes": ai_interval,
                "min_confidence": min_conf,
                "min_rr_ratio": min_rr,
                "risk_per_trade_pct": risk_per_trade,
                "trailing_stop_enabled": trailing_stop_flag,
                "trailing_stop_pct": trailing_stop_pct,
                "stop_loss_pct": stop_loss_pct,
                "auto_sell_enabled": auto_sell_flag,
                "auto_sell_target_pct": auto_sell_target_pct,
                "gemini_model": model,
                "thinking_level": thinking,
                "live_trading": live_flag,
                "alpaca_paper": alpaca_paper_flag,
                "use_alpaca_cli": use_cli_flag,
                "push_alerts": push_alerts_flag,
                "fee_percent": fee,
                "max_buy_trade": max_buy,
                "max_sell_trade": max_sell,
                "daily_loss_limit": daily_loss
            }

            SETTINGS.clear()
            SETTINGS.update(updated)
            self.settings = SETTINGS
            self.setting_inputs["thinking_level"].text = thinking
            self.setting_inputs["trailing_stop_enabled"].text = "true" if trailing_stop_flag else "false"
            self.setting_inputs["auto_sell_enabled"].text = "true" if auto_sell_flag else "false"
            self.setting_inputs["live_trading"].text = "true" if live_flag else "false"
            self.setting_inputs["alpaca_paper"].text = "true" if alpaca_paper_flag else "false"
            self.setting_inputs["use_alpaca_cli"].text = "true" if use_cli_flag else "false"
            self.setting_inputs["push_alerts"].text = "true" if push_alerts_flag else "false"
            self._sync_exit_rule_widgets()
            self.render_coin_cards()

            saved = save_secrets(
                gemini_key=self.api_key_input.text,
                kraken_key=self.kraken_key_input.text,
                kraken_secret=self.kraken_secret_input.text,
                alpaca_key=self.alpaca_key_input.text,
                alpaca_secret=self.alpaca_secret_input.text
            )
            self.api_key_input.text = saved.get("gemini_api_key", "")
            self.kraken_key_input.text = saved.get("kraken_api_key", "")
            self.kraken_secret_input.text = saved.get("kraken_api_secret", "")
            self.alpaca_key_input.text = saved.get("alpaca_api_key", "")
            self.alpaca_secret_input.text = saved.get("alpaca_api_secret", "")
            self._refresh_key_banner()

            if live_flag:
                synced, sync_msg = sync_live_balances_from_kraken(self.prices)
                self.status.text = sync_msg if synced else f"LIVE WARNING: {sync_msg}"
            else:
                self.status.text = "SETTINGS SAVED (PAPER MODE)"

            save_data()
            self.update_account()
            self.refresh_prices(0)

        except (ValueError, TypeError) as error:
            self.status.text = "SETTINGS ERROR: " + str(error)
        except Exception as error:
            self.status.text = "SAVE ERROR: " + str(error)[:70]

    # =================================
    # COIN CARDS (WITH 1M CHART, PER-COIN SL% & UNIT BUY/SELL)
    # =================================

    def rebuild_coin_cards(self, ordered_symbols=None):
        syms_to_render = ordered_symbols if ordered_symbols is not None else list(tracked_coins)
        self.coins_container.clear_widgets()
        self.coin_card_labels.clear()
        self.coin_card_charts.clear()
        self.coin_card_unit_inputs.clear()
        self.coin_card_sl_inputs.clear()
        self.coin_card_ts_inputs.clear()
        self.last_rendered_coins = list(syms_to_render)

        if not syms_to_render:
            self.coins_container.add_widget(
                self.make_card_label("Portfolio is empty. Add a stock or coin above or tap '+' in Charts.")
            )
            return

        for symbol in syms_to_render:
            card = BoxLayout(
                orientation="vertical",
                spacing=dp(6),
                padding=dp(8),
                size_hint_y=None
            )
            card.bind(minimum_height=card.setter("height"))
            card.bind(pos=self._draw_card_bg, size=self._draw_card_bg)

            info_lbl = Label(
                text=f"{symbol}\nLoading live market data...",
                font_size="12sp",
                color=THEME["text_primary"],
                size_hint_y=None,
                height=dp(72),
                halign="left",
                valign="middle"
            )
            info_lbl.bind(
                texture_size=lambda instance, size:
                setattr(instance, "height", max(dp(60), size[1] + dp(10)))
            )
            info_lbl.bind(
                width=lambda instance, width:
                setattr(instance, "text_size", (max(dp(40), width - dp(8)), None))
            )
            self.coin_card_labels[symbol] = info_lbl
            card.add_widget(info_lbl)

            minute_chart = MinuteChart()
            self.coin_card_charts[symbol] = minute_chart
            card.add_widget(minute_chart)

            unit_row = BoxLayout(
                orientation="horizontal",
                spacing=dp(5),
                size_hint_y=None,
                height=dp(36)
            )

            units_inp = TextInput(
                text="1",
                hint_text="Units",
                multiline=False,
                input_filter="float",
                font_size="12sp",
                size_hint_x=0.22
            )
            style_input(units_inp, radius=dp(7))
            self.coin_card_unit_inputs[symbol] = units_inp

            buy_one_btn = Button(text="BUY 1+TS", font_size="9.5sp", bold=True)
            style_button(buy_one_btn, fill_color=THEME["green"], radius=dp(7))
            buy_one_btn.bind(on_release=lambda inst, s=symbol: self.on_card_buy_units(s, units_override=1.0))

            buy_u_btn = Button(text="BUY U+TS", font_size="9.5sp", bold=True)
            style_button(buy_u_btn, fill_color=THEME["green"], radius=dp(7))
            buy_u_btn.bind(on_release=lambda inst, s=symbol: self.on_card_buy_units(s))

            sell_one_btn = Button(text="SELL 1", font_size="10sp", bold=True)
            style_button(sell_one_btn, fill_color=THEME["red"], radius=dp(7))
            sell_one_btn.bind(on_release=lambda inst, s=symbol: self.on_card_sell_units(s, units_override=1.0))

            sell_u_btn = Button(text="SELL U", font_size="10sp", bold=True)
            style_button(sell_u_btn, fill_color=THEME["red"], radius=dp(7))
            sell_u_btn.bind(on_release=lambda inst, s=symbol: self.on_card_sell_units(s))

            unit_row.add_widget(units_inp)
            unit_row.add_widget(buy_one_btn)
            unit_row.add_widget(buy_u_btn)
            unit_row.add_widget(sell_one_btn)
            unit_row.add_widget(sell_u_btn)
            card.add_widget(unit_row)

            sl_row = BoxLayout(
                orientation="horizontal",
                spacing=dp(4),
                size_hint_y=None,
                height=dp(32)
            )
            ts_tag = Label(
                text="Trail%:",
                font_size="9.5sp",
                bold=True,
                color=THEME["amber"],
                size_hint_x=None,
                width=dp(42),
                valign="middle"
            )
            active_ts = trailing_stops.get(symbol, {})
            custom_ts_val = active_ts.get("trail_pct") or coin_trailing_stops.get(symbol, 0.0)
            ts_inp = TextInput(
                text=str(custom_ts_val) if custom_ts_val else "",
                hint_text="Def",
                multiline=False,
                input_filter="float",
                font_size="11sp",
                size_hint_x=0.18
            )
            style_input(ts_inp, radius=dp(6))
            self.coin_card_ts_inputs[symbol] = ts_inp

            set_ts_btn = Button(text="TRAIL", font_size="9sp", bold=True, size_hint_x=0.22)
            style_button(set_ts_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["amber"], radius=dp(6))
            set_ts_btn.bind(on_release=lambda inst, s=symbol: self.on_set_coin_trailing_stop(s))

            sl_tag = Label(
                text="SL%:",
                font_size="9.5sp",
                bold=True,
                color=THEME["red"],
                size_hint_x=None,
                width=dp(32),
                valign="middle"
            )
            custom_sl_val = coin_stop_losses.get(symbol, 0.0)
            sl_inp = TextInput(
                text=str(custom_sl_val) if custom_sl_val else "",
                hint_text="Def",
                multiline=False,
                input_filter="float",
                font_size="11sp",
                size_hint_x=0.18
            )
            style_input(sl_inp, radius=dp(6))
            self.coin_card_sl_inputs[symbol] = sl_inp

            set_sl_btn = Button(text="SET SL", font_size="9sp", bold=True, size_hint_x=0.22)
            style_button(set_sl_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["red"], radius=dp(6))
            set_sl_btn.bind(on_release=lambda inst, s=symbol: self.on_set_coin_stop_loss(s))

            sl_row.add_widget(ts_tag)
            sl_row.add_widget(ts_inp)
            sl_row.add_widget(set_ts_btn)
            sl_row.add_widget(sl_tag)
            sl_row.add_widget(sl_inp)
            sl_row.add_widget(set_sl_btn)
            card.add_widget(sl_row)

            btn_row = BoxLayout(
                orientation="horizontal",
                spacing=dp(5),
                size_hint_y=None,
                height=dp(34)
            )

            ask_btn = Button(text="ASK AI", font_size="10sp", bold=True)
            style_button(ask_btn, fill_color=THEME["purple_primary"], radius=dp(7))
            ask_btn.bind(on_release=lambda inst, s=symbol: self.ask_gemini_single_coin(s, source="dashboard"))

            buy_btn = Button(text="BUY $+TS", font_size="9.5sp", bold=True)
            style_button(buy_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["green"], radius=dp(7))
            buy_btn.bind(on_release=lambda inst, s=symbol: self.manual_buy_coin(s, self.get_optional_usd_amount()))

            sell_btn = Button(text="SELL $", font_size="10sp", bold=True)
            style_button(sell_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["red"], radius=dp(7))
            sell_btn.bind(on_release=lambda inst, s=symbol: self.manual_sell_coin(s, self.get_optional_usd_amount()))

            rem_btn = Button(text="REMOVE", font_size="10sp", bold=True)
            style_button(rem_btn, fill_color=THEME["bg_card_alt"], border_color=THEME["border_subtle"], radius=dp(7))
            rem_btn.bind(on_release=lambda inst, s=symbol: self.remove_coin_from_portfolio(s))

            btn_row.add_widget(ask_btn)
            btn_row.add_widget(buy_btn)
            btn_row.add_widget(sell_btn)
            btn_row.add_widget(rem_btn)
            card.add_widget(btn_row)

            self.coins_container.add_widget(card)

    def render_coin_cards(self):
        ordered = self._ordered_symbols()
        if ordered != self.last_rendered_coins:
            self.rebuild_coin_cards(ordered)

        for symbol in ordered:
            lbl = self.coin_card_labels.get(symbol)
            m_chart = self.coin_card_charts.get(symbol)
            if not lbl:
                continue

            dec = ai_decisions.get(symbol, default_ai_decision())
            qty = portfolio.get(symbol, 0.0)
            info = self.prices.get(symbol)
            sl_pct, is_custom_sl = get_coin_stop_loss_pct(symbol)
            sl_tag_str = f"SL -{sl_pct:.2f}%{'*' if is_custom_sl else ''}"

            ts_state = trailing_stops.get(symbol)
            if ts_state and qty > 0:
                ts_tag_str = (
                    f"TS -{float(ts_state['trail_pct']):.2f}% "
                    f"(HWM {format_price(ts_state['hwm'])} -> Trig {format_price(ts_state['trigger_price'])})"
                )
            else:
                def_ts, is_c_ts = get_coin_trailing_stop_pct(symbol)
                ts_tag_str = f"TS -{def_ts:.2f}%{'*' if is_c_ts else ''} (unarmed)"

            if not info:
                lbl.text = (
                    f"{symbol}  •  Units: {format_units(qty)}  •  {sl_tag_str}\n"
                    f"{ts_tag_str}\n"
                    "Waiting for live candles...\n"
                    f"AI ({dec['time']}): {dec['action']} ({dec['confidence']:.0%}) • R:R {dec.get('reward_to_risk', 0.0):.2f}x"
                )
                if m_chart:
                    m_chart.set_series([])
                continue

            held_val = qty * info["price"]
            rsi_str = f"{info['rsi_14']:.1f}" if info["rsi_14"] is not None else "N/A"
            ema12_str = format_price(info["ema_12"]) if info["ema_12"] is not None else "N/A"
            macd_str = f"{info['macd_hist']:+.3f}" if info["macd_hist"] is not None else "N/A"

            session_tag = ""
            if is_likely_stock_symbol(symbol):
                session_tag = "REG MKT" if info.get("market_open") else "EXT/CLOSED"

            lbl.text = (
                f"{symbol}   {format_price(info['price'])}  ({info['change']:+.2f}% 24h)  [{info.get('source', 'Kraken')}]\n"
                f"Units: {format_units(qty)}  •  Value: ${held_val:,.2f}  •  {sl_tag_str}\n"
                f"{ts_tag_str}\n"
                f"RSI {rsi_str}  •  MACD {macd_str}  •  Vol {info['volume_ratio']:.2f}x  •  EMA12 {ema12_str}\n"
                f"AI ({dec['time']}): {dec['action']} ({dec['confidence']:.0%}) R:R {dec.get('reward_to_risk', 0.0):.2f}x "
                f"(-{dec.get('risk_pct', 2.5):.1f}%/+{dec.get('reward_pct', 3.5):.1f}%) — {dec.get('plan', dec['reason'])}"
            )

            if m_chart:
                series = info.get("minute_series") or []
                if not series and info.get("price", 0.0) > 0:
                    series = [info["price"]]
                m_chart.set_series(series, session_tag=session_tag)

    # =================================
    # MARKET OVERVIEW CHARTS UPDATES
    # =================================

    def manual_refresh_charts(self, instance):
        self.refresh_market_charts(0)

    def refresh_market_charts(self, dt):
        if self.charts_fetching:
            return

        self.charts_fetching = True
        self.charts_status_label.text = "Updating Top 10, Gainers, Losers & Potential Gains..."

        threading.Thread(target=self.download_market_charts, daemon=True).start()

    def download_market_charts(self):
        try:
            overview = fetch_market_overview_charts()
            Clock.schedule_once(lambda dt: self.render_market_charts(overview, None))
        except Exception as error:
            msg = str(error)
            Clock.schedule_once(lambda dt: self.render_market_charts(None, msg))

    def render_market_charts(self, overview, error):
        self.charts_fetching = False

        if error:
            self.charts_status_label.text = "CHARTS ERROR: " + error[:70]
            return

        self.market_overview = overview
        self.charts_status_label.text = f"Updated {overview['updated']}  •  Tap + to add or AI for Gemini"

        top10_rows = []
        for idx, coin in enumerate(overview["top_10"], start=1):
            top10_rows.append({
                "symbol": coin["symbol"],
                "label": f"{idx}. {coin['symbol']}",
                "value": coin["market_cap"],
                "right_text": f"{format_compact_usd(coin['market_cap'])} {coin['chg_24h']:+.1f}%",
                "color": THEME["green"] if coin["chg_24h"] >= 0 else THEME["purple_primary"]
            })
        self.top10_chart.set_rows(top10_rows)

        gainer_rows = []
        for idx, coin in enumerate(overview["gainers"], start=1):
            gainer_rows.append({
                "symbol": coin["symbol"],
                "label": f"{idx}. {coin['symbol']}",
                "value": max(0.01, coin["chg_24h"]),
                "right_text": f"{format_price(coin['price'])} {coin['chg_24h']:+.1f}%"
            })
        self.gainers_chart.set_rows(gainer_rows)

        loser_rows = []
        for idx, coin in enumerate(overview["losers"], start=1):
            loser_rows.append({
                "symbol": coin["symbol"],
                "label": f"{idx}. {coin['symbol']}",
                "value": max(0.01, abs(coin["chg_24h"])),
                "right_text": f"{format_price(coin['price'])} {coin['chg_24h']:+.1f}%"
            })
        self.losers_chart.set_rows(loser_rows)

        potential_rows = []
        for idx, coin in enumerate(overview["potential"], start=1):
            potential_rows.append({
                "symbol": coin["symbol"],
                "label": f"{idx}. {coin['symbol']}",
                "value": coin["potential_score"],
                "right_text": f"Sc {coin['potential_score']:.0f} {coin['chg_24h']:+.1f}%"
            })
        self.potential_chart.set_rows(potential_rows)

    def run_potential_ai_scan(self, instance):
        if self.chart_ai_busy:
            return
        if not self.market_overview or not self.market_overview.get("potential"):
            self.charts_ai_label.text = "Wait for Market Charts to finish loading first."
            return

        api_key = load_gemini_api_key()
        if not api_key:
            self.charts_ai_label.text = "MISSING API KEY: Paste your Gemini key in Settings first."
            return

        self.chart_ai_busy = True
        self.scan_potential_btn.text = "SCANNING..."
        self.charts_ai_label.text = "Gemini is reviewing the Top 10 Potential Gains..."

        potential_snapshot = json.loads(json.dumps(self.market_overview["potential"]))
        settings_snapshot = self.settings.copy()

        threading.Thread(
            target=self.potential_ai_worker,
            args=(potential_snapshot, settings_snapshot, api_key),
            daemon=True
        ).start()

    def potential_ai_worker(self, potential_snapshot, settings_snapshot, api_key):
        try:
            summary = ask_gemini_potential_summary(
                potential_snapshot,
                settings_snapshot,
                api_key
            )
            Clock.schedule_once(lambda dt: self.finish_potential_ai_scan(summary, None))
        except Exception as error:
            msg = str(error)
            Clock.schedule_once(lambda dt: self.finish_potential_ai_scan(None, msg))

    def finish_potential_ai_scan(self, summary, error):
        self.chart_ai_busy = False
        self.scan_potential_btn.text = "AI SCAN TOP 10"

        if error:
            self.charts_ai_label.text = "GEMINI SCAN ERROR:\n" + error[:180]
        else:
            stamp = datetime.now().strftime("%H:%M:%S")
            self.charts_ai_label.text = f"GEMINI TOP 10 PICKS ({stamp})\n{summary}"

    # =================================
    # STOP-LOSS %, AUTO-SELL & ALERTS
    # =================================

    def _check_momentum_alerts(self):
        for symbol in list(tracked_coins):
            info = self.prices.get(symbol)
            if not info:
                continue
            rsi = info.get("rsi_14")
            ser = info.get("minute_series") or []
            m1_pct = ((ser[-1] - ser[0]) / ser[0] * 100.0) if len(ser) >= 2 and ser[0] > 0 else 0.0
            tag = None
            if abs(m1_pct) >= 3.0:
                tag = f"{symbol}_1M_{round(m1_pct, 1)}"
                msg = f"{symbol} 1m move: {m1_pct:+.2f}% @ {format_price(info['price'])}"
            elif rsi is not None and (rsi <= 28.0 or rsi >= 75.0):
                tag = f"{symbol}_RSI_{int(round(rsi / 5.0) * 5)}"
                msg = f"{symbol} RSI at {rsi:.1f} @ {format_price(info['price'])}"
            if tag and tag not in self.alerted_coins:
                self.alerted_coins.add(tag)
                if len(self.alerted_coins) > 100:
                    self.alerted_coins.clear()
                send_alert_notification("CryptoNode Alert", msg)

    def _check_position_exits(self):
        if kill_switch_active():
            return

        default_stop_pct = float(self.settings.get("stop_loss_pct", 2.5))
        target_pct = float(self.settings.get("auto_sell_target_pct", 4.0))
        auto_sell_on = parse_bool_setting(self.settings.get("auto_sell_enabled", True))

        for symbol in list(tracked_coins):
            qty = portfolio.get(symbol, 0.0)
            info = self.prices.get(symbol)
            if qty <= 0 or not info or info["price"] <= 0:
                continue

            cur_px = float(info["price"])
            dec = ai_decisions.get(symbol, default_ai_decision())

            # 1. Trailing Stop Check (ratchets HWM upward & triggers market sell on pullback)
            ts_state = update_trailing_stop_hwm(symbol, cur_px)
            if ts_state:
                trig_px = float(ts_state.get("trigger_price", 0.0))
                hwm_px = float(ts_state.get("hwm", cur_px))
                trail_pct = float(ts_state.get("trail_pct", 0.0))
                if trig_px > 0 and cur_px <= trig_px:
                    ok, msg = execute_sell_order(
                        symbol,
                        cur_px,
                        confidence=dec.get("confidence"),
                        reason=(
                            f"Trailing Stop Triggered (-{trail_pct:.2f}% from HWM {format_price(hwm_px)}, "
                            f"trig {format_price(trig_px)})"
                        ),
                        sell_all=True,
                        order_type="TRAILING_STOP"
                    )
                    if ok:
                        self.status.text = f"TRAILING STOP SELL: {msg}"
                        self._sync_exit_rule_widgets()
                    continue

            if not auto_sell_on:
                continue

            entry_px = entry_prices.get(symbol, 0.0)
            if entry_px <= 0:
                continue

            pnl_pct = ((cur_px - entry_px) / entry_px) * 100.0
            sym_sl, has_custom_sl = get_coin_stop_loss_pct(symbol)
            if has_custom_sl:
                effective_stop_pct = sym_sl
            else:
                ai_stop_pct = float(dec.get("risk_pct", 0.0) or 0.0)
                effective_stop_pct = min(default_stop_pct, ai_stop_pct) if ai_stop_pct > 0 else default_stop_pct

            if pnl_pct <= -abs(effective_stop_pct):
                ok, msg = execute_sell_order(
                    symbol,
                    cur_px,
                    confidence=dec.get("confidence"),
                    reason=f"Auto-sell Stop-Loss ({pnl_pct:+.2f}% <= -{effective_stop_pct:.2f}%)",
                    sell_all=True,
                    order_type="STOP_LOSS"
                )
                if ok:
                    self.status.text = f"STOP-LOSS AUTO-SELL: {msg}"
            elif target_pct > 0 and pnl_pct >= target_pct:
                ok, msg = execute_sell_order(
                    symbol,
                    cur_px,
                    confidence=dec.get("confidence"),
                    reason=f"Auto-sell Target ({pnl_pct:+.2f}% >= +{target_pct:.2f}%)",
                    sell_all=True,
                    order_type="TAKE_PROFIT"
                )
                if ok:
                    self.status.text = f"TARGET AUTO-SELL: {msg}"

    def refresh_prices(self, dt):
        if kill_switch_active():
            self.sim_running = False
            self.sim_button.text = "AUTO: OFF"
            style_button(self.sim_button, fill_color=THEME["purple_primary"], radius=dp(9))
            self._refresh_kill_button()
            self.status.text = "KILL SWITCH ACTIVE: Tap UNLOCK to resume trading."
            write_status_bridge(self.prices, self.sim_running, self.status.text)
            return

        if self.fetching or not tracked_coins:
            return

        self.fetching = True
        interval = int(self.settings["candle_interval"])
        symbols_snapshot = list(tracked_coins)
        if not self.ai_busy and not self.single_ai_busy:
            self.status.text = f"Updating {len(symbols_snapshot)} assets ({interval}m + 1m)..."

        threading.Thread(
            target=self.download_prices,
            args=(symbols_snapshot, interval),
            daemon=True
        ).start()

    def download_prices(self, symbols_snapshot, interval):
        try:
            result, errors = get_market_data(symbols_snapshot, interval)
            Clock.schedule_once(lambda dt: self.update_dashboard(result, errors))
        except Exception as error:
            Clock.schedule_once(lambda dt: self.update_dashboard({}, [str(error)]))

    def update_dashboard(self, result, errors):
        self.fetching = False

        if result:
            self.prices.update(result)
            self.explore_prices.update(result)

        if errors and not result:
            self.status.text = "MARKET ERROR: " + errors[0][:75]
            write_status_bridge(self.prices, self.sim_running, self.status.text)
            return

        self._check_position_exits()
        self._check_momentum_alerts()

        if not self.ai_busy and not self.single_ai_busy:
            mode_lbl = "LIVE" if parse_bool_setting(self.settings.get("live_trading")) else "PAPER"
            if errors:
                self.status.text = f"{mode_lbl} PARTIAL ({len(errors)} err): {errors[0][:45]}"
            else:
                self.status.text = f"{mode_lbl} STREAM  •  {len(tracked_coins)} assets  •  {len(trailing_stops)} trailing stops"

        refresh_daily_baseline(self.prices)
        if self.sim_running and daily_loss_reached(self.prices):
            self.sim_running = False
            self.sim_button.text = "AUTO: OFF"
            self.status.text = "DAILY LOSS LIMIT REACHED: AUTO-TRADING PAUSED"
            send_alert_notification("CryptoNode Risk Guard", "Daily loss limit reached; auto-trading paused.")

        self.render_coin_cards()
        if getattr(self.screens, "current", "") == "discover":
            self.render_explore_sections()
        self.save_equity_point()
        self.update_account()
        save_data()
        write_status_bridge(self.prices, self.sim_running, self.status.text)

        ai_cooldown = int(self.settings["ai_interval_minutes"]) * 60
        if self.sim_running and not self.ai_busy and self.prices and not kill_switch_active():
            if (time.time() - self.last_ai_run) >= ai_cooldown:
                self.start_ai_cycle(execute_trades=True)

    # =================================
    # FULL-PORTFOLIO GEMINI AI CYCLE
    # =================================

    def manual_ai_run(self, instance):
        if not self.prices:
            self.status.text = "Wait for market data before running AI."
            return
        if self.ai_busy:
            self.status.text = "Gemini is already analyzing your portfolio..."
            return
        self.start_ai_cycle(execute_trades=self.sim_running)

    def start_ai_cycle(self, execute_trades):
        if kill_switch_active():
            self._refresh_kill_button()
            self.status.text = "KILL SWITCH ACTIVE: Tap UNLOCK first to run AI."
            return

        api_key = load_gemini_api_key()
        self._refresh_key_banner()

        if not api_key:
            self.status.text = "MISSING API KEY: Paste it in Settings and tap SAVE"
            return

        active_symbols = [s for s in tracked_coins if s in self.prices]
        if not active_symbols:
            self.status.text = "Add an asset and wait for prices first."
            return

        self.ai_busy = True
        self.ai_button.text = "THINKING..."
        self.status.text = f"Gemini ({self.settings['thinking_level']}) evaluating {len(active_symbols)} assets..."

        prices_snapshot = {s: json.loads(json.dumps(self.prices[s])) for s in active_symbols}
        settings_snapshot = self.settings.copy()
        portfolio_snapshot = portfolio.copy()
        cash_snapshot = CASH
        equity_snapshot = current_equity(prices_snapshot)

        threading.Thread(
            target=self.run_ai_worker,
            args=(
                active_symbols,
                prices_snapshot,
                cash_snapshot,
                portfolio_snapshot,
                settings_snapshot,
                api_key,
                execute_trades,
                equity_snapshot
            ),
            daemon=True
        ).start()

    def run_ai_worker(
        self,
        active_symbols,
        prices_snapshot,
        cash_snapshot,
        portfolio_snapshot,
        settings_snapshot,
        api_key,
        execute_trades,
        equity_snapshot
    ):
        decisions = {}
        errors = []

        for symbol in active_symbols:
            try:
                decisions[symbol] = ask_gemini_decision(
                    symbol=symbol,
                    market_info=prices_snapshot[symbol],
                    cash_usd=cash_snapshot,
                    held_qty=portfolio_snapshot.get(symbol, 0.0),
                    settings_snapshot=settings_snapshot,
                    api_key=api_key,
                    equity_usd=equity_snapshot
                )
            except Exception as error:
                errors.append(f"{symbol}: {error}")

        Clock.schedule_once(
            lambda dt: self.apply_ai_decisions(decisions, errors, execute_trades)
        )

    def apply_ai_decisions(self, decisions, errors, execute_trades):
        self.ai_busy = False
        self.ai_button.text = "RUN AI"
        self.last_ai_run = time.time()

        min_conf = float(self.settings["min_confidence"])
        min_rr = float(self.settings["min_rr_ratio"])
        executed_actions = []
        exec_messages = []

        for symbol, decision in decisions.items():
            ai_decisions[symbol] = decision

            if not execute_trades or not self.sim_running or symbol not in self.prices:
                continue

            if kill_switch_active():
                self.sim_running = False
                self.sim_button.text = "AUTO: OFF"
                exec_messages.append("KILL_SWITCH triggered")
                break

            if daily_loss_reached(self.prices):
                self.sim_running = False
                self.sim_button.text = "AUTO: OFF"
                self.status.text = "DAILY LOSS LIMIT REACHED: AUTO-TRADING PAUSED"
                break

            action = decision["action"]
            confidence = decision["confidence"]
            rr_ratio = float(decision.get("reward_to_risk", 0.0))
            suggested_usd = float(decision.get("suggested_usd", 0.0))
            reason = decision["reason"]
            price = self.prices[symbol]["price"]

            if confidence < min_conf or rr_ratio < min_rr:
                continue

            if action == "BUY":
                ai_risk_pct = float(decision.get("risk_pct", 0.0) or 0.0)
                trail_to_use = None
                if parse_bool_setting(self.settings.get("trailing_stop_enabled", True)):
                    def_ts, has_custom = get_coin_trailing_stop_pct(symbol)
                    trail_to_use = def_ts if has_custom else (ai_risk_pct if ai_risk_pct > 0 else def_ts)
                ok, msg = execute_buy_order(
                    symbol,
                    price,
                    confidence=confidence,
                    reason=reason,
                    suggested_usd=suggested_usd if suggested_usd > 0 else None,
                    trailing_stop_pct=trail_to_use
                )
                if ok:
                    executed_actions.append(f"BUY+TS {symbol}")
                else:
                    exec_messages.append(msg)
            elif action == "SELL":
                ok, msg = execute_sell_order(
                    symbol,
                    price,
                    confidence=confidence,
                    reason=reason,
                    suggested_usd=suggested_usd if suggested_usd > 0 else None
                )
                if ok:
                    executed_actions.append(f"SELL {symbol}")
                else:
                    exec_messages.append(msg)

        if errors:
            self.status.text = "AI ERROR: " + " | ".join(errors)[:80]
        elif executed_actions:
            self.status.text = "AI TRADE: " + ", ".join(executed_actions)
        elif exec_messages:
            self.status.text = exec_messages[0][:80]
        elif execute_trades and self.sim_running:
            self.status.text = "AI CYCLE COMPLETE (HOLD / FILTERED BY R:R OR CONF)"
        else:
            self.status.text = "AI ANALYSIS COMPLETE (AUTO-TRADE PAUSED)"

        self.render_coin_cards()
        self.update_account()
        save_data()
        write_status_bridge(self.prices, self.sim_running, self.status.text)

    # =================================
    # PORTFOLIO SUMMARY
    # =================================

    def save_equity_point(self):
        total = current_equity(self.prices)
        equity_history.append({
            "time": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
            "value": total
        })
        del equity_history[:-500]

    def update_account(self):
        holdings = 0.0
        holding_parts = []

        for symbol in tracked_coins:
            qty = portfolio.get(symbol, 0.0)
            if symbol in self.prices:
                holdings += qty * self.prices[symbol]["price"]
            if qty > 0:
                ts_suffix = f" [TS -{trailing_stops[symbol]['trail_pct']:.1f}%]" if symbol in trailing_stops else ""
                holding_parts.append(f"{symbol}: {format_units(qty)}u{ts_suffix}")

        total = CASH + holdings
        profit = total - STARTING_BALANCE
        return_percent = (profit / STARTING_BALANCE) * 100
        mode_str = "LIVE KRAKEN/ALPACA" if parse_bool_setting(self.settings.get("live_trading")) else "PAPER SIM"

        positions_str = " | ".join(holding_parts) if holding_parts else "No open positions"

        if hasattr(self, "header_equity_lbl"):
            self.header_equity_lbl.text = f"${total:,.2f} ({return_percent:+.1f}%)"
            self.header_equity_lbl.color = THEME["green"] if profit >= 0 else THEME["red"]

        self.account_label.text = (
            f"PORTFOLIO ({mode_str})\n"
            f"Cash: ${CASH:,.2f}  •  Holdings: ${holdings:,.2f}\n"
            f"Positions: {positions_str}\n"
            f"Total Equity: ${total:,.2f}  •  P/L: ${profit:+,.2f} ({return_percent:+.2f}%)"
        )

        self.strategy_label.text = (
            "DEEP THINKING GEMINI + TRAILING ENGINE\n"
            f"Auto-Trade: {'ON' if self.sim_running else 'OFF'}  •  Mode: {mode_str}\n"
            f"Trail Stop: {'ON' if parse_bool_setting(self.settings.get('trailing_stop_enabled', True)) else 'OFF'} (-{float(self.settings.get('trailing_stop_pct', 2.0)):.2f}%)  •  "
            f"Fixed SL: -{float(self.settings.get('stop_loss_pct', 2.5)):.2f}%\n"
            f"Risk/Trade: {float(self.settings['risk_per_trade_pct']):.1f}%  •  Min R:R: {float(self.settings['min_rr_ratio']):.2f}x  •  Min Conf: {float(self.settings['min_confidence']):.0%}"
        )

        values = [item["value"] for item in equity_history]
        self.chart.set_values(values)

        self.update_performance(total, holdings, profit, return_percent)
        if hasattr(self, "investments_screen") and getattr(self.screens, "current", "") == "investments":
            self.investments_screen.refresh_view(fetch_5m=False)

    # =================================
    # PERFORMANCE AND HISTORY
    # =================================

    def update_performance(self, total, holdings, profit, return_percent):
        buys = sum(1 for trade in trades if trade["action"] == "BUY")
        sells = sum(1 for trade in trades if trade["action"] == "SELL")
        trails = sum(1 for trade in trades if trade["action"] == "TRAIL-STOP" or "TRAIL" in str(trade.get("order_type", "")))

        self.performance_label.text = (
            f"Starting balance: ${STARTING_BALANCE:,.2f}\n"
            f"Available cash: ${CASH:,.2f}\n"
            f"Holdings value: ${holdings:,.2f}\n"
            f"Total equity: ${total:,.2f}\n"
            f"Net P/L: ${profit:+,.2f} ({return_percent:+.2f}%)\n"
            f"Orders: {len(trades)} (Buys: {buys}  •  Sells: {sells}  •  Trailing: {trails})\n"
            f"Total fees: ${sum(float(t.get('fee', 0)) for t in trades):,.2f}"
        )

        if trades:
            recent = trades[-20:][::-1]
            lines = ["RECENT FILLS & TRAILING ORDERS"]
            for trade in recent:
                conf = trade.get("confidence")
                conf_str = f" ({conf:.0%})" if conf is not None else ""
                t_mode = trade.get("mode", "PAPER")
                o_type = trade.get("order_type", "MARKET")
                qty_str = format_units(trade.get("quantity", 0))
                lines.append(
                    f"{trade['time']}  •  [{t_mode}/{o_type}] {trade['action']} {qty_str} {trade['coin']}{conf_str}  •  ${trade['value']:,.2f}"
                )
            self.trade_label.text = "\n".join(lines)
        else:
            self.trade_label.text = "RECENT FILLS\nNo trades yet."

        if trades:
            history_lines = []
            for trade in reversed(trades[-200:]):
                fee_value = float(trade.get("fee", 0.0))
                conf = trade.get("confidence")
                conf_str = f"  •  Conf: {conf:.0%}" if conf is not None else ""
                t_mode = trade.get("mode", "PAPER")
                o_type = trade.get("order_type", "MARKET")
                reason = trade.get("reason", "")
                reason_line = f"\nNote: {reason}" if reason else ""
                history_lines.append(
                    f"{trade.get('time', 'Unknown time')}  •  [{t_mode} | {o_type}] "
                    f"{trade.get('action', '?')} {trade.get('coin', '?')}{conf_str}\n"
                    f"Price: {format_price(trade.get('price', 0))}  •  Units: {format_units(trade.get('quantity', 0))}\n"
                    f"Value: ${float(trade.get('value', 0)):,.2f}  •  Fee: ${fee_value:,.2f}{reason_line}"
                )
            self.history_label.text = "\n\n".join(history_lines)
        else:
            self.history_label.text = "No trades yet."

    # =================================
    # EXECUTION CONTROLS
    # =================================

    def _refresh_kill_button(self):
        if not hasattr(self, "stop_button"):
            return
        if kill_switch_active():
            self.stop_button.text = "UNLOCK"
            style_button(
                self.stop_button,
                fill_color=THEME["amber"],
                border_color=THEME["amber"],
                text_color=(0.08, 0.07, 0.04, 1),
                radius=dp(9)
            )
        else:
            self.stop_button.text = "KILL"
            style_button(
                self.stop_button,
                fill_color=THEME["red"],
                border_color=THEME["red"],
                text_color=THEME["text_primary"],
                radius=dp(9)
            )

    def toggle_sim(self, instance):
        if kill_switch_active():
            self._refresh_kill_button()
            self.status.text = "KILL SWITCH ACTIVE: Tap UNLOCK first to enable auto-trade."
            return

        self.sim_running = not self.sim_running
        mode_lbl = "LIVE" if parse_bool_setting(self.settings.get("live_trading")) else "PAPER SIM"

        if self.sim_running:
            self.sim_button.text = "AUTO: ON"
            style_button(self.sim_button, fill_color=THEME["green"], text_color=(0.04, 0.09, 0.08, 1), radius=dp(9))
            self.status.text = f"{mode_lbl} AUTO-TRADING ACTIVE"
            if self.prices and not self.ai_busy:
                self.start_ai_cycle(execute_trades=True)
        else:
            self.sim_button.text = "AUTO: OFF"
            style_button(self.sim_button, fill_color=THEME["purple_primary"], text_color=THEME["text_primary"], radius=dp(9))
            self.status.text = f"{mode_lbl} AUTO-TRADING PAUSED"

        self.update_account()
        write_status_bridge(self.prices, self.sim_running, self.status.text)

    def emergency_stop(self, instance):
        if kill_switch_active():
            cleared = clear_kill_switch()
            self._refresh_kill_button()
            if cleared:
                self.status.text = "KILL SWITCH CLEARED: READY TO TRADE"
                send_alert_notification("CryptoNode Unlocked", "Kill switch cleared. Trading and auto-trade unlocked.")
                self.update_account()
                save_data()
                write_status_bridge(self.prices, self.sim_running, self.status.text)
                self.refresh_prices(0)
            else:
                self.status.text = f"Could not delete {os.path.basename(KILL_SWITCH_FILE)}; check folder permissions."
            return

        self.sim_running = False
        self.sim_button.text = "AUTO: OFF"
        style_button(self.sim_button, fill_color=THEME["purple_primary"], text_color=THEME["text_primary"], radius=dp(9))
        try:
            with open(KILL_SWITCH_FILE, "w") as f:
                f.write(f"KILL pressed at {datetime.now().isoformat()}\n")
        except Exception:
            pass
        self._refresh_kill_button()
        self.status.text = "KILL SWITCH ACTIVE: Tap UNLOCK to resume trading."
        send_alert_notification("CryptoNode KILL SWITCH", "Auto-trading halted. Tap UNLOCK in the app to resume.")
        self.update_account()
        save_data()
        write_status_bridge(self.prices, self.sim_running, self.status.text)

    def _on_investments_5m_prices(self, latest_price_map):
        changed = False
        for sym, px in (latest_price_map or {}).items():
            if px and float(px) > 0:
                if sym in self.prices:
                    self.prices[sym]["price"] = float(px)
                    changed = True
                else:
                    self.prices[sym] = {
                        "price": float(px),
                        "change": 0.0,
                        "interval": 5,
                        "source": "5m Sync",
                        "market_open": is_us_market_open_now() if is_likely_stock_symbol(sym) else True,
                        "ema_12": None,
                        "ema_26": None,
                        "sma_50": None,
                        "rsi_14": None,
                        "macd": None,
                        "macd_signal": None,
                        "macd_hist": None,
                        "volume_ratio": 1.0,
                        "recent_candles": [],
                        "minute_series": [float(px)]
                    }
                    changed = True
        if changed:
            self.update_account()
            save_data()

    def auto_refresh_investments_5m(self, dt):
        if hasattr(self, "investments_screen"):
            self.investments_screen.refresh_view(fetch_5m=True)

    def _tick_investments_countdown(self, dt):
        if hasattr(self, "investments_screen") and getattr(self.screens, "current", "") == "investments":
            self.investments_screen.update_countdown_label()

    def manual_refresh(self, instance):
        if parse_bool_setting(self.settings.get("live_trading")):
            synced, msg = sync_live_balances_from_kraken(self.prices)
            self.status.text = msg
        self.refresh_prices(0)
        self.refresh_market_charts(0)
        self.auto_refresh_investments_5m(0)

    # =================================
    # APPLICATION SHUTDOWN
    # =================================

    def on_stop(self):
        if hasattr(self, "refresh_event"):
            self.refresh_event.cancel()
        if hasattr(self, "charts_event"):
            self.charts_event.cancel()
        if hasattr(self, "investments_5m_event"):
            self.investments_5m_event.cancel()
        if hasattr(self, "investments_tick_event"):
            self.investments_tick_event.cancel()
        save_data()
        write_status_bridge(self.prices, False, "App closed")


# =================================
# START APPLICATION
# =================================

CryptoNodeAI().run()