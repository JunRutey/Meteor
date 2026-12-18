package com.meteor.memory.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 轻量立体阴影：颜色跟随当前主题，而不是固定黑色。
 *
 * 浅色模式把当前强调色混入阴影，让阴影带一点所在控件的色相；深色模式里纯黑
 * 阴影几乎不可见，改用低强度的同色辉光托起控件。`tint` 默认取当前
 * `colorScheme.primary`，调用方也可以传入自己的强调色（胶囊、底部导航等）。
 * 所有颜色都从 [MaterialTheme.colorScheme] 派生，所以换配色、动态取色和动态
 * 流光都会自动生效；API 28 以下系统会忽略阴影颜色，仍保留默认阴影形状。
 */
@Composable
fun Modifier.meteorRaised(
    elevation: Dp,
    shape: Shape,
    tint: Color = MaterialTheme.colorScheme.primary,
): Modifier {
    if (elevation <= 0.dp) return this
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val ambient = if (dark) {
        lerp(scheme.surface, tint, 0.20f)
    } else {
        lerp(scheme.scrim, tint, 0.20f)
    }
    val spot = if (dark) {
        lerp(scheme.surface, tint, 0.38f)
    } else {
        lerp(scheme.scrim, tint, 0.32f)
    }
    return shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = ambient,
        spotColor = spot,
    )
}
