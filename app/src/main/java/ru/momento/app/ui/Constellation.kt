package ru.momento.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

// Geometry and shaders are rebuilt only when the bounds or theme change.
internal fun Modifier.nightSky(colors: ColorScheme, seed: Int = 0, cover: Boolean = false) = drawWithCache {
    val light = colors.background.luminance() > .5f
    val random = Random(seed)
    val stars = List(if (cover) 32 else 36) { Offset(random.nextFloat()*size.width, random.nextFloat()*size.height) }
    val ink = colors.primary
    val base = if (cover) colors.primaryContainer else colors.background
    val violet = if (light) Color(0xFFD8CCFE) else Color(0xFF49337F)
    val rose = if (light) Color(0xFFFFDBF1) else Color(0xFF733C7D)
    val wash = Brush.radialGradient(listOf(if (seed % 2 == 0) violet else rose, base),
        Offset(size.width*.74f, size.height*.08f), size.maxDimension*.78f)
    val line = Path().apply {
        moveTo(size.width*.04f, size.height*.36f)
        lineTo(size.width*.18f, size.height*.17f)
        lineTo(size.width*.29f, size.height*.45f)
        lineTo(size.width*.55f, size.height*.24f)
        lineTo(size.width*.72f, size.height*.57f)
        lineTo(size.width*.95f, size.height*.32f)
    }
    onDrawBehind {
        if (cover) drawRect(wash) else drawRect(base)
        stars.forEachIndexed { i, point ->
            drawCircle(ink.copy(alpha = if (cover) .60f else .24f), (.45f + (i%4)*.21f).dp.toPx(), point)
        }
        if (cover) drawPath(line, ink.copy(alpha=.28f), style=Stroke(.8.dp.toPx()))
    }
}

@Composable
internal fun StarMark(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Box(modifier.drawWithCache {
        val x = size.width/2
        val y = size.height/2
        val star = Path().apply {
            moveTo(x,0f)
            quadraticTo(x*1.1f,y*.92f,x*2,y)
            quadraticTo(x*1.1f,y*1.08f,x,y*2)
            quadraticTo(x*.9f,y*1.08f,0f,y)
            quadraticTo(x*.9f,y*.92f,x,0f)
        }
        onDrawBehind { drawPath(star,color) }
    })
}

internal enum class SkyScene { MOON, SATURN, COMPASS, BINARY }

@Composable
internal fun Planetarium(scene: SkyScene, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val light = colors.background.luminance() > .5f
    val ink = colors.primary
    // Keep the decorative paths in one bounded layer during tab transitions.
    // Avoid caching the full viewport or allocating a bitmap per room.
    Box(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .27f
        val planet = Brush.linearGradient(
            if (light) listOf(Color(0xFFB88CFA),Color(0xFF6547AB),Color(0xFF3B286F))
            else listOf(Color(0xFFFFE0F4),Color(0xFFBA9AFF),Color(0xFF7051CC)),
            center - Offset(r,r), center + Offset(r,r))
        val orbit = Stroke(1.dp.toPx())
        val halo = Brush.radialGradient(listOf(ink.copy(alpha=.22f),Color.Transparent),center,r*2.7f)
        val glitter = listOf(-2.2f to -.75f, 1.65f to -1.32f, 2.45f to .4f, -1.51f to 1.06f)
        val crescent = Path().apply {
            moveTo(center.x+r*.43f,center.y-r)
            cubicTo(center.x-r*1.62f,center.y-r,center.x-r*1.17f,center.y+r*1.74f,center.x+r,center.y+r*.49f)
            cubicTo(center.x-r*.05f,center.y+r*.64f,center.x-r*.25f,center.y-r*.5f,center.x+r*.43f,center.y-r)
        }
        onDrawBehind {
            drawRect(halo)
            drawCircle(ink.copy(alpha=.23f), r*1.44f, style=orbit)
            rotate(-17f) {
                val corner = center - Offset(2.15f*r,.58f*r)
                val oval = Size(4.3f*r,1.16f*r)
                drawOval(ink.copy(alpha=.45f),corner,oval,style=orbit)
                when(scene) {
                    SkyScene.SATURN -> drawCircle(planet,r)
                    SkyScene.MOON -> drawPath(crescent,planet)
                    SkyScene.BINARY -> {
                        drawCircle(planet,r*.85f,center-Offset(.42f*r,.16f*r))
                        drawCircle(colors.secondary,r*.53f,center+Offset(.72f*r,.28f*r))
                    }
                    SkyScene.COMPASS -> {
                        drawCircle(ink,r,style=orbit)
                        drawLine(ink,center+Offset(.7f*r,.7f*r),center+Offset(1.38f*r,1.38f*r),3.dp.toPx(),StrokeCap.Round)
                    }
                }
                drawArc(ink,0f,180f,false,corner,oval,style=orbit)
                drawCircle(ink,3.dp.toPx(),center-Offset(r*2.15f,0f))
            }
            glitter.forEachIndexed { i,(x,y) ->
                val p = center + Offset(x*r,y*r)
                val length = (4+i).dp.toPx()
                drawLine(ink,p-Offset(0f,length),p+Offset(0f,length),1.dp.toPx())
                drawLine(ink,p-Offset(length*.7f,0f),p+Offset(length*.7f,0f),1.dp.toPx())
            }
        }
    },contentAlignment=Alignment.Center) {
        if (scene == SkyScene.COMPASS) StarMark(Modifier.size(30.dp))
    }
}

@Composable
internal fun SkyPanel(scene: SkyScene, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    Column(Modifier.fillMaxWidth().clip(shape).nightSky(colors,scene.ordinal,true)
        .border(1.dp,colors.primary.copy(alpha=.32f),shape).padding(18.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Planetarium(scene,Modifier.fillMaxWidth().height(132.dp))
        content()
    }
}
