package com.meteor.memory.ui.life

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteor.memory.R
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorIconTile
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MotionTokens

private const val STEP_FEATURES = 0
private const val STEP_PRIVACY = 1
private const val STEP_PERMISSIONS = 2
private const val STEP_BIRTH_DATE = 3
private const val STEP_COUNT = STEP_BIRTH_DATE + 1

@Composable
fun OnboardingFlowScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val accents = LocalAccents.current
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(STEP_FEATURES) }
    var selectedProfile by remember { mutableStateOf<BirthProfile?>(null) }

    val requestNotificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        step = STEP_BIRTH_DATE
    }

    // Each step tints the page with its own accent, so the progress dots, the
    // brand tile and the step label always agree about where the flow is.
    val stepAccent = accents.at(step)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MeteorIconTile(accent = stepAccent, size = 44.dp) {
                Text(
                    text = "✦",
                    color = stepAccent.onContainer,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.onboarding_step, step + 1),
                    style = MaterialTheme.typography.labelMedium,
                    color = stepAccent.base,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val animationsEnabled = LocalAnimationsEnabled.current
            repeat(STEP_COUNT) { index ->
                val filled by animateColorAsState(
                    targetValue = if (index <= step) stepAccent.base else
                        MaterialTheme.colorScheme.outlineVariant,
                    animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
                    label = "onboarding-step-dot",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(
                            color = filled,
                            shape = CircleShape,
                        ),
                )
            }
        }

        MeteorCard(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            accent = stepAccent,
            shape = RoundedCornerShape(MeteorRadii.sheet),
            contentPadding = 20.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (step) {
                    STEP_FEATURES -> OnboardingTextPage(
                        title = stringResource(R.string.onboarding_intro_title),
                        body = stringResource(R.string.onboarding_intro_body),
                        button = stringResource(R.string.onboarding_continue),
                        onContinue = { step = STEP_PRIVACY },
                        modifier = Modifier.fillMaxSize(),
                    )

                    STEP_PRIVACY -> OnboardingTextPage(
                        title = stringResource(R.string.onboarding_privacy_title),
                        body = stringResource(R.string.onboarding_privacy_body),
                        button = stringResource(R.string.onboarding_continue),
                        onContinue = { step = STEP_PERMISSIONS },
                        modifier = Modifier.fillMaxSize(),
                    )

                    STEP_PERMISSIONS -> OnboardingPermissionsPage(
                        canRequestPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                        onRequestPermission = {
                            if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                step = STEP_BIRTH_DATE
                            }
                        },
                        onSkip = { step = STEP_BIRTH_DATE },
                        modifier = Modifier.fillMaxSize(),
                    )

                    STEP_BIRTH_DATE -> Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(MeteorSpacing.md),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_birth_title),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_birth_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BirthDatePicker(
                            initialProfile = selectedProfile,
                            onProfileChanged = { selectedProfile = it },
                        )
                        if (selectedProfile == null) {
                            Text(
                                text = stringResource(R.string.birth_date_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (saveState.failed) {
                            Text(
                                text = stringResource(R.string.onboarding_save_failed),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { selectedProfile?.let(viewModel::saveBirthProfile) },
                            enabled = selectedProfile != null && !saveState.saving,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            if (saveState.saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(text = stringResource(R.string.onboarding_save_birth))
                            }
                        }
                        TextButton(
                            onClick = viewModel::skipBirthProfile,
                            enabled = !saveState.saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.onboarding_skip_birth))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingTextPage(
    title: String,
    body: String,
    button: String,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = body,
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        ) {
            Text(text = button)
        }
    }
}

@Composable
private fun OnboardingPermissionsPage(
    canRequestPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.onboarding_permissions_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(
                if (canRequestPermission) {
                    R.string.onboarding_permissions_body
                } else {
                    R.string.onboarding_permissions_not_required
                },
            ),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onRequestPermission,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        ) {
            Text(
                text = stringResource(
                    if (canRequestPermission) {
                        R.string.onboarding_allow_notifications
                    } else {
                        R.string.onboarding_permissions_continue
                    },
                ),
            )
        }
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.onboarding_skip_permission))
        }
    }
}

@Composable
fun OnboardingLoadFailureScreen(onRetry: () -> Unit) {
    val accents = LocalAccents.current
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MeteorCard(
                modifier = Modifier.fillMaxWidth(),
                accent = accents.coral,
                shape = RoundedCornerShape(MeteorRadii.sheet),
                contentPadding = MeteorSpacing.xl,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_load_failed),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(MeteorSpacing.lg))
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text(text = stringResource(R.string.life_retry))
                    }
                }
            }
        }
    }
}
