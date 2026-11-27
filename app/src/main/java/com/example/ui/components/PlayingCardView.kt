package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.Card
import com.example.ui.theme.BrassAntique
import com.example.ui.theme.BrassBright
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPeg
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.IvoryBorder
import com.example.ui.theme.IvoryCard
import com.example.ui.theme.IvoryWarm
import com.example.ui.theme.PlayfairDisplayFontFamily

@Composable
fun PlayingCardView(
    card: Card,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    height: Dp = 94.dp,
    selected: Boolean = false,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val liftY by animateDpAsState(
        targetValue = if (selected) (-14).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_lift"
    )
    val inkColor = if (card.suit.isRed) CrimsonPeg else InkCharcoal
    val borderColor = when {
        selected -> BrassBright
        highlighted -> BrassAntique
        else -> IvoryBorder
    }
    val borderWidth = if (selected) 2.5.dp else if (highlighted) 1.5.dp else 1.dp
    val shape = RoundedCornerShape(10.dp)

    val interactiveModifier = if (onClick != null) {
        Modifier
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("card_${card.code}")
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .offset(y = liftY)
            .width(width)
            .height(height)
            .shadow(
                elevation = if (selected) 12.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = if (selected) BrassBright.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.45f)
            )
            .alpha(if (enabled) 1f else 0.48f)
            .semantics { contentDescription = card.contentDescription }
            .then(interactiveModifier),
        shape = shape,
        color = IvoryCard,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(IvoryCard, IvoryWarm)
                    )
                )
                .padding(horizontal = 5.dp, vertical = 4.dp)
        ) {
            // Top-left corner index
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((-3).dp)
            ) {
                Text(
                    text = card.rank.shortLabel,
                    fontFamily = PlayfairDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (width >= 60.dp) 15.sp else 12.sp,
                    color = inkColor,
                    lineHeight = if (width >= 60.dp) 16.sp else 13.sp
                )
                Text(
                    text = card.suit.symbol,
                    fontSize = if (width >= 60.dp) 13.sp else 10.sp,
                    color = inkColor,
                    lineHeight = if (width >= 60.dp) 13.sp else 10.sp
                )
            }

            // Center suit medallion
            Text(
                text = card.suit.symbol,
                fontSize = if (width >= 60.dp) 28.sp else 20.sp,
                color = inkColor.copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.Center)
            )

            // Bottom-right corner index
            Text(
                text = card.rank.shortLabel,
                fontFamily = PlayfairDisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (width >= 60.dp) 13.sp else 10.sp,
                color = inkColor.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}

@Composable
fun CardBackView(
    modifier: Modifier = Modifier,
    width: Dp = 50.dp,
    height: Dp = 74.dp,
    label: String? = null
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(CrimsonDeep)
            .border(1.2.dp, BrassAntique.copy(alpha = 0.85f), shape)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_card_back_pattern_1795665635979),
            contentDescription = stringResource(id = R.string.cd_card_back),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (!label.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = BrassBright,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
