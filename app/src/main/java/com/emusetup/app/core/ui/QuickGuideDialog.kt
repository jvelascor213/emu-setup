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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private data class GuideStepItem(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val shortcutLabel: String,
    val targetTabIndex: Int? = null, // null = abrir Configuración
    val opensSettings: Boolean = false
)

/**
 * Guía interactiva paso a paso en orden recomendado de instalación, configuración y prueba,
 * con accesos directos (shortcuts) a cada sección de la app.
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
            title = "Inicio · Permisos y pantalla",
            description = "Activa el permiso de archivos (para crear tus carpetas) y el de instalar apps. Luego confirma si tu consola tiene 1 o 2 pantallas físicas para elegir las versiones correctas.",
            shortcutLabel = "Quedarme en Inicio",
            targetTabIndex = 0
        ),
        GuideStepItem(
            stepNumber = 2,
            title = "Carpetas · Elegir memoria y crear estructura",
            description = "Selecciona Memoria interna o tarjeta microSD y pulsa \"Crear carpetas de emulación\". Esto crea las carpetas de juegos (ROMs), BIOS, partidas y respaldos sin borrar nada que ya tengas.",
            shortcutLabel = "Ir a Carpetas",
            targetTabIndex = 1
        ),
        GuideStepItem(
            stepNumber = 3,
            title = "Emuladores · Descargar e instalar",
            description = "Descarga e instala los emuladores que necesites. Puedes cambiar entre vista Cuadrícula o Lista, buscar actualizaciones y abrir cada app desde aquí.",
            shortcutLabel = "Ir a Emuladores",
            targetTabIndex = 2
        ),
        GuideStepItem(
            stepNumber = 4,
            title = "Mandos · Comprobar controles",
            description = "Verifica que tu control integrado o mando Bluetooth aparezca conectado. Si usas 2 mandos, aquí puedes elegir cuál será el Jugador 1 antes de configurar.",
            shortcutLabel = "Ir a Mandos",
            targetTabIndex = 3
        ),
        GuideStepItem(
            stepNumber = 5,
            title = "Configurar · Aplicar ajustes y controles",
            description = "Ejecuta la configuración guiada: la app ajusta automáticamente lo que Android permite, prepara archivos listos para importar en los asistidos y te da las rutas copiables para los manuales.",
            shortcutLabel = "Ir a Configurar",
            targetTabIndex = 4
        ),
        GuideStepItem(
            stepNumber = 6,
            title = "BIOS / Keys · Revisar antes de jugar",
            description = "Cuando copies tus propios archivos de sistema/BIOS en tus carpetas, usa esta pestaña para comprobar si están completos y correctos antes de probar tus juegos.",
            shortcutLabel = "Ir a BIOS / Keys",
            targetTabIndex = 5
        ),
        GuideStepItem(
            stepNumber = 7,
            title = "Saves · Respaldar y restaurar partidas",
            description = "Cuando ya estés jugando, respalda tus partidas por emulador o todas juntas en una carpeta local, en tu Google Drive o compartiendo el archivo ZIP.",
            shortcutLabel = "Ir a Saves",
            targetTabIndex = 6
        ),
        GuideStepItem(
            stepNumber = 8,
            title = "Configuración (Engrane) · Actualizar app y soporte",
            description = "Desde el engrane arriba a la derecha puedes actualizar Emu Setup (About → Versión, con opción Beta) y consultar registros o diagnósticos técnicos (Developer).",
            shortcutLabel = "Abrir Configuración",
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
                            text = "Guía paso a paso de Emu Setup",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmuPalette.TextPrimary
                        )
                        Text(
                            text = "Sigue este orden para instalar, configurar y probar tu consola sin perderte.",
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
                        Text("Cerrar")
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
                                    Text(step.shortcutLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
