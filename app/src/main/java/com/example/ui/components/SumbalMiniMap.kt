package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.HudSnapshot
import com.example.model.MapPin
import com.example.model.formatDistanceMeters
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.ZoneBlue
import com.example.world.PhysicsEngine
import com.example.world.SumbalWorldData

@Composable
fun SumbalMiniMapBox(
    hud: HudSnapshot,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heading = headingCardinal(hud.localYawDeg)
    Column(
        modifier = modifier
            .testTag("mini_map_box")
            .clickable { onExpand() },
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            color = TacticalSlate950.copy(alpha = 0.72f),
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$heading ${((hud.localYawDeg % 360f + 360f) % 360f).toInt()}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = SaffronGold
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = hud.currentLocationName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 10.dp))
                .background(Color(0xFF1A281E).copy(alpha = 0.88f))
                .border(1.5.dp, SaffronGold.copy(alpha = 0.72f), RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val zoomScale = 2.8f
                drawSumbalMapLayers(
                    hud = hud,
                    centerWorldX = hud.localX,
                    centerWorldZ = hud.localZ,
                    pixelsPerMeter = (size.minDimension / (SumbalWorldData.MAP_DIAMETER_METERS / zoomScale)),
                    textMeasurer = null,
                    drawLabels = false
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(TacticalSlate950.copy(alpha = 0.72f), CircleShape)
                    .padding(4.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_hud_map),
                    contentDescription = "Expand Tactical Map",
                    tint = SaffronGold,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
fun ExpandedSumbalMapOverlay(
    hud: HudSnapshot,
    onSetPin: (MapPin?) -> Unit,
    onClose: () -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1.1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panZ by remember { mutableFloatStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950.copy(alpha = 0.95f))
            .testTag("expanded_map_overlay")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A281E))
                .border(2.dp, SaffronGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.85f, 5.0f)
                        val pxPerMeter = (size.width.coerceAtMost(size.height) / SumbalWorldData.MAP_DIAMETER_METERS) * zoom
                        panX = (panX - pan.x / pxPerMeter).coerceIn(-1000f, 1000f)
                        panZ = (panZ + pan.y / pxPerMeter).coerceIn(-1000f, 1000f)
                    }
                }
                .pointerInput(zoom, panX, panZ) {
                    detectTapGestures { offset ->
                        val minDim = size.width.coerceAtMost(size.height).toFloat()
                        val pxPerMeter = (minDim / SumbalWorldData.MAP_DIAMETER_METERS) * zoom
                        val worldX = panX + (offset.x - size.width * 0.5f) / pxPerMeter
                        val worldZ = panZ - (offset.y - size.height * 0.5f) / pxPerMeter
                        onSetPin(MapPin(worldX.coerceIn(-1000f, 1000f), worldZ.coerceIn(-1000f, 1000f), SumbalWorldData.nearestLandmarkName(worldX, worldZ)))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pxPerMeter = (size.minDimension / SumbalWorldData.MAP_DIAMETER_METERS) * zoom
                drawSumbalMapLayers(
                    hud = hud,
                    centerWorldX = panX,
                    centerWorldZ = panZ,
                    pixelsPerMeter = pxPerMeter,
                    textMeasurer = textMeasurer,
                    drawLabels = true
                )
            }

            Surface(
                color = TacticalSlate900.copy(alpha = 0.90f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text(
                        text = "SUMBAL TACTICAL MAP (N ↑ • R = 1,000 m • 750 Buildings)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SaffronGold
                    )
                    val pinText = hud.customPin?.let { pin ->
                        val distStr = formatDistanceMeters(pin.x - hud.localX, pin.z - hud.localZ)
                        "Pin: ${pin.label} ($distStr away)"
                    } ?: "Tap anywhere to place pin • Drag to pan • Pinch to zoom"
                    Text(text = pinText, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(CombatCrimson.copy(alpha = 0.9f), CircleShape)
                    .testTag("close_expanded_map_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close Map", tint = Color.White)
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { zoom = (zoom * 1.35f).coerceAtMost(5.0f) },
                    modifier = Modifier.background(TacticalSlate900.copy(alpha = 0.9f), CircleShape).testTag("map_zoom_in")
                ) { Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = Color.White) }
                IconButton(
                    onClick = { zoom = (zoom / 1.35f).coerceAtLeast(0.85f) },
                    modifier = Modifier.background(TacticalSlate900.copy(alpha = 0.9f), CircleShape).testTag("map_zoom_out")
                ) { Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = Color.White) }
                IconButton(
                    onClick = { panX = hud.localX; panZ = hud.localZ; zoom = 2.0f },
                    modifier = Modifier.background(JhelumTeal.copy(alpha = 0.9f), CircleShape).testTag("map_recenter")
                ) { Icon(Icons.Default.MyLocation, contentDescription = "Center on Player", tint = Color.White) }
                if (hud.customPin != null) {
                    IconButton(
                        onClick = { onSetPin(null) },
                        modifier = Modifier.background(TacticalSlate900.copy(alpha = 0.9f), CircleShape).testTag("map_clear_pin")
                    ) { Icon(Icons.Default.LocationOn, contentDescription = "Clear Pin", tint = SaffronGold) }
                }
            }
        }
    }
}

private fun DrawScope.drawSumbalMapLayers(
    hud: HudSnapshot,
    centerWorldX: Float,
    centerWorldZ: Float,
    pixelsPerMeter: Float,
    textMeasurer: TextMeasurer?,
    drawLabels: Boolean
) {
    fun toPx(wx: Float, wz: Float): Offset = Offset(
        x = size.width * 0.5f + (wx - centerWorldX) * pixelsPerMeter,
        y = size.height * 0.5f - (wz - centerWorldZ) * pixelsPerMeter
    )

    // Visible world-space bounds for rapid Canvas culling (cuts zoomed mini-map draws ~10x)
    val halfSpanX = (size.width * 0.55f) / pixelsPerMeter + 30f
    val halfSpanZ = (size.height * 0.55f) / pixelsPerMeter + 30f
    val minVisX = centerWorldX - halfSpanX
    val maxVisX = centerWorldX + halfSpanX
    val minVisZ = centerWorldZ - halfSpanZ
    val maxVisZ = centerWorldZ + halfSpanZ

    // 1. Playgrounds
    for (pg in SumbalWorldData.playgrounds) {
        val topLeft = toPx(pg.cx - pg.halfW, pg.cz + pg.halfD)
        drawRect(
            color = Color(0xFF2E7D32),
            topLeft = topLeft,
            size = Size(pg.halfW * 2f * pixelsPerMeter, pg.halfD * 2f * pixelsPerMeter)
        )
    }

    // 2. Water Bodies
    val chinarTopLeft = toPx(
        SumbalWorldData.CHINAR_LAKE_CX - SumbalWorldData.CHINAR_LAKE_RX,
        SumbalWorldData.CHINAR_LAKE_CZ + SumbalWorldData.CHINAR_LAKE_RZ
    )
    drawOval(
        color = Color(0xFF1E88E5),
        topLeft = chinarTopLeft,
        size = Size(SumbalWorldData.CHINAR_LAKE_RX * 2f * pixelsPerMeter, SumbalWorldData.CHINAR_LAKE_RZ * 2f * pixelsPerMeter)
    )

    val sumbalLakeTopLeft = toPx(
        SumbalWorldData.SUMBAL_LAKE_CX - SumbalWorldData.SUMBAL_LAKE_RX,
        SumbalWorldData.SUMBAL_LAKE_CZ + SumbalWorldData.SUMBAL_LAKE_RZ
    )
    drawOval(
        color = Color(0xFF1976D2),
        topLeft = sumbalLakeTopLeft,
        size = Size(SumbalWorldData.SUMBAL_LAKE_RX * 2f * pixelsPerMeter, SumbalWorldData.SUMBAL_LAKE_RZ * 2f * pixelsPerMeter)
    )

    fun drawWaterPolyline(pts: List<SumbalWorldData.WaterSplinePoint>) {
        for (i in 0 until pts.size - 1) {
            val p0 = pts[i]; val p1 = pts[i + 1]
            drawLine(
                color = Color(0xFF1E88E5),
                start = toPx(p0.x, p0.z),
                end = toPx(p1.x, p1.z),
                strokeWidth = (p0.halfWidth * 2f * pixelsPerMeter).coerceAtLeast(2.4f),
                cap = StrokeCap.Round
            )
        }
    }
    drawWaterPolyline(SumbalWorldData.jhelumRiverPoints)
    drawWaterPolyline(SumbalWorldData.willowCanalPoints)
    drawWaterPolyline(SumbalWorldData.swDrainagePoints)

    // 3. Connected Roads & Bridges
    for (road in SumbalWorldData.roads) {
        drawLine(
            color = if (road.isBridge) Color(0xFFBDBDBD) else Color(0xFF78828A),
            start = toPx(road.x1, road.z1),
            end = toPx(road.x2, road.z2),
            strokeWidth = (road.width * pixelsPerMeter).coerceAtLeast(1.6f),
            cap = StrokeCap.Round
        )
    }

    // 4. Culled Building Footprints (only those inside visible viewport)
    for (b in SumbalWorldData.buildings) {
        if (b.maxX < minVisX || b.minX > maxVisX || b.maxZ < minVisZ || b.minZ > maxVisZ) continue
        val tl = toPx(b.minX, b.maxZ)
        drawRect(
            color = if (b.floors == 2) Color(0xFF8D5524) else Color(0xFFA06A3E),
            topLeft = tl,
            size = Size((b.width * pixelsPerMeter).coerceAtLeast(1.8f), (b.depth * pixelsPerMeter).coerceAtLeast(1.8f))
        )
    }

    // 5. Red Dashed Boundary
    drawCircle(
        color = Color(0xFFE53935),
        radius = SumbalWorldData.MAP_RADIUS_METERS * pixelsPerMeter,
        center = toPx(0f, 0f),
        style = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f))
    )

    // 6. Safe Zone
    drawCircle(
        color = ZoneBlue,
        radius = hud.safeZone.currentRadius * pixelsPerMeter,
        center = toPx(hud.safeZone.currentCenterX, hud.safeZone.currentCenterZ),
        style = Stroke(width = 2.dp.toPx())
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = hud.safeZone.targetRadius * pixelsPerMeter,
        center = toPx(hud.safeZone.targetCenterX, hud.safeZone.targetCenterZ),
        style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f))
    )

    // 7. Airdrops & Pin
    for (drop in hud.airdrops) {
        drawCircle(color = SaffronGold, radius = 4.5.dp.toPx(), center = toPx(drop.x, drop.z))
    }
    hud.customPin?.let { pin ->
        val p = toPx(pin.x, pin.z)
        drawLine(
            color = SaffronGold.copy(alpha = 0.7f),
            start = toPx(hud.localX, hud.localZ),
            end = p,
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
        )
        drawCircle(color = SaffronGold, radius = 5.5.dp.toPx(), center = p)
    }

    // 8. Landmark Labels
    if (drawLabels && textMeasurer != null) {
        for (lm in SumbalWorldData.landmarks) {
            val pos = toPx(lm.x, lm.z)
            if (pos.x in 12f..(size.width - 75f) && pos.y in 12f..(size.height - 20f)) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = lm.name,
                    topLeft = Offset(pos.x + 3f, pos.y - 6f),
                    style = TextStyle(color = Color.White.copy(alpha = 0.92f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }

    // 9. Local Player Facing Cone, Teammates & Enemies
    for (m in hud.mapMarkers) {
        val p = toPx(m.x, m.z)
        if (m.isLocal) {
            val fx = PhysicsEngine.forwardX(m.yawDeg)
            val fScreenY = -PhysicsEngine.forwardZ(m.yawDeg)
            val rx = PhysicsEngine.rightX(m.yawDeg)
            val rScreenY = -PhysicsEngine.rightZ(m.yawDeg)
            val cone = Path().apply {
                moveTo(p.x, p.y)
                lineTo(p.x + (fx * 18f - rx * 8f), p.y + (fScreenY * 18f - rScreenY * 8f))
                lineTo(p.x + (fx * 18f + rx * 8f), p.y + (fScreenY * 18f + rScreenY * 8f))
                close()
            }
            drawPath(cone, color = SaffronGold.copy(alpha = 0.45f))
            drawCircle(color = SaffronGold, radius = 4.5.dp.toPx(), center = p)
            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = p)
        } else if (m.isTeammate) {
            drawCircle(color = JhelumBright, radius = 4.dp.toPx(), center = p)
        } else {
            drawCircle(color = CombatCrimson, radius = 3.5.dp.toPx(), center = p)
        }
    }
}

private fun headingCardinal(yawDeg: Float): String {
    val deg = ((yawDeg % 360f) + 360f) % 360f
    return when {
        deg < 22.5f || deg >= 337.5f -> "N"
        deg < 67.5f -> "NE"
        deg < 112.5f -> "E"
        deg < 157.5f -> "SE"
        deg < 202.5f -> "S"
        deg < 247.5f -> "SW"
        deg < 292.5f -> "W"
        else -> "NW"
    }
}
