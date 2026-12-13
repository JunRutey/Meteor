package com.meteor.memory.ui.about

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MotionTokens

/**
 * About page: app identity plus links to the changelog, repository,
 * discussions and the feedback page. The long-form introduction that used to
 * be rendered from `about.md` is gone; user-facing copy lives in strings.xml.
 */
@Composable
fun AboutScreen(
    versionName: String,
    onOpenChangelog: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenDiscussions: () -> Unit,
    onOpenFeedback: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    AboutPage(
        title = stringResource(R.string.about_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            // The app name stands on its own: an icon tile in front of it
            // repeated the launcher icon the page has already been reached
            // through, and pushed the version line off the visual centre.
            //
            // No card either. This block is identity, not a list of entries, so
            // a surface around it only cut it off from the page — the same rule
            // DiaryScreenHeader follows for a page header. Without a Surface
            // there is no LocalContentColor to inherit, so both lines take
            // their colour explicitly.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Matches the supporting line of a diary header: 20dp from
                    // the screen edge on top of the list's own 16dp inset.
                    .padding(horizontal = MeteorSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_version, versionName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            MeteorCard(
                modifier = Modifier.padding(top = MeteorSpacing.md),
                contentPadding = MeteorSpacing.xs,
            ) {
                AboutLinkRow(
                    text = stringResource(R.string.about_changelog),
                    accent = accents.amber,
                    onClick = onOpenChangelog,
                )
                AboutHairline()
                AboutLinkRow(
                    text = stringResource(R.string.about_repository),
                    accent = accents.teal,
                    onClick = onOpenRepository,
                )
                AboutHairline()
                AboutLinkRow(
                    text = stringResource(R.string.about_discussions),
                    accent = accents.iris,
                    onClick = onOpenDiscussions,
                )
                AboutHairline()
                AboutLinkRow(
                    text = stringResource(R.string.about_feedback),
                    accent = accents.coral,
                    onClick = onOpenFeedback,
                )
            }
        }
    }
}

/**
 * Feedback sub-page. The issue tracker belongs here rather than on the About
 * page; the second row opens the maintainer's inbox through a mailto intent.
 */
@Composable
fun FeedbackScreen(
    onOpenIssues: () -> Unit,
    onOpenEmail: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    AboutPage(
        title = stringResource(R.string.about_feedback_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            MeteorCard(contentPadding = MeteorSpacing.xs) {
                AboutLinkRow(
                    text = stringResource(R.string.about_feedback_issues),
                    accent = accents.amber,
                    onClick = onOpenIssues,
                )
                AboutHairline()
                AboutLinkRow(
                    text = stringResource(R.string.about_feedback_email),
                    subtitle = SUPPORT_EMAIL,
                    accent = accents.teal,
                    onClick = onOpenEmail,
                )
            }
        }
    }
}

/**
 * Donation page. Alipay opens the maintainer's payment page through an
 * external intent and also shows its own receiving code for scanning; WeChat
 * stays a centred, width-capped appreciation code. Donations never unlock
 * features or data.
 */
@Composable
fun DonateScreen(
    onOpenAlipay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accents = LocalAccents.current
    // Both QR images are decoded off the main thread: an asset decode is disk
    // plus a bitmap inflate, and doing it in `remember` stalled the page's first
    // frame. Null renders as "no code" for one composition, which the layout
    // already handles.
    val alipayCode = rememberDonateCode(context, ALIPAY_CODE_ASSET)
    val wechatCode = rememberDonateCode(context, WECHAT_CODE_ASSET)

    AboutPage(
        title = stringResource(R.string.about_donate),
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            MeteorCard(accent = accents.sky) {
                Text(
                    text = stringResource(R.string.about_donate_alipay_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.about_donate_alipay_desc),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp,
                )
                Spacer(Modifier.height(14.dp))
                DonateCode(
                    bitmap = alipayCode,
                    contentDescription = stringResource(R.string.about_donate_alipay_code),
                )
                Button(
                    onClick = onOpenAlipay,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text(
                        text = stringResource(R.string.about_donate_alipay_action),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        item {
            MeteorCard(
                modifier = Modifier.padding(top = MeteorSpacing.md),
                accent = accents.sage,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.about_donate_wechat_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.about_donate_wechat_desc),
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    DonateCode(
                        bitmap = wechatCode,
                        contentDescription = stringResource(R.string.about_donate_wechat_code),
                    )
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.about_donate_note),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = MeteorSpacing.md),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A donation code: centred, capped at 240dp so a tablet does not blow the
 * symbol up to a full screen width, and scaled by the image's own aspect ratio.
 * A missing or undecodable asset falls back to copy instead of a blank block.
 *
 * The white plate is not decoration. A QR symbol needs a light quiet zone around
 * it to be found; the card behind it is `surface`, which is near-black in dark
 * mode, and the asset's own margin is thinner than the four modules the spec
 * asks for. Padding the image onto white keeps the code scannable in both
 * themes.
 */
@Composable
private fun DonateCode(
    bitmap: Bitmap?,
    contentDescription: String,
) {
    if (bitmap == null) {
        Text(
            text = stringResource(R.string.about_donate_unavailable),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        return
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = Modifier
                .widthIn(max = 240.dp)
                .fillMaxWidth()
                .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                .clip(RoundedCornerShape(MeteorRadii.chip))
                .background(Color.White)
                .padding(12.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Shared page shell: back arrow + title above a rounded, scrollable card. */
@Composable
internal fun AboutPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        AboutPageHeader(title = title, onBack = onBack)
        // The page paints no surface of its own: the app-level backdrop shows
        // through and every block below is its own card, so a long page is a
        // stack of tinted sections instead of one big white box.
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/** Clickable row matching the settings row rhythm (16dp inset, 52dp minimum). */
@Composable
internal fun AboutLinkRow(
    text: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    accent: Accent? = null,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = if (animationsEnabled) MotionTokens.bouncy() else snap(),
        label = "about-row-scale",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (accent != null) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent.base),
            )
            Spacer(Modifier.width(MeteorSpacing.md))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            subtitle?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AboutChevron()
    }
}

@Composable
internal fun AboutHairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

@Composable
private fun AboutChevron() {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        Canvas(Modifier.size(22.dp)) {
            val unit = size.width / 24f
            val path = Path().apply {
                moveTo(9f * unit, 6f * unit)
                lineTo(15f * unit, 12f * unit)
                lineTo(9f * unit, 18f * unit)
            }
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
private fun AboutPageHeader(title: String, onBack: () -> Unit) {
    val backLabel = stringResource(R.string.about_back)
    val accents = LocalAccents.current
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp).semantics { contentDescription = backLabel },
        ) {
            val tint = accents.sky.base
            Canvas(Modifier.size(22.dp)) {
                val unit = size.width / 24f
                val path = Path().apply {
                    moveTo(15f * unit, 6f * unit)
                    lineTo(9f * unit, 12f * unit)
                    lineTo(15f * unit, 18f * unit)
                }
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

internal fun readAsset(context: Context, path: String): String? = runCatching {
    context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}.getOrNull()

/** Asset paths of the two donation codes; labels live in strings.xml. */
private const val ALIPAY_CODE_ASSET = "donate_alipay.png"
private const val WECHAT_CODE_ASSET = "donate.png"

private fun readDonateCode(context: Context, path: String): Bitmap? = runCatching {
    context.assets.open(path).use { BitmapFactory.decodeStream(it) }
}.getOrNull()

/** [readDonateCode] off the main thread; null until the decode lands. */
@Composable
private fun rememberDonateCode(context: Context, path: String): Bitmap? {
    var bitmap by remember(path) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(context, path) {
        bitmap = withContext(Dispatchers.IO) { readDonateCode(context, path) }
    }
    return bitmap
}
