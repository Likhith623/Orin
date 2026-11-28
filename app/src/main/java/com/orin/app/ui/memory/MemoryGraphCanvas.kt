package com.orin.app.ui.memory

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.orin.app.domain.model.Person
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinSurfaceContainerHigh
import com.orin.app.ui.theme.OrinSurfaceContainerLow
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MemoryGraphCanvas(
    people: List<Person>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val selfNode   = people.find { it.isSelf } ?: return
    val otherNodes = people.filter { !it.isSelf }

    val nameStyle = TextStyle(
        color      = OrinOnSurface,
        fontSize   = 11.sp,
        fontWeight = FontWeight.SemiBold,
    )
    val relationStyle = TextStyle(
        color      = OrinOnSurfaceVariant,
        fontSize   = 9.sp,
        fontWeight = FontWeight.Normal,
    )
    val selfStyle = TextStyle(
        color      = OrinSurfaceContainerLow,
        fontSize   = 11.sp,
        fontWeight = FontWeight.Bold,
    )

    Canvas(modifier = modifier) {
        val center     = Offset(size.width / 2f, size.height / 2f)
        val radius     = minOf(size.width, size.height) / 2.8f
        val nodeRadius = 52f

        if (otherNodes.isNotEmpty()) {
            val angleStep = (2 * Math.PI) / otherNodes.size

            otherNodes.forEachIndexed { index, person ->
                val angle      = index * angleStep - Math.PI / 2   // start from top
                val nodeCenter = Offset(
                    x = center.x + (radius * cos(angle)).toFloat(),
                    y = center.y + (radius * sin(angle)).toFloat(),
                )

                // ── Edge line ──────────────────────────────────────────────
                drawLine(
                    color       = OrinSurfaceContainerHigh,
                    start       = center,
                    end         = nodeCenter,
                    strokeWidth = 2f,
                    pathEffect  = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                )

                // ── Relation label on the edge midpoint ────────────────────
                val relationLabel = person.relation?.lowercase()?.trim() ?: ""
                if (relationLabel.isNotEmpty()) {
                    val midX = (center.x + nodeCenter.x) / 2f
                    val midY = (center.y + nodeCenter.y) / 2f

                    val relLayout = textMeasurer.measure(relationLabel, style = relationStyle)

                    // Pill background for readability
                    drawRect(
                        color  = OrinSurfaceContainerHigh,
                        topLeft = Offset(
                            midX - relLayout.size.width / 2f - 6f,
                            midY - relLayout.size.height / 2f - 3f,
                        ),
                        size = androidx.compose.ui.geometry.Size(
                            width  = relLayout.size.width + 12f,
                            height = relLayout.size.height + 6f,
                        ),
                    )

                    drawText(
                        textMeasurer = textMeasurer,
                        text         = relationLabel,
                        style        = relationStyle,
                        topLeft      = Offset(
                            midX - relLayout.size.width / 2f,
                            midY - relLayout.size.height / 2f,
                        ),
                    )
                }

                // ── Node circle ────────────────────────────────────────────
                drawCircle(
                    color  = OrinSurfaceContainerLow,
                    radius = nodeRadius,
                    center = nodeCenter,
                )

                // ── Node name (display first 8 chars to fit) ───────────────
                val nameText   = person.displayName.take(8)
                val nameLayout = textMeasurer.measure(nameText, style = nameStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text         = nameText,
                    style        = nameStyle,
                    topLeft      = Offset(
                        nodeCenter.x - nameLayout.size.width / 2f,
                        nodeCenter.y - nameLayout.size.height / 2f,
                    ),
                )
            }
        }

        // ── Self node (centre) ─────────────────────────────────────────────
        drawCircle(
            color  = OrinPrimary,
            radius = nodeRadius * 1.35f,
            center = center,
        )

        val selfLabel  = selfNode.displayName.take(6).uppercase()
        val selfLayout = textMeasurer.measure(selfLabel, style = selfStyle)
        drawText(
            textMeasurer = textMeasurer,
            text         = selfLabel,
            style        = selfStyle,
            topLeft      = Offset(
                center.x - selfLayout.size.width / 2f,
                center.y - selfLayout.size.height / 2f,
            ),
        )
    }
}
