package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.mauronofrio.modwatch.link.Connection
import it.mauronofrio.modwatch.link.WatchState

// Pezzi comuni alle schermate

/** Colore della batteria: rosso fino al 15%, quello d'accento in carica, altrimenti il testo. */
@Composable
fun batteryColor(level: Int, charging: Boolean): Color = when {
    charging -> MaterialTheme.colorScheme.primary
    level <= 15 -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}

/** Una batteria orizzontale, piena in proporzione al livello, con il fulmine quando è in carica. */
@Composable
fun BatteryIcon(level: Int, charging: Boolean, height: Dp = 14.dp) {
    val color = batteryColor(level, charging)
    val back = MaterialTheme.colorScheme.surface
    Canvas(Modifier.size(width = height * 2, height = height)) {
        val stroke = size.height * 0.11f
        val body = Size(size.width * 0.9f - stroke, size.height - stroke)
        val r = CornerRadius(size.height * 0.22f)
        drawRoundRect(color, Offset(stroke / 2, stroke / 2), body, r, style = Stroke(stroke))
        drawRoundRect(color, Offset(size.width * 0.9f, size.height * 0.3f), Size(size.width * 0.1f, size.height * 0.4f), CornerRadius(stroke))
        val pad = stroke * 1.8f
        val fill = (body.width - pad * 2 + stroke) * (level.coerceIn(0, 100) / 100f)
        if (fill > 0) drawRoundRect(color, Offset(pad, pad), Size(fill, size.height - pad * 2), CornerRadius(stroke * 0.8f))
        if (charging) {
            val w = size.width * 0.9f; val h = size.height
            val bolt = Path().apply {
                moveTo(w * 0.56f, h * 0.08f); lineTo(w * 0.30f, h * 0.56f); lineTo(w * 0.48f, h * 0.56f)
                lineTo(w * 0.42f, h * 0.92f); lineTo(w * 0.70f, h * 0.42f); lineTo(w * 0.52f, h * 0.42f); close()
            }
            drawPath(bolt, back)
            drawPath(bolt, color, style = Stroke(stroke * 0.6f))
        }
    }
}

/** Punto colorato e testo dello stato di un orologio. */
@Composable
fun statusOf(s: WatchState?, enabled: Boolean): Pair<String, Color> = when {
    !enabled -> tr(R.string.link_off) to MaterialTheme.colorScheme.outline
    s?.connection == Connection.CONNECTED -> tr(R.string.connected) to MaterialTheme.colorScheme.primary
    s?.connection == Connection.CONNECTING -> tr(R.string.connecting) to MaterialTheme.colorScheme.secondary
    else -> tr(R.string.waiting_watch) to MaterialTheme.colorScheme.outline
}

@Composable
fun StatusDot(color: Color) = Box(Modifier.size(10.dp).background(color, CircleShape))

/** Barra in alto: titolo grande, freccia indietro facoltativa, un'azione facoltativa a destra. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, action: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            // 36 dp, l'altezza del titolo: un pulsante più alto lascerebbe spazio vuoto sotto il nome
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) { Icon(painterResource(it.mauronofrio.modwatch.R.drawable.ic_back), tr(R.string.back)) }
            Spacer(Modifier.width(4.dp))
        }
        Text(title, fontSize = if (onBack == null) 30.sp else 24.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        action()
    }

/** Un gruppo di voci su fondo comune, con il titolo sopra. */
@Composable
fun Section(title: String?, content: @Composable () -> Unit) = Column {
    if (title != null) Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

/** Una voce: titolo, testo sotto facoltativo, qualcosa a destra (valore, interruttore, freccia). */
@Composable
fun Item(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    trailing: @Composable () -> Unit = {},
) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 18.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    trailing()
}

@Composable
fun Chevron() = Icon(painterResource(it.mauronofrio.modwatch.R.drawable.ic_chevron), null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun IconRes(@DrawableRes id: Int, description: String?) = Icon(painterResource(id), description)
