package com.andle.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.andle.core.designsystem.R
import com.andle.core.designsystem.theme.AndleLogoPlate

/**
 * The Andle mark: the green Android mascot with a leaf and a bite, mounted on a light plate so its
 * dark lower gradient stays legible on light and dark surfaces alike.
 */
@Composable
fun AndleLogo(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    val shape = RoundedCornerShape(percent = 28)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(AndleLogoPlate)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.andle_logo),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}
