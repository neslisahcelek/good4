package com.good4.community

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Instagram's camera outline, drawn here because Material icons have no brand marks. Tinted by `Icon`. */
internal val InstagramGlyph: ImageVector by lazy {
    ImageVector.Builder("Instagram", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
            moveTo(7.5f, 2.5f); horizontalLineTo(16.5f)
            arcTo(5f, 5f, 0f, false, true, 21.5f, 7.5f); verticalLineTo(16.5f)
            arcTo(5f, 5f, 0f, false, true, 16.5f, 21.5f); horizontalLineTo(7.5f)
            arcTo(5f, 5f, 0f, false, true, 2.5f, 16.5f); verticalLineTo(7.5f)
            arcTo(5f, 5f, 0f, false, true, 7.5f, 2.5f); close()
        }
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f) {
            moveTo(16f, 12f)
            arcTo(4f, 4f, 0f, true, true, 8f, 12f)
            arcTo(4f, 4f, 0f, true, true, 16f, 12f); close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(18.6f, 6.4f)
            arcTo(1.2f, 1.2f, 0f, true, true, 16.2f, 6.4f)
            arcTo(1.2f, 1.2f, 0f, true, true, 18.6f, 6.4f); close()
        }
    }.build()
}
