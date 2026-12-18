package com.emusetup.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.emusetup.app.R

private data class GuideStepItem(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val shortcutLabel: String,
    val targetTabIndex: Int? = null,
    val opensSettings: Boolean = false
)

/**
 * Guía interactiva paso a paso en orden recomendado de instalación, configuración y prueba,
 * con accesos directos (shortcuts) a cada sección de la app. Localizada en ES / EN.
 */
@Composable
fun QuickGuideDialog(
    onDismiss: () -> Unit,
    onNavigateToTab: (Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val steps = listOf(
        GuideStepItem(
            stepNumber = 1,
            title = stringResource(R.string.guide_step1_title),
            description = stringResource(R.string.guide_step1_desc),
            shortcutLabel = stringResource(R.string.guide_step1_btn),
            targetTabIndex = 0
        ),
        GuideStepItem(
            stepNumber = 2,
            title = stringResource(R.string.guide_step2_title),
            description = stringResource(R.string.guide_step2_desc),
            shortcutLabel = stringResource(R.string.guide_step2_btn),
            targetTabIndex = 1
        ),
        GuideStepItem(
            stepNumber = 3,
            title = stringResource(R.string.guide_step3_title),
            description = stringResource(R.string.guide_step3_desc),
            shortcutLabel = stringResource(R.string.guide_step3_btn),
            targetTabIndex = 2
        ),
        GuideStepItem(
            stepNumber = 4,
            title = stringResource(R.string.guide_step4_title),
            description = stringResource(R.string.guide_step4_desc),
            shortcutLabel = stringResource(R.string.guide_step4_btn),
            targetTabIndex = 3
        ),
        GuideStepItem(
            stepNumber = 5,
            title = stringResource(R.string.guide_step5_title),
            description = stringResource(R.string.guide_step5_desc),
            shortcutLabel = stringResource(R.string.guide_step5_btn),
            targetTabIndex = 4
        ),
        GuideStepItem(
            stepNumber = 6,
            title = stringResource(R.string.guide_step6_title),
            description = stringResource(R.string.guide_step6_desc),
            shortcutLabel = stringResource(R.string.guide_step6_btn),
            targetTabIndex = 5
        ),
        GuideStepItem(
            stepNumber = 7,
            title = stringResource(R.string.guide_step7_title),
            description = stringResource(R.string.guide_step7_desc),
            shortcutLabel = stringResource(R.string.guide_step7_btn),
            targetTabIndex = 6
        ),
        GuideStepItem(
            stepNumber = 8,
            title = stringResource(R.string.guide_step8_title),
            description = stringResource(R.string.guide_step8_desc),
            shortcutLabel = stringResource(R.string.guide_step8_btn),
            opensSettings = true
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = EmuPalette.CardBg,
            border = BorderStroke(1.dp, EmuPalette.BorderStrong),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.guide_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmuPalette.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.guide_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) {
                        Text(stringResource(R.string.common_close))
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(steps, key = { it.stepNumber }) { step ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EmuPalette.InnerPanelBg,
                            border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(EmuPalette.AccentSelectedBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${step.stepNumber}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = EmuPalette.AccentBlue
                                        )
                                    }
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = EmuPalette.TextPrimary
                                    )
                                }
                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmuPalette.TextSecondary
                                )
                                Button(
                                    onClick = {
                                        onDismiss()
                                        if (step.opensSettings) {
                                            onOpenSettings()
                                        } else if (step.targetTabIndex != null) {
                                            onNavigateToTab(step.targetTabIndex)
                                        }
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmuPalette.AccentBlue,
                                        contentColor = EmuPalette.AccentBlueDarkText
                                    )
                                ) {
                                    Text(
                                        step.shortcutLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
