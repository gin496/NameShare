package com.example.nameshareapp.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** The app's corner radii. Buttons and chips are capsules. */
object NameShareShapes {
    val Card = RoundedCornerShape(24.dp)
    val Group = RoundedCornerShape(18.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Drawer = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    val Dialog = RoundedCornerShape(28.dp)
    val Row = RoundedCornerShape(14.dp)
    val Control = RoundedCornerShape(10.dp)
    val ControlThumb = RoundedCornerShape(8.dp)
}
