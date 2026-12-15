package com.example.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary

object CustomApiPreferences {
    private const val PREFS_NAME = "alphanode_custom_apis"
    private const val KEY_KRAKEN_KEY = "custom_kraken_key"
    private const val KEY_KRAKEN_SECRET = "custom_kraken_secret"
    private const val KEY_GEMINI_KEY = "custom_gemini_key"
    private const val KEY_ALPACA_KEY = "custom_alpaca_key"
    private const val KEY_ALPACA_SECRET = "custom_alpaca_secret"
    
    private const val KEY_ACTIVE_AI_PROVIDER = "active_ai_provider" // "gemini", "openai", "anthropic", "deepseek", "custom"
    private const val KEY_OPENAI_KEY = "custom_openai_key"
    private const val KEY_ANTHROPIC_KEY = "custom_anthropic_key"
    private const val KEY_DEEPSEEK_KEY = "custom_deepseek_key"
    private const val KEY_CUSTOM_URL = "custom_ai_url"
    private const val KEY_CUSTOM_KEY = "custom_ai_key"
    private const val KEY_CUSTOM_MODEL = "custom_ai_model"

    private const val KEY_DUAL_MODEL_ENABLED = "dual_model_enabled"
    private const val KEY_SECONDARY_AI_PROVIDER = "secondary_ai_provider"

    fun get(context: Context, key: String, defaultVal: String = ""): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, defaultVal) ?: defaultVal
    }

    fun save(context: Context, key: String, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(key, value.trim()).apply()
    }

    fun getKrakenKey(ctx: Context) = get(ctx, KEY_KRAKEN_KEY)
    fun getKrakenSecret(ctx: Context) = get(ctx, KEY_KRAKEN_SECRET)
    fun getGeminiKey(ctx: Context) = get(ctx, KEY_GEMINI_KEY)
    fun getAlpacaKey(ctx: Context) = get(ctx, KEY_ALPACA_KEY)
    fun getAlpacaSecret(ctx: Context) = get(ctx, KEY_ALPACA_SECRET)

    fun getActiveAiProvider(ctx: Context) = get(ctx, KEY_ACTIVE_AI_PROVIDER, "gemini")
    fun setActiveAiProvider(ctx: Context, provider: String) = save(ctx, KEY_ACTIVE_AI_PROVIDER, provider)

    fun getOpenAiKey(ctx: Context) = get(ctx, KEY_OPENAI_KEY)
    fun getAnthropicKey(ctx: Context) = get(ctx, KEY_ANTHROPIC_KEY)
    fun getDeepSeekKey(ctx: Context) = get(ctx, KEY_DEEPSEEK_KEY)
    fun getCustomAiUrl(ctx: Context) = get(ctx, KEY_CUSTOM_URL, "https://api.openai.com/v1/chat/completions")
    fun getCustomAiKey(ctx: Context) = get(ctx, KEY_CUSTOM_KEY)
    fun getCustomAiModel(ctx: Context) = get(ctx, KEY_CUSTOM_MODEL, "gpt-4o")

    fun isDualModelEnabled(ctx: Context): Boolean = get(ctx, KEY_DUAL_MODEL_ENABLED, "true").toBoolean()
    fun setDualModelEnabled(ctx: Context, enabled: Boolean) = save(ctx, KEY_DUAL_MODEL_ENABLED, enabled.toString())

    fun getSecondaryAiProvider(ctx: Context) = get(ctx, KEY_SECONDARY_AI_PROVIDER, "gemini_critic")
    fun setSecondaryAiProvider(ctx: Context, provider: String) = save(ctx, KEY_SECONDARY_AI_PROVIDER, provider)

    fun clearAllManualKeys(ctx: Context) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_KRAKEN_KEY)
            .remove(KEY_KRAKEN_SECRET)
            .remove(KEY_GEMINI_KEY)
            .remove(KEY_ALPACA_KEY)
            .remove(KEY_ALPACA_SECRET)
            .remove(KEY_OPENAI_KEY)
            .remove(KEY_ANTHROPIC_KEY)
            .remove(KEY_DEEPSEEK_KEY)
            .remove(KEY_CUSTOM_KEY)
            .apply()
        com.example.data.KrakenExchangeClient.updateManualCredentials("", "")
        com.example.data.AlpacaBrokerClient.updateManualCredentials("", "")
    }
}

@Composable
fun CustomApiKeysCard(
    modifier: Modifier = Modifier,
    alpacaLiveEndpointEnabled: Boolean? = null,
    onToggleAlpacaLiveEndpoint: (() -> Unit)? = null,
    onSaveAlpacaCredentials: ((String, String) -> Boolean)? = null
) {
    val context = LocalContext.current
    var activeProvider by remember { mutableStateOf(CustomApiPreferences.getActiveAiProvider(context)) }
    var dualModelEnabled by remember { mutableStateOf(CustomApiPreferences.isDualModelEnabled(context)) }
    var secondaryProvider by remember { mutableStateOf(CustomApiPreferences.getSecondaryAiProvider(context)) }

    var krakenKey by remember { mutableStateOf(CustomApiPreferences.getKrakenKey(context)) }
    var krakenSecret by remember { mutableStateOf(CustomApiPreferences.getKrakenSecret(context)) }
    var alpacaKey by remember { mutableStateOf(CustomApiPreferences.getAlpacaKey(context)) }
    var alpacaSecret by remember { mutableStateOf(CustomApiPreferences.getAlpacaSecret(context)) }
    var localAlpacaLiveEndpoint by remember(alpacaLiveEndpointEnabled) {
        mutableStateOf(
            alpacaLiveEndpointEnabled ?: com.example.data.AlpacaBrokerClient.isLiveEndpointEnabled(context)
        )
    }
    var geminiKey by remember { mutableStateOf(CustomApiPreferences.getGeminiKey(context)) }
    var openAiKey by remember { mutableStateOf(CustomApiPreferences.getOpenAiKey(context)) }
    var anthropicKey by remember { mutableStateOf(CustomApiPreferences.getAnthropicKey(context)) }
    var deepSeekKey by remember { mutableStateOf(CustomApiPreferences.getDeepSeekKey(context)) }
    var savedFeedback by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .testTag("custom_api_keys_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "AI Models & API Keys",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MULTI-MODEL AI DEBATE & API KEYS",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Run dual AI models in parallel to debate trades & connect API keys",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Dual Model Debate Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B2230), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CompareArrows, contentDescription = "Dual Model Debate", tint = SeafoamCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Dual-Model Trade Debate", style = MaterialTheme.typography.labelMedium, color = SnowTextPrimary, fontWeight = FontWeight.Bold)
                        Text("Model A & Model B critique each other's trades", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    }
                }
                Switch(
                    checked = dualModelEnabled,
                    onCheckedChange = {
                        dualModelEnabled = it
                        CustomApiPreferences.setDualModelEnabled(context, it)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = SeafoamCyan, checkedTrackColor = SeafoamCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("switch_dual_model")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "PRIMARY STRATEGIST MODEL (MODEL A)",
                style = MaterialTheme.typography.labelSmall,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))

            val scrollState1 = rememberScrollState()
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState1),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val providers = listOf(
                    "gemini" to "Gemini 4 Hydrogen (Built-In)",
                    "openai" to "OpenAI GPT-4o",
                    "anthropic" to "Claude 3.5",
                    "deepseek" to "DeepSeek R1",
                    "custom" to "Custom LLM"
                )
                for ((id, label) in providers) {
                    FilterChip(
                        selected = activeProvider == id,
                        onClick = {
                            activeProvider = id
                            CustomApiPreferences.setActiveAiProvider(context, id)
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SeafoamCyan.copy(alpha = 0.25f),
                            selectedLabelColor = SeafoamCyan,
                            containerColor = Color(0xFF0C2430),
                            labelColor = SlateTextSecondary
                        )
                    )
                }
            }

            if (dualModelEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CHALLENGER / CRITIC MODEL (MODEL B)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFB74D),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                val scrollState2 = rememberScrollState()
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val secProviders = listOf(
                        "gemini_critic" to "Gemini 3.5 Risk Critic (Built-In)",
                        "anthropic" to "Claude 3.5 Sonnet",
                        "openai" to "OpenAI GPT-4o",
                        "deepseek" to "DeepSeek R1"
                    )
                    for ((id, label) in secProviders) {
                        FilterChip(
                            selected = secondaryProvider == id,
                            onClick = {
                                secondaryProvider = id
                                CustomApiPreferences.setSecondaryAiProvider(context, id)
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFFB74D).copy(alpha = 0.25f),
                                selectedLabelColor = Color(0xFFFFB74D),
                                containerColor = Color(0xFF0C2430),
                                labelColor = SlateTextSecondary
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "BUILT-IN GEMINI (ZERO KEY NEEDED) & OPTIONAL 3P API KEYS",
                style = MaterialTheme.typography.labelSmall,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            CompactDeskInput(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = "Gemini Key Override (Not Needed — Built-In)",
                isNumber = false,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = openAiKey,
                onValueChange = { openAiKey = it },
                label = "OpenAI API Key (sk-...)",
                isNumber = false,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = anthropicKey,
                onValueChange = { anthropicKey = it },
                label = "Anthropic Claude API Key (sk-ant-...)",
                isNumber = false,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = deepSeekKey,
                onValueChange = { deepSeekKey = it },
                label = "DeepSeek API Key (sk-...)",
                isNumber = false,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "EXCHANGE KEYS",
                style = MaterialTheme.typography.labelSmall,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            CompactDeskInput(
                value = krakenKey,
                onValueChange = {
                    krakenKey = it
                    savedFeedback = false
                },
                label = "Kraken API Key",
                isNumber = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kraken_api_key_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = krakenSecret,
                onValueChange = {
                    krakenSecret = it
                    savedFeedback = false
                },
                label = "Kraken API Secret",
                isNumber = false,
                isSecret = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kraken_api_secret_input")
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "ALPACA BROKERAGE (US STOCKS & ETFS)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFB74D),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            CompactDeskInput(
                value = alpacaKey,
                onValueChange = {
                    alpacaKey = it
                    savedFeedback = false
                },
                label = "Alpaca API Key ID (PK... / AK...)",
                isNumber = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alpaca_api_key_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = alpacaSecret,
                onValueChange = {
                    alpacaSecret = it
                    savedFeedback = false
                },
                label = "Alpaca API Secret Key",
                isNumber = false,
                isSecret = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alpaca_api_secret_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !localAlpacaLiveEndpoint,
                    onClick = {
                        if (localAlpacaLiveEndpoint) {
                            if (onToggleAlpacaLiveEndpoint != null) {
                                onToggleAlpacaLiveEndpoint()
                            } else {
                                com.example.data.AlpacaBrokerClient.setLiveEndpointEnabled(context, false)
                            }
                            localAlpacaLiveEndpoint = false
                        }
                    },
                    label = {
                        Text(
                            text = "PAPER (paper-api)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SeafoamCyan.copy(alpha = 0.25f),
                        selectedLabelColor = SeafoamCyan,
                        containerColor = Color(0xFF0C2430),
                        labelColor = SlateTextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("alpaca_endpoint_paper_chip")
                )
                FilterChip(
                    selected = localAlpacaLiveEndpoint,
                    onClick = {
                        if (!localAlpacaLiveEndpoint) {
                            // Persist any newly typed Alpaca keys first so switching to Live sees them immediately
                            com.example.data.AlpacaBrokerClient.saveManualCredentials(context, alpacaKey, alpacaSecret)
                            if (onToggleAlpacaLiveEndpoint != null) {
                                onToggleAlpacaLiveEndpoint()
                            } else {
                                com.example.data.AlpacaBrokerClient.setLiveEndpointEnabled(context, true)
                                localAlpacaLiveEndpoint = true
                            }
                        }
                    },
                    label = {
                        Text(
                            text = "LIVE (api.alpaca)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldGreen.copy(alpha = 0.25f),
                        selectedLabelColor = EmeraldGreen,
                        containerColor = Color(0xFF0C2430),
                        labelColor = SlateTextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("alpaca_endpoint_live_chip")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = if (savedFeedback) "MANUAL TOKENS SAVED ✓" else "SAVE MANUAL TOKENS",
                    bgColor = if (savedFeedback) EmeraldGreen else SeafoamCyan,
                    textColor = Color(0xFF04141C),
                    onClick = {
                        CustomApiPreferences.setActiveAiProvider(context, activeProvider)
                        CustomApiPreferences.setDualModelEnabled(context, dualModelEnabled)
                        CustomApiPreferences.setSecondaryAiProvider(context, secondaryProvider)
                        CustomApiPreferences.save(context, "custom_gemini_key", geminiKey)
                        CustomApiPreferences.save(context, "custom_openai_key", openAiKey)
                        CustomApiPreferences.save(context, "custom_anthropic_key", anthropicKey)
                        CustomApiPreferences.save(context, "custom_deepseek_key", deepSeekKey)
                        CustomApiPreferences.save(context, "custom_kraken_key", krakenKey)
                        CustomApiPreferences.save(context, "custom_kraken_secret", krakenSecret)
                        com.example.data.KrakenExchangeClient.updateManualCredentials(krakenKey, krakenSecret)
                        if (onSaveAlpacaCredentials != null) {
                            onSaveAlpacaCredentials(alpacaKey, alpacaSecret)
                        } else {
                            com.example.data.AlpacaBrokerClient.saveManualCredentials(context, alpacaKey, alpacaSecret)
                        }
                        savedFeedback = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_custom_api_keys_button")
                )
                DeskActionButton(
                    label = "CLEAR TOKENS",
                    bgColor = Color(0xFF3E1822),
                    textColor = Color(0xFFFF8A80),
                    onClick = {
                        CustomApiPreferences.clearAllManualKeys(context)
                        krakenKey = ""
                        krakenSecret = ""
                        alpacaKey = ""
                        alpacaSecret = ""
                        geminiKey = ""
                        openAiKey = ""
                        anthropicKey = ""
                        deepSeekKey = ""
                        savedFeedback = false
                    },
                    modifier = Modifier.testTag("clear_custom_api_keys_button")
                )
            }
        }
    }
}
