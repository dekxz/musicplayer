package com.example.pulse

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

var Accent by mutableStateOf(Color(0xFF3DE0C5))

// A darker version of the chosen colour, for backgrounds and cards.
fun shade(amount: Float) = lerp(Base, Accent, amount)

fun loadColor(context: Context) {
    Accent = Color(context.getSharedPreferences("pulse", 0).getInt("accent", Accent.toArgb()))
}

@Composable
fun ColorDialog(close: () -> Unit) {
    val context = LocalContext.current
    // One row per colour family, four tones each.
    val colors = listOf(
        tr("Teal", "Turquesa") to listOf(0xFF99F6E4, 0xFF3DE0C5, 0xFF14B8A6, 0xFF0D9488),
        tr("Green", "Verde") to listOf(0xFF4ADE80, 0xFF22C55E, 0xFF16A34A, 0xFF15803D),
        tr("Emerald and lime", "Esmeralda y lima") to listOf(0xFF34D399, 0xFF059669, 0xFFA3E635, 0xFF65A30D),
        tr("Light blue", "Celeste") to listOf(0xFF22D3EE, 0xFF0891B2, 0xFF60A5FA, 0xFF818CF8),
        tr("Dark blue", "Azul oscuro") to listOf(0xFF2563EB, 0xFF1D4ED8, 0xFF0369A1, 0xFF3B6EA8),
        tr("Purple", "Morado") to listOf(0xFFC084FC, 0xFFA855F7, 0xFF9333EA, 0xFF7C3AED),
        tr("Pink", "Rosa") to listOf(0xFFF472B6, 0xFFEC4899, 0xFFDB2777, 0xFFE879F9),
        tr("Red", "Rojo") to listOf(0xFFF87171, 0xFFEF4444, 0xFFDC2626, 0xFFB91C1C),
        tr("Orange", "Naranja") to listOf(0xFFFF8A75, 0xFFFB923C, 0xFFEA580C, 0xFFC2410C),
        tr("Yellow", "Amarillo") to listOf(0xFFFACC15, 0xFFFBBF24, 0xFFD97706, 0xFFCBD5E1)
    ).flatMap { (family, tones) ->
        tones.mapIndexed { i, value -> "$family ${i + 1}" to Color(value) }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Theme colour", "Color del tema")) },
        text = {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                colors.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        row.forEach { (name, color) ->
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(color)
                                    .border(if (color == Accent) 4.dp else 0.dp,
                                        if (color == Accent) Color.White else color, CircleShape)
                                    .semantics { contentDescription = name }
                                    .clickable {
                                        Accent = color
                                        context.getSharedPreferences("pulse", 0).edit()
                                            .putInt("accent", color.toArgb()).apply()
                                    }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text(tr("Done", "Listo")) } }
    )
}
