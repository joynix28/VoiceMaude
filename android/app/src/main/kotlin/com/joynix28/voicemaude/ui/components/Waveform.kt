// VoiceMaude — waveform entrée / sortie.
// Propriétaire : agent Android UI.
// Reprend la logique de WaveformView (MainActivity.java) : deux voies
// (entrée sarcelle, sortie violette), auto-gain visuel séparé par voie
// (l'affichage seul est amplifié, jamais le signal audio).
// Les tableaux lus ici sont des copies (EngineSnapshot) : jamais de buffer
// moteur partagé avec le Canvas.

package com.joynix28.voicemaude.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun WaveformView(
    inputWave: FloatArray,
    outputWave: FloatArray,
    modifier: Modifier = Modifier,
    inputLabel: String = "Entrée (micro)",
    outputLabel: String = "Sortie (voix convertie)",
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    // Auto-gain visuel par voie, conservé entre les frames (pas un State :
    // muter pendant le draw ne doit pas déclencher de recomposition).
    val visualRange = remember { floatArrayOf(0.08f, 0.08f) }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp),
        ) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = background,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(18.dp.toPx()),
            )
            val channels = listOf(inputWave to primary, outputWave to tertiary)
            for ((channel, samplesAndColor) in channels.withIndex()) {
                val (samples, color) = samplesAndColor
                val path = Path()
                val center = h * if (channel == 0) 0.31f else 0.69f
                val scale = h * 0.17f
                var peak = 0f
                for (sample in samples) peak = maxOf(peak, kotlin.math.abs(sample))
                visualRange[channel] = maxOf(
                    0.008f,
                    maxOf(peak, visualRange[channel] * 0.985f),
                )
                val displayGain = 0.85f / visualRange[channel]
                for (i in samples.indices) {
                    val x = if (samples.size <= 1) 0f else i * (w / (samples.size - 1))
                    val clamped = maxOf(-1f, minOf(1f, samples[i] * displayGain))
                    val y = center - clamped * scale
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = color, style = Stroke(width = 2.dp.toPx()))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "— $inputLabel",
            style = MaterialTheme.typography.bodySmall,
            color = onSurfaceVariant,
        )
        Text(
            text = "— $outputLabel",
            style = MaterialTheme.typography.bodySmall,
            color = onSurfaceVariant,
        )
    }
}
