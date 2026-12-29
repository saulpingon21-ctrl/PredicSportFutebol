package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentCyanDeep
import com.example.ui.theme.BarTrack
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.LogoOrange
import com.example.ui.theme.LogoRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BrandLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(colors = listOf(LogoOrange, LogoRed))
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.topbar_logo_abbr),
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.40f).sp,
                color = Color.White
            )
        )
    }
}

@Composable
fun TeamLogoImage(
    logoUrl: String,
    teamName: String,
    size: Dp = 30.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BgCardDark)
            .border(1.dp, BorderSlate, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (logoUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = stringResource(R.string.cd_team_logo, teamName),
                modifier = Modifier
                    .size(size - 6.dp)
                    .padding(1.dp),
                contentScale = ContentScale.Fit,
                loading = {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(size * 0.55f)
                    )
                },
                error = {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(size * 0.55f)
                    )
                }
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = stringResource(R.string.cd_team_logo, teamName),
                tint = TextSecondary,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

@Composable
fun ProbabilityBar(
    percentage: Int,
    isFavorite: Boolean,
    modifier: Modifier = Modifier
) {
    val fraction = (percentage.coerceIn(0, 100)) / 100f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(BarTrack)
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        if (isFavorite) {
                            Brush.horizontalGradient(listOf(AccentCyanDeep, AccentBlue))
                        } else {
                            Brush.horizontalGradient(listOf(TextSecondary.copy(alpha = 0.55f), TextSecondary.copy(alpha = 0.45f)))
                        }
                    )
            )
        }
    }
}

@Composable
fun DarkCardContainer(
    modifier: Modifier = Modifier,
    backgroundColor: Color = BgCard,
    borderColor: Color = BorderSlate,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        content()
    }
}

@Composable
fun EmptyOrErrorCard(
    title: String,
    message: String,
    primaryButtonLabel: String,
    onPrimaryClick: () -> Unit,
    primaryTestTag: String = "retry_button",
    secondaryButtonLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryTestTag: String = "secondary_action_button",
    modifier: Modifier = Modifier
) {
    DarkCardContainer(
        modifier = modifier,
        backgroundColor = BgCard,
        borderColor = BorderSlate
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentCyan,
                        contentColor = BgMain
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag(primaryTestTag)
                ) {
                    Text(
                        text = primaryButtonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (secondaryButtonLabel != null && onSecondaryClick != null) {
                    Surface(
                        onClick = onSecondaryClick,
                        shape = RoundedCornerShape(12.dp),
                        color = BgCardDark,
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.testTag(secondaryTestTag)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = secondaryButtonLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetricPill(
    label: String,
    value: String,
    accentColor: Color = AccentCyan,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = BgCardDark,
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
        }
    }
}
