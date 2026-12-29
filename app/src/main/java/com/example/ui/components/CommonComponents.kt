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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.TeamLogoResolver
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
    val context = LocalContext.current
    val resolvedUrl = remember(logoUrl, teamName) {
        if (logoUrl.isNotBlank()) logoUrl else TeamLogoResolver.resolveLogoUrl(teamName)
    }
    val initials = remember(teamName) { TeamLogoResolver.extractInitials(teamName) }
    val badgeColor = remember(teamName) { Color(TeamLogoResolver.deterministicColorArgb(teamName)) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BgCardDark)
            .border(1.dp, BorderSlate, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedUrl.isNotBlank()) {
            val request = remember(context, resolvedUrl) {
                ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCacheKey(resolvedUrl)
                    .diskCacheKey(resolvedUrl)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = stringResource(R.string.cd_team_logo, teamName),
                modifier = Modifier
                    .size(size - 4.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Fit,
                loading = {
                    TeamLogoLoadingPlaceholder(initials = initials, size = size)
                },
                error = {
                    TeamInitialsBadge(
                        initials = initials,
                        backgroundColor = badgeColor,
                        size = size,
                        contentDescription = stringResource(R.string.cd_team_logo, teamName)
                    )
                }
            )
        } else {
            TeamInitialsBadge(
                initials = initials,
                backgroundColor = badgeColor,
                size = size,
                contentDescription = stringResource(R.string.cd_team_logo, teamName)
            )
        }
    }
}

@Composable
private fun TeamLogoLoadingPlaceholder(
    initials: String,
    size: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(BgCardDark),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.34f).coerceIn(9f, 14f).sp,
                color = TextSecondary.copy(alpha = 0.55f)
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun TeamInitialsBadge(
    initials: String,
    backgroundColor: Color,
    size: Dp,
    contentDescription: String?
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        backgroundColor,
                        backgroundColor.copy(alpha = 0.78f)
                    )
                )
            )
            .border(1.dp, BorderSlate, CircleShape)
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.36f).coerceIn(10f, 15f).sp,
                color = Color.White,
                letterSpacing = 0.4.sp
            ),
            maxLines = 1
        )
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
