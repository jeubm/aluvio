package com.nuvio.app.features.party.salas

import androidx.compose.material3.AlertDialogDefaults
import com.nuvio.app.core.ui.nuvioPanel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.sala_theme_app
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.SalaPalette
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Null colours mean the app's own theme and gradient. */
internal data class SalaThemeOption(val id: String, val accent: Color?, val background: Color?)

/** Visual themes chosen locally for one room. */
object SalaThemes {
    var read: () -> String = { "" }
    var write: (String) -> Unit = {}
    private var changes by mutableIntStateOf(0)

    internal val options = listOf(
        SalaThemeOption("app", null, null),
        SalaThemeOption("clasico", SalaPalette.clasico.first, SalaPalette.clasico.second),
        SalaThemeOption("noche", SalaPalette.noche.first, SalaPalette.noche.second),
        SalaThemeOption("bosque", SalaPalette.bosque.first, SalaPalette.bosque.second),
        SalaThemeOption("atardecer", SalaPalette.atardecer.first, SalaPalette.atardecer.second),
    )

    internal val default: SalaThemeOption get() = options.first()

    internal fun byId(id: String?): SalaThemeOption = options.firstOrNull { it.id == id } ?: default

    internal fun selectedFor(code: String): SalaThemeOption {
        changes // recompose whoever draws the room when the choice changes
        return byId(decode(read())[code.uppercase()])
    }

    internal fun select(code: String, id: String) {
        val next = decode(read()) + (code.uppercase() to byId(id).id)
        write(encode(next))
        changes++
    }

    internal fun encode(choices: Map<String, String>): String = choices.entries.joinToString("\n") { (code, id) ->
        "${code.filter { it.isLetterOrDigit() }.uppercase()}\t${id.filter { it.isLetterOrDigit() }}"
    }

    internal fun decode(text: String): Map<String, String> = text.lineSequence().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 2 || parts[0].length != 8) return@mapNotNull null
        parts[0].uppercase() to parts[1]
    }.toMap()
}

@Composable
internal fun SalaThemePickerDialog(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        modifier = Modifier.nuvioPanel(AlertDialogDefaults.shape, MaterialTheme.nuvio.colors.surfaceDialog),
        containerColor = Color.Transparent,
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.sala_cancel)) } },
        title = { Text(stringResource(Res.string.sala_theme)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SalaThemes.options.forEach { option ->
                    TextButton(
                        onClick = {
                            onSelect(option.id)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(option.accent ?: MaterialTheme.nuvio.colors.accent))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(
                                when (option.id) {
                                    "noche" -> Res.string.sala_theme_noche
                                    "bosque" -> Res.string.sala_theme_bosque
                                    "atardecer" -> Res.string.sala_theme_atardecer
                                    "clasico" -> Res.string.sala_theme_clasico
                                    else -> Res.string.sala_theme_app
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (option.id == selected) Text("✓")
                    }
                }
            }
        },
    )
}
