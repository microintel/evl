package com.microintel.evl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.microintel.evl.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SPLASH_BLUE = Color(0xFF1B4BD6)
private val SPLASH_WORDS = listOf("English", "Vocabulary", "Learning")   // E · V · L

/** Opening animation: the logo springs in, two rings ripple out, then the three words rise one by one. */
@Composable
fun Splash(onDone: () -> Unit) {
    val logo = remember { Animatable(0f) }
    val ripple = remember { Animatable(0f) }
    val words = remember { SPLASH_WORDS.map { Animatable(0f) } }

    LaunchedEffect(Unit) {
        launch { logo.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
        launch { delay(200); ripple.animateTo(1f, tween(1300)) }
        words.forEachIndexed { i, a -> launch { delay(450L + i * 220L); a.animateTo(1f, tween(420)) } }
        delay(1800)
        onDone()
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    for (lag in listOf(0f, 0.25f)) {
                        val p = ((ripple.value - lag) / 0.75f).coerceIn(0f, 1f)
                        if (p > 0f && p < 1f) drawCircle(SPLASH_BLUE.copy(alpha = 1f - p), radius = size.minDimension / 2 * (0.5f + 0.5f * p), style = Stroke(2.dp.toPx()))
                    }
                }
                Image(
                    painterResource(R.drawable.logo), "EVL",
                    Modifier.size(150.dp).graphicsLayer {
                        val v = logo.value
                        scaleX = 0.6f + 0.4f * v; scaleY = scaleX
                        alpha = v.coerceIn(0f, 1f)
                    }.clip(RoundedCornerShape(34.dp))
                )
            }
            Spacer(Modifier.height(12.dp))
            SPLASH_WORDS.forEachIndexed { i, word ->
                T(word, if (i == 1) 26 else 20, bold = i == 1, color = Color.White, modifier = Modifier.graphicsLayer {
                    val v = words[i].value
                    alpha = v
                    translationY = (1f - v) * 18.dp.toPx()
                })
            }
        }
    }
}
