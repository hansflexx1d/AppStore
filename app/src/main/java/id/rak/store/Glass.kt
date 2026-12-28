package id.rak.store

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Membiaskan isi di belakang kaca, makin kuat di dekat tepi
private const val LENS = """
uniform shader content;
uniform float2 res;
uniform float radius;
uniform float depth;

half4 main(float2 p) {
    float2 c = p - res * 0.5;
    float2 q = abs(c) - (res * 0.5 - radius);
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    float2 n;
    if (q.x > 0.0 && q.y > 0.0) { n = normalize(q); }
    else if (q.x > q.y) { n = float2(1.0, 0.0); }
    else { n = float2(0.0, 1.0); }
    n *= sign(c);
    float t = clamp(1.0 + d / depth, 0.0, 1.0);
    half4 col = content.eval(p - n * t * t * depth);
    col.rgb += half3(t * t * t * 0.2);
    return col;
}
"""

@Composable
fun Glass(
    backdrop: GraphicsLayer,
    modifier: Modifier = Modifier,
    corner: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val layer = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(LENS) }
    var position by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val shape = RoundedCornerShape(corner)

    Box(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .clip(shape)
            .drawBehind {
                shader.setFloatUniform("res", size.width, size.height)
                shader.setFloatUniform("radius", with(density) { corner.toPx() })
                shader.setFloatUniform("depth", with(density) { 18.dp.toPx() })
                val blur = RenderEffect.createBlurEffect(10f, 10f, Shader.TileMode.CLAMP)
                val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
                layer.renderEffect = RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
                layer.record {
                    translate(-position.x, -position.y) { drawLayer(backdrop) }
                }
                drawLayer(layer)
                drawRect(Color.White.copy(alpha = 0.45f))
            }
            .border(1.dp, Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.2f))), shape),
        content = content
    )
}
