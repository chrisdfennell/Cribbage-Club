package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrassAntique
import com.example.ui.theme.BrassBright
import com.example.ui.theme.BrassInk
import com.example.ui.theme.BrassMuted
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPeg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextOnDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.WalnutDark
import com.example.ui.theme.WalnutGrain
import com.example.ui.theme.WalnutLight
import com.example.ui.theme.WalnutMedium
import kotlin.math.PI
import kotlin.math.sin

/**
 * Tracks a player's two physical Cribbage pegs (Peg A and Peg B) so that every time the
 * player scores, the trailing peg physically lifts off the walnut board, leaps in a smooth
 * parabolic arc over the stationary front peg, and drops into the new score hole with a
 * landing ring pulse.
 */
@Stable
private class TwoPegAnimator(initialFront: Int, initialBack: Int) {
    var pegAHole by mutableIntStateOf(initialFront)
    var pegBHole by mutableIntStateOf(initialBack)
    var frontIsA by mutableStateOf(true)

    var leapFromHole by mutableIntStateOf(initialBack)
    var leapToHole by mutableIntStateOf(initialFront)
    var leapingPegIsA by mutableStateOf(false)
    var lastGain by mutableIntStateOf((initialFront - initialBack).coerceAtLeast(0))

    val leapProgress = Animatable(1f)
    val landingRipple = Animatable(1f)

    suspend fun onScoreChanged(newFront: Int, newBack: Int) {
        val currentFront = if (frontIsA) pegAHole else pegBHole
        if (newFront == currentFront && newBack == (if (frontIsA) pegBHole else pegAHole)) {
            return
        }

        // Full reset (e.g., new game started)
        if (newFront == 0 && newBack == 0) {
            pegAHole = 0
            pegBHole = 0
            frontIsA = true
            lastGain = 0
            leapProgress.snapTo(1f)
            landingRipple.snapTo(1f)
            return
        }

        if (newFront > currentFront) {
            // Authentic Cribbage leapfrog: the trailing peg lifts and jumps over the current front peg
            val movingA = !frontIsA
            val startHole = if (movingA) pegAHole else pegBHole
            leapFromHole = startHole
            leapToHole = newFront
            leapingPegIsA = movingA
            lastGain = (newFront - currentFront).coerceAtLeast(1)

            // Keep the old front peg anchored at newBack (previous front score)
            if (movingA) {
                pegBHole = newBack
            } else {
                pegAHole = newBack
            }

            leapProgress.snapTo(0f)
            leapProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )

            // Finalize resting holes: leaping peg becomes the new front peg
            if (movingA) {
                pegAHole = newFront
                frontIsA = true
            } else {
                pegBHole = newFront
                frontIsA = false
            }

            // Trigger landing glow ring
            landingRipple.snapTo(0f)
            landingRipple.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        } else {
            // Re-sync / direct state load without leap
            pegAHole = newFront
            pegBHole = newBack
            frontIsA = true
            lastGain = (newFront - newBack).coerceAtLeast(0)
            leapProgress.snapTo(1f)
            landingRipple.snapTo(1f)
        }
    }
}

/**
 * Handcrafted interactive 121-hole (or 61-hole Sprint) Walnut Cribbage Pegboard.
 *
 * Visual & Animation Features:
 * - Continuous 3-street serpentine track (1-40, 41-80, 81-120) with brass-inlaid hairpin U-turns
 *   and a centered 121st Finish Crest hole.
 * - Engraved brass street landmarks (START, 30, 60, 90, 120, 121) plus Skunk (S @ 91) and
 *   Double-Skunk (SS @ 61) markers.
 * - Two physical pegs per player (Brass for Seat 0 / You, Ruby Crimson for Seat 1 / Opponent)
 *   using true Cribbage leapfrog physics: trailing peg lifts with a parabolic arc and widened
 *   elevation shadow over the stationary front peg, landing with a metallic pulse ring.
 * - Tap the board to expand/collapse a detailed Peg Ledger showing front/back hole numbers and
 *   skunk line progress.
 */
@Composable
fun CribbageBoardCanvas(
    myName: String,
    opponentName: String,
    myScore: Int,
    myBackPeg: Int,
    opponentScore: Int,
    opponentBackPeg: Int,
    myIsDealer: Boolean,
    targetScore: Int,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false
) {
    val myAnimator = remember { TwoPegAnimator(myScore, myBackPeg) }
    val oppAnimator = remember { TwoPegAnimator(opponentScore, opponentBackPeg) }
    var isExpanded by remember { mutableStateOf(initiallyExpanded) }

    LaunchedEffect(myScore, myBackPeg) {
        myAnimator.onScoreChanged(myScore, myBackPeg)
    }
    LaunchedEffect(opponentScore, opponentBackPeg) {
        oppAnimator.onScoreChanged(opponentScore, opponentBackPeg)
    }

    val textMeasurer = rememberTextMeasurer()
    val boardDescription = stringResource(id = R.string.cd_pegboard)
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, shape)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(WalnutMedium, WalnutDark, WalnutGrain, WalnutMedium)
                )
            )
            .border(1.6.dp, BrassAntique.copy(alpha = 0.72f), shape)
            .clickable(
                role = Role.Button,
                onClick = { isExpanded = !isExpanded }
            )
            .animateContentSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics {
                contentDescription = "$boardDescription. $myName $myScore, $opponentName $opponentScore of $targetScore."
            }
            .testTag("cribbage_pegboard")
    ) {
        // Top Score Header Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerPegBadge(
                name = myName,
                score = myScore,
                backPeg = myBackPeg,
                targetScore = targetScore,
                pegColor = BrassBright,
                isDealer = myIsDealer,
                alignEnd = false,
                modifier = Modifier.weight(1f)
            )

            // Center Target & Expand Indicator Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(WalnutDark.copy(alpha = 0.88f))
                    .border(1.dp, BrassMuted.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "TO $targetScore",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = BrassBright
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse pegboard details" else "Expand pegboard details",
                    tint = BrassAntique,
                    modifier = Modifier.size(14.dp)
                )
            }

            PlayerPegBadge(
                name = opponentName,
                score = opponentScore,
                backPeg = opponentBackPeg,
                targetScore = targetScore,
                pegColor = CrimsonPeg,
                isDealer = !myIsDealer,
                alignEnd = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        val boardHeight = if (isExpanded) 138.dp else 104.dp

        // Heirloom Walnut Continuous-Track Pegboard Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(boardHeight)
        ) {
            val totalStreetHoles = if (targetScore == 61) 60 else 120
            val streets = if (targetScore == 61) 2 else 3
            val holesPerStreet = totalStreetHoles / streets // 30 or 40

            val outerInset = 3.dp.toPx()
            val arcMarginX = 24.dp.toPx()
            val padTop = 18.dp.toPx()
            val padBottom = 16.dp.toPx()
            val trackW = (size.width - arcMarginX * 2f).coerceAtLeast(24f)
            val trackH = (size.height - padTop - padBottom).coerceAtLeast(24f)
            val streetSpacing = if (streets > 1) trackH / (streets - 1) else 0f
            val laneSep = if (isExpanded) 5.2.dp.toPx() else 4.2.dp.toPx()
            val holeRadius = when {
                targetScore == 61 && isExpanded -> 2.4.dp.toPx()
                targetScore == 61 -> 2.0.dp.toPx()
                isExpanded -> 1.85.dp.toPx()
                else -> 1.55.dp.toPx()
            }

            // 1. Recessed beveled walnut board inlay & warm woodgrain streaks
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF341E11), Color(0xFF25140B), Color(0xFF331D10))
                ),
                topLeft = Offset(outerInset, 1.dp.toPx()),
                size = Size(size.width - outerInset * 2f, size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            for (g in 1..6) {
                val gy = size.height * (g / 7f)
                drawLine(
                    color = WalnutLight.copy(alpha = if (g % 2 == 0) 0.16f else 0.09f),
                    start = Offset(outerInset + 6.dp.toPx(), gy),
                    end = Offset(size.width - outerInset - 6.dp.toPx(), gy),
                    strokeWidth = (if (g % 2 == 0) 1.4f else 0.8f).dp.toPx()
                )
            }
            drawRoundRect(
                color = BrassAntique.copy(alpha = 0.48f),
                topLeft = Offset(outerInset, 1.dp.toPx()),
                size = Size(size.width - outerInset * 2f, size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.1.dp.toPx())
            )

            // Helper: compute hole center with subtle 5-hole block rhythm
            fun holeCenter(holeNumber: Int, laneOffset: Float): Offset {
                val clamped = holeNumber.coerceIn(0, targetScore)
                // Start / Home holes to the left of hole #1
                if (clamped == 0) {
                    return Offset(arcMarginX - 11.dp.toPx(), padTop + laneOffset)
                }
                // 121st (or 61st) Finishing Victory Crest hole at the end of the final street
                if (clamped >= targetScore) {
                    val lastStreet = streets - 1
                    val endY = padTop + lastStreet * streetSpacing
                    val endX = if (lastStreet % 2 == 0) {
                        arcMarginX + trackW + 12.dp.toPx()
                    } else {
                        arcMarginX - 12.dp.toPx()
                    }
                    return Offset(endX, endY)
                }

                val zeroBased = clamped - 1
                val street = (zeroBased / holesPerStreet).coerceAtMost(streets - 1)
                val posInStreet = zeroBased % holesPerStreet
                // Add slight visual grouping every 5 holes (8 blocks of 5 on 40-hole street)
                val blockIdx = posInStreet / 5
                val blocksPerStreet = holesPerStreet / 5
                val weightedPos = posInStreet + blockIdx * 0.45f
                val maxWeighted = (holesPerStreet - 1) + (blocksPerStreet - 1) * 0.45f
                val t = (weightedPos / maxWeighted.coerceAtLeast(1f)).coerceIn(0f, 1f)

                val normalizedX = if (street % 2 == 0) t else (1f - t)
                val baseY = padTop + street * streetSpacing
                return Offset(arcMarginX + normalizedX * trackW, baseY + laneOffset)
            }

            // 2. Brass inlaid track grooves + hairpin U-turn arcs connecting streets
            val grooveStroke = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round)
            val grooveColor = BrassMuted.copy(alpha = 0.34f)
            for (s in 0 until streets) {
                val sy = padTop + s * streetSpacing
                drawLine(
                    color = grooveColor,
                    start = Offset(arcMarginX, sy - laneSep),
                    end = Offset(arcMarginX + trackW, sy - laneSep),
                    strokeWidth = 0.75.dp.toPx()
                )
                drawLine(
                    color = grooveColor,
                    start = Offset(arcMarginX, sy + laneSep),
                    end = Offset(arcMarginX + trackW, sy + laneSep),
                    strokeWidth = 0.75.dp.toPx()
                )
            }
            // Right hairpin turn connecting Street 0 -> Street 1
            if (streets >= 2) {
                val midY = padTop + streetSpacing * 0.5f
                val outerR = streetSpacing * 0.5f + laneSep
                val innerR = (streetSpacing * 0.5f - laneSep).coerceAtLeast(2f)
                val centerX = arcMarginX + trackW
                drawArc(
                    color = BrassAntique.copy(alpha = 0.48f),
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(centerX - outerR, midY - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = grooveStroke
                )
                drawArc(
                    color = BrassAntique.copy(alpha = 0.36f),
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(centerX - innerR, midY - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = grooveStroke
                )
            }
            // Left hairpin turn connecting Street 1 -> Street 2
            if (streets >= 3) {
                val midY = padTop + streetSpacing * 1.5f
                val outerR = streetSpacing * 0.5f + laneSep
                val innerR = (streetSpacing * 0.5f - laneSep).coerceAtLeast(2f)
                val centerX = arcMarginX
                drawArc(
                    color = BrassAntique.copy(alpha = 0.48f),
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(centerX - outerR, midY - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = grooveStroke
                )
                drawArc(
                    color = BrassAntique.copy(alpha = 0.36f),
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(centerX - innerR, midY - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = grooveStroke
                )
            }

            // 3. Draw Start holes (0), all 120 (or 60) street holes, 5-hole brass frets, and Skunk lines
            val startMy = holeCenter(0, -laneSep)
            val startOpp = holeCenter(0, laneSep)
            drawCircle(color = Color(0xFF120905), radius = holeRadius * 1.15f, center = startMy)
            drawCircle(color = Color(0xFF120905), radius = holeRadius * 1.15f, center = startOpp)
            drawCircle(
                color = BrassMuted.copy(alpha = 0.55f),
                radius = holeRadius * 1.45f,
                center = startMy,
                style = Stroke(0.7.dp.toPx())
            )
            drawCircle(
                color = BrassMuted.copy(alpha = 0.55f),
                radius = holeRadius * 1.45f,
                center = startOpp,
                style = Stroke(0.7.dp.toPx())
            )

            val engravedStyle = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (isExpanded) 8.sp else 7.sp,
                color = BrassAntique.copy(alpha = 0.85f)
            )
            val skunkStyle = engravedStyle.copy(color = CrimsonPeg)

            for (h in 1..totalStreetHoles) {
                val myH = holeCenter(h, -laneSep)
                val oppH = holeCenter(h, laneSep)

                // Brass 5-hole divider fret line
                if (h % 5 == 0 && h % holesPerStreet != 0) {
                    val nextH = holeCenter(h + 1, 0f)
                    val midX = (myH.x + nextH.x) * 0.5f
                    val isDoubleSkunk = (targetScore == 121 && h == 60)
                    val isSkunk = (targetScore == 121 && h == 90) || (targetScore == 61 && h == 45)
                    val fretColor = if (isSkunk || isDoubleSkunk) {
                        CrimsonPeg.copy(alpha = 0.92f)
                    } else {
                        BrassAntique.copy(alpha = 0.42f)
                    }
                    drawLine(
                        color = fretColor,
                        start = Offset(midX, myH.y - 4.5.dp.toPx()),
                        end = Offset(midX, oppH.y + 4.5.dp.toPx()),
                        strokeWidth = if (isSkunk || isDoubleSkunk) 1.7.dp.toPx() else 0.85.dp.toPx()
                    )

                    // Engrave Skunk / Landmark numerals
                    val label = when {
                        isDoubleSkunk -> "SS"
                        isSkunk -> "S"
                        h == 30 || h == 90 || (isExpanded && h % 20 == 0) -> "$h"
                        else -> null
                    }
                    if (label != null) {
                        val measured = textMeasurer.measure(label, if (isSkunk || isDoubleSkunk) skunkStyle else engravedStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = midX - measured.size.width * 0.5f,
                                y = myH.y - 13.5.dp.toPx()
                            )
                        )
                    }
                }

                // Drilled wooden peg holes with faint chamfer rim
                drawCircle(color = Color(0xFF120804), radius = holeRadius, center = myH)
                drawCircle(color = Color(0xFF120804), radius = holeRadius, center = oppH)
            }

            // 4. Finish Victory Crest Hole (121 or 61)
            val finishCenter = holeCenter(targetScore, 0f)
            drawCircle(
                color = BrassBright.copy(alpha = 0.22f),
                radius = 7.dp.toPx(),
                center = finishCenter
            )
            drawCircle(
                color = BrassBright,
                radius = 5.5.dp.toPx(),
                center = finishCenter,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(color = Color(0xFF120804), radius = holeRadius * 1.3f, center = finishCenter)

            val finishLabel = textMeasurer.measure("$targetScore", engravedStyle.copy(color = BrassBright))
            drawText(
                textLayoutResult = finishLabel,
                topLeft = Offset(
                    x = finishCenter.x - finishLabel.size.width * 0.5f,
                    y = finishCenter.y - 15.dp.toPx()
                )
            )

            // 5. Render BOTH players' 2-peg animated pairs (stationary peg + leapfrogging peg!)
            drawAnimatedPlayerPegPair(
                animator = myAnimator,
                laneOffset = -laneSep,
                bodyColor = BrassBright,
                collarColor = BrassAntique,
                specularColor = Color.White,
                holeCenter = ::holeCenter
            )
            drawAnimatedPlayerPegPair(
                animator = oppAnimator,
                laneOffset = laneSep,
                bodyColor = CrimsonPeg,
                collarColor = CrimsonDeep,
                specularColor = Color(0xFFFFC5CC),
                holeCenter = ::holeCenter
            )
        }

        // Expandable Peg Ledger Footer (tap board to inspect exact peg positions & Skunk line)
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                val skunkTarget = if (targetScore == 121) 91 else 46
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(WalnutDark.copy(alpha = 0.72f))
                        .border(1.dp, BrassMuted.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "YOUR PEGS (BRASS)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            color = BrassBright
                        )
                        Text(
                            text = "Front #$myScore • Back #$myBackPeg (+${(myScore - myBackPeg).coerceAtLeast(0)})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextOnDark
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "OPPONENT PEGS (RUBY)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            color = CrimsonPeg
                        )
                        Text(
                            text = "Front #$opponentScore • Back #$opponentBackPeg (+${(opponentScore - opponentBackPeg).coerceAtLeast(0)})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = TextOnDark
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val skunkNote = when {
                    myScore >= skunkTarget && opponentScore >= skunkTarget -> "Both players past the Skunk line ($skunkTarget)"
                    myScore < skunkTarget -> "Skunk line at $skunkTarget (${skunkTarget - myScore} pts to clear)"
                    else -> "Opponent needs ${skunkTarget - opponentScore} pts to avoid Skunk"
                }
                Text(
                    text = skunkNote,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = if (myScore >= skunkTarget) SuccessMint else TextSecondaryDark,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

private fun DrawScope.drawAnimatedPlayerPegPair(
    animator: TwoPegAnimator,
    laneOffset: Float,
    bodyColor: Color,
    collarColor: Color,
    specularColor: Color,
    holeCenter: (Int, Float) -> Offset
) {
    val progress = animator.leapProgress.value
    val ripple = animator.landingRipple.value

    if (progress < 1f) {
        // One peg stays planted; the trailing peg leaps in a parabolic arc over it!
        val stationaryHole = if (animator.leapingPegIsA) animator.pegBHole else animator.pegAHole
        val stationaryPos = holeCenter(stationaryHole, laneOffset)
        drawPhysicalPeg(
            groundPos = stationaryPos,
            liftPx = 0f,
            bodyColor = collarColor,
            collarColor = Color(0xFF1F120A),
            specularColor = bodyColor,
            isFront = false
        )

        val fromPos = holeCenter(animator.leapFromHole, laneOffset)
        val toPos = holeCenter(animator.leapToHole, laneOffset)
        val currentX = fromPos.x + (toPos.x - fromPos.x) * progress
        val currentY = fromPos.y + (toPos.y - fromPos.y) * progress
        val liftPx = sin(progress * PI).toFloat() * 14.dp.toPx()

        drawPhysicalPeg(
            groundPos = Offset(currentX, currentY),
            liftPx = liftPx,
            bodyColor = bodyColor,
            collarColor = collarColor,
            specularColor = specularColor,
            isFront = true
        )
    } else {
        // Both pegs resting cleanly in their holes
        val frontHole = if (animator.frontIsA) animator.pegAHole else animator.pegBHole
        val backHole = if (animator.frontIsA) animator.pegBHole else animator.pegAHole
        val frontPos = holeCenter(frontHole, laneOffset)
        val backPos = holeCenter(backHole, laneOffset)

        // Landing pulse ring when a peg just dropped in
        if (ripple < 1f) {
            val ringRadius = (5.dp.toPx() + ripple * 11.dp.toPx())
            drawCircle(
                color = bodyColor.copy(alpha = (1f - ripple) * 0.85f),
                radius = ringRadius,
                center = frontPos,
                style = Stroke(width = 1.8.dp.toPx())
            )
        }

        // Offset slightly if both pegs sit at start (0) so both are visibly distinct
        val adjustedBack = if (frontHole == backHole) {
            Offset(backPos.x - 4.5.dp.toPx(), backPos.y)
        } else {
            backPos
        }

        drawPhysicalPeg(
            groundPos = adjustedBack,
            liftPx = 0f,
            bodyColor = collarColor,
            collarColor = Color(0xFF1F120A),
            specularColor = bodyColor,
            isFront = false
        )
        drawPhysicalPeg(
            groundPos = frontPos,
            liftPx = 0f,
            bodyColor = bodyColor,
            collarColor = collarColor,
            specularColor = specularColor,
            isFront = true
        )
    }
}

private fun DrawScope.drawPhysicalPeg(
    groundPos: Offset,
    liftPx: Float,
    bodyColor: Color,
    collarColor: Color,
    specularColor: Color,
    isFront: Boolean
) {
    val baseRadius = if (isFront) 4.9.dp.toPx() else 3.8.dp.toPx()
    val scale = 1f + (liftPx / 38.dp.toPx())
    val headRadius = baseRadius * scale
    val headCenter = Offset(groundPos.x, groundPos.y - liftPx)

    // Dynamic ground shadow (shifts & widens as peg lifts off the wood)
    val shadowAlpha = (0.58f - (liftPx / 34.dp.toPx())).coerceIn(0.18f, 0.58f)
    drawCircle(
        color = Color.Black.copy(alpha = shadowAlpha),
        radius = baseRadius * (1.1f + liftPx / 26.dp.toPx()),
        center = Offset(groundPos.x + 1.2.dp.toPx() + liftPx * 0.22f, groundPos.y + 1.8.dp.toPx() + liftPx * 0.12f)
    )

    // Tapered metallic shaft visible when peg is lifted out of the hole
    if (liftPx > 1.5f) {
        drawLine(
            color = collarColor,
            start = headCenter,
            end = Offset(groundPos.x, groundPos.y - liftPx * 0.25f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Metallic peg collar rim
    drawCircle(
        color = collarColor,
        radius = headRadius + 0.7.dp.toPx(),
        center = headCenter
    )
    // Peg spherical head
    drawCircle(
        color = bodyColor,
        radius = headRadius,
        center = headCenter
    )
    // Specular highlight reflection
    drawCircle(
        color = specularColor.copy(alpha = if (isFront) 0.92f else 0.55f),
        radius = headRadius * 0.36f,
        center = Offset(headCenter.x - headRadius * 0.3f, headCenter.y - headRadius * 0.3f)
    )
}

@Composable
private fun PlayerPegBadge(
    name: String,
    score: Int,
    backPeg: Int,
    targetScore: Int,
    pegColor: Color,
    isDealer: Boolean,
    alignEnd: Boolean,
    modifier: Modifier = Modifier
) {
    val lastDelta = (score - backPeg).coerceAtLeast(0)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start
    ) {
        if (!alignEnd) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(pegColor)
                    .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextOnDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDealer) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(BrassBright)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "CRIB",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = BrassInk
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$score / $targetScore",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (score > 0) pegColor else TextSecondaryDark
                )
                if (lastDelta > 0) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "+$lastDelta",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = SuccessMint
                    )
                }
            }
        }

        if (alignEnd) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(pegColor)
                    .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
            )
        }
    }
}
