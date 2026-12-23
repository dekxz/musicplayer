package com.example.pulse

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
    val colors = listOf(
        tr("Teal", "Turquesa") to Color(0xFF3DE0C5), tr("Green", "Verde") to Color(0xFF4ADE80),
        tr("Blue", "Azul") to Color(0xFF60A5FA), tr("Purple", "Morado") to Color(0xFFC084FC),
        tr("Pink", "Rosa") to Color(0xFFF472B6), tr("Red", "Rojo") to Color(0xFFF87171),
        tr("Orange", "Naranja") to Color(0xFFFB923C), tr("Yellow", "Amarillo") to Color(0xFFFACC15),
        tr("Emerald", "Esmeralda") to Color(0xFF34D399), tr("Lime", "Lima") to Color(0xFFA3E635),
        tr("Cyan", "Cian") to Color(0xFF22D3EE), tr("Indigo", "Índigo") to Color(0xFF818CF8),
        tr("Magenta", "Magenta") to Color(0xFFE879F9), tr("Coral", "Coral") to Color(0xFFFF8A75),
        tr("Amber", "Ámbar") to Color(0xFFFBBF24), tr("Silver", "Plata") to Color(0xFFCBD5E1),
        tr("Royal blue", "Azul rey") to Color(0xFF2563EB), tr("Cobalt", "Cobalto") to Color(0xFF1D4ED8),
        tr("Ocean blue", "Azul océano") to Color(0xFF0369A1), tr("Steel blue", "Azul acero") to Color(0xFF3B6EA8)
    )
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Theme colour", "Color del tema")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
