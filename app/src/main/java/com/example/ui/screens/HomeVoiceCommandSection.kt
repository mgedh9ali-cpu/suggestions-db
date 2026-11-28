package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusConnected
import com.example.ui.viewmodel.HomeVoiceProcessingStage
import com.example.ui.viewmodel.HomeVoiceUiState

@Composable
fun HomeVoiceCommandButton(
    voiceState: HomeVoiceUiState,
    onStartRecording: () -> Unit,
    onStopAndExecute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isRecording = voiceState is HomeVoiceUiState.Recording
    val isProcessing = voiceState is HomeVoiceUiState.Processing

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartRecording()
        } else {
            Toast.makeText(
                context,
                strings.voiceCommandMicPermissionNeeded,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "home_voice_pulse")
    val scale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.05f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_btn_scale"
    )

    FilledTonalButton(
        onClick = {
            if (isRecording) {
                onStopAndExecute()
            } else if (!isProcessing) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    onStartRecording()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        enabled = !isProcessing,
        colors = if (isRecording) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        } else {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        modifier = modifier
            .scale(scale)
            .heightIn(min = 48.dp)
            .testTag("home_gemini_voice_button")
    ) {
        if (isProcessing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = strings.voiceCommandButtonLabel,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (isRecording) strings.voiceCommandStopLabel else strings.voiceCommandButtonLabel,
            maxLines = 1
        )
        if (!isRecording && !isProcessing) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun HomeVoiceStatusCard(
    voiceState: HomeVoiceUiState,
    onStopAndExecute: () -> Unit,
    onCancelRecording: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val visible = voiceState !is HomeVoiceUiState.Idle

    AnimatedVisibility(visible = visible, modifier = modifier) {
        val containerColor = when (voiceState) {
            is HomeVoiceUiState.Recording -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
            is HomeVoiceUiState.Processing -> MaterialTheme.colorScheme.secondaryContainer
            is HomeVoiceUiState.Success -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            is HomeVoiceUiState.Error -> MaterialTheme.colorScheme.errorContainer
            HomeVoiceUiState.Idle -> MaterialTheme.colorScheme.surfaceContainer
        }

        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_voice_status_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        when (voiceState) {
                            is HomeVoiceUiState.Recording -> {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = strings.voiceCommandRecording,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            is HomeVoiceUiState.Processing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = when (voiceState.stage) {
                                        HomeVoiceProcessingStage.TRANSCRIBING -> strings.voiceCommandTranscribing
                                        HomeVoiceProcessingStage.INTERPRETING -> strings.voiceCommandUnderstanding
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            is HomeVoiceUiState.Success -> {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusConnected
                                )
                                Text(
                                    text = strings.voiceCommandSuccessTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            is HomeVoiceUiState.Error -> {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = strings.voiceCommandErrorTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            HomeVoiceUiState.Idle -> Unit
                        }
                    }

                    if (voiceState is HomeVoiceUiState.Success || voiceState is HomeVoiceUiState.Error) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("home_voice_dismiss_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancel
                            )
                        }
                    }
                }

                when (voiceState) {
                    is HomeVoiceUiState.Recording -> {
                        Text(
                            text = strings.voiceCommandHint,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onStopAndExecute,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("home_voice_execute_btn")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.voiceCommandStopLabel)
                            }
                            OutlinedButton(
                                onClick = onCancelRecording,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("home_voice_cancel_btn")
                            ) {
                                Text(strings.cancel)
                            }
                        }
                    }
                    is HomeVoiceUiState.Processing -> {
                        if (voiceState.transcript.isNotBlank()) {
                            Text(
                                text = "${strings.voiceCommandHeardLabel}: \"${voiceState.transcript}\"",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    is HomeVoiceUiState.Success -> {
                        if (voiceState.transcript.isNotBlank()) {
                            Text(
                                text = "${strings.voiceCommandHeardLabel}: \"${voiceState.transcript}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Text(
                            text = voiceState.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    is HomeVoiceUiState.Error -> {
                        if (voiceState.transcript.isNotBlank()) {
                            Text(
                                text = "${strings.voiceCommandHeardLabel}: \"${voiceState.transcript}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = voiceState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("home_voice_retry_btn")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.voiceCommandRetry)
                        }
                    }
                    HomeVoiceUiState.Idle -> Unit
                }
            }
        }
    }
}
