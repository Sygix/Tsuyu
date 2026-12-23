/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import java.text.BreakIterator
import kotlin.math.roundToInt

enum class BadgeSize(val box: Dp, val icon: Dp) {
    Small(22.dp, 12.dp), Action(37.dp, 18.dp), App(43.dp, 20.dp), Tile(44.dp, 22.dp), Banner(46.5.dp, 24.dp), Hub(55.dp, 28.dp), Header(77.dp, 36.dp), Message(100.dp, 48.dp)
}

@Composable
fun IconBadge(
    @DrawableRes icon: Int,
    tone: Tone,
    modifier: Modifier = Modifier,
    size: BadgeSize = BadgeSize.Tile,
    shape: Shape = tone.shape,
    fill: Color = tone.accent,
    tint: Color = tone.onAccent,
) {
    Box(modifier.size(size.box).background(fill, shape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(size.icon), tint)
    }
}

fun initialOf(name: String): String {
    val text = name.trim()
    val end = BreakIterator.getCharacterInstance().apply { setText(text) }.next()
    return if (end == BreakIterator.DONE) "" else text.substring(0, end).uppercase()
}

@Composable
fun AppAvatar(name: String, tone: Tone, modifier: Modifier = Modifier, size: BadgeSize = BadgeSize.App) {
    Box(modifier.size(size.box).background(tone.accent, tone.shape), Alignment.Center) {
        Text(
            initialOf(name), Modifier.clearAndSetSemantics {}, color = tone.onAccent,
            style = TsuyuType.titleM.copy(fontSize = if (size == BadgeSize.Header) 36.sp else 20.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

enum class MascotSize(val box: Dp) { Credit(38.dp), Rail(38.dp), Card(56.dp), Author(80.dp), Dialog(100.dp), Centre(150.dp), Hero(180.dp), Panel(260.dp) }

@Composable
fun MascotBadge(modifier: Modifier = Modifier, size: MascotSize = MascotSize.Centre, dimmed: Boolean = false) {
    val art = ImageBitmap.imageResource(if (size.box <= MascotSize.Rail.box) R.drawable.mascot_small else R.drawable.mascot)
    Canvas(modifier.requiredSize(size.box).testTag("mascot")) {
        val side = this.size.width.roundToInt()
        drawImage(
            art, dstSize = IntSize(side, side), alpha = if (dimmed) 0.55f else 1f,
            blendMode = BlendMode.Screen, filterQuality = FilterQuality.High,
        )
    }
}
