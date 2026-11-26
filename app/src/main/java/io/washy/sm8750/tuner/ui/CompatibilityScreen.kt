package io.washy.sm8750.tuner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.washy.sm8750.tuner.CompatibilityReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompatibilityScreen(
    report: CompatibilityReport,
    saving: Boolean,
    missingFiles: Int?,
    error: String?,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Wynik testu zgodności") },
                navigationIcon = { TextButton(onClick = onBack, enabled = !saving) { Text("Wstecz") } },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (error != null) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else if (missingFiles != null) {
                        Text(
                            if (missingFiles == 0) "Pakiet zgodności zapisany"
                            else "Pakiet zgodności zapisany, nie zebrano ${missingFiles} elementów. Szczegóły w diagnostics.txt.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(onClick = onSave, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (saving) ExpressiveLoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                            Text(if (saving) "Zapisywanie…" else "Zapisz pakiet zgodności")
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(report.model.ifBlank { "Nieznany model" }, style = MaterialTheme.typography.titleLarge)
                        if (report.kernel.isNotBlank()) {
                            Text(report.kernel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompatibilityRow(
                            "Zbieranie root",
                            if (report.rootCollected) "Zebrano" to Tone.POSITIVE else "Nie zebrano" to Tone.WARNING,
                        )
                        if (report.rootCollected) {
                            HorizontalDivider()
                            CompatibilityRow("Partycja CDT", when {
                                report.recoveryPending -> "Oczekujące przywracanie" to Tone.WARNING
                                report.cdtDisk == "legacy_v6" -> "Stary zapis · wymaga przywrócenia" to Tone.WARNING
                                report.cdtDisk == "slt_enabled" -> "CDT zapisana" to Tone.INFO
                                report.cdtDisk in setOf("empty", "stock") -> "Stan fabryczny" to Tone.NEUTRAL
                                report.cdtDisk == "corrupt" -> "Uszkodzone dane partycji" to Tone.DANGER
                                report.cdtRead == "partition_not_found" -> "Nie znaleziono partycji" to Tone.WARNING
                                else -> "Nie można potwierdzić" to Tone.WARNING
                            })
                            if (report.cdtLayout != null) {
                                HorizontalDivider()
                                CompatibilityRow("Układ CDT", when (report.cdtLayout) {
                                    "v3_6" -> "v3 · 6 bajtów" to Tone.INFO
                                    "v4_v5_7" -> "v4/v5 · 7 bajtów" to Tone.INFO
                                    "v6_9" -> "v6 · 9 bajtów (bez kluczy)" to Tone.INFO
                                    "v6_10" -> "v6 · 10 bajtów" to Tone.INFO
                                    "v6_legacy_7" -> "stary v6 · 7 bajtów" to Tone.WARNING
                                    else -> "Nierozpoznany" to Tone.WARNING
                                })
                                CompatibilityRow("Źródło układu", when (report.cdtLayoutSource) {
                                    "active_xbl_config" -> "xbl_config aktywnego slotu" to Tone.INFO
                                    "cdt_and_active_xbl_config" -> "CDT i xbl_config" to Tone.INFO
                                    "cdt" -> "Bieżąca CDT" to Tone.INFO
                                    "platform" -> "Informacje o platformie" to Tone.INFO
                                    "legacy_app" -> "Stary SunTuner" to Tone.WARNING
                                    else -> "Brak" to Tone.WARNING
                                })
                                CompatibilityRow("Weryfikacja układu", when (report.cdtLayoutCheck) {
                                    "restore_required" -> "Najpierw przywróć" to Tone.WARNING
                                    "ambiguous" -> "Szablon niejednoznaczny" to Tone.WARNING
                                    "unavailable" -> "Firmware nieczytelny" to Tone.WARNING
                                    "no_match" -> "Brak pasującego szablonu" to Tone.WARNING
                                    "no_space" -> "Za mało miejsca" to Tone.WARNING
                                    "confirmed" -> when {
                                        report.cdtLayoutCanEnable -> "Układ pozwala na zapis" to Tone.POSITIVE
                                        report.cdtDisk == "slt_enabled" -> "Rozpoznano" to Tone.INFO
                                        else -> "Za mało miejsca" to Tone.WARNING
                                    }
                                    else -> "Układ niepotwierdzony" to Tone.WARNING
                                })
                            }
                            HorizontalDivider()
                            CompatibilityRow("Flaga tylko do odczytu CDT", when {
                                "1" in report.readOnlyFlags -> "Wykryto tylko do odczytu" to Tone.WARNING
                                "0" in report.readOnlyFlags -> "Brak flagi tylko do odczytu" to Tone.NEUTRAL
                                else -> "Nie można odczytać" to Tone.WARNING
                            })
                            HorizontalDivider()
                            CompatibilityRow("Interfejs SCMI", when (report.scmiBus) {
                                "present" -> "Wykryto" to Tone.INFO
                                "unavailable" -> "Nie wykryto" to Tone.WARNING
                                else -> "Nieznany" to Tone.NEUTRAL
                            })
                            HorizontalDivider()
                            CompatibilityRow("SELinux", when (report.selinuxMode) {
                                "Enforcing" -> "Enforcing" to Tone.INFO
                                "Permissive" -> "Permissive" to Tone.WARNING
                                "Disabled" -> "Wyłączony" to Tone.WARNING
                                else -> "Nieznany" to Tone.NEUTRAL
                            })
                        } else {
                            Text("Zachowano model i dane jądra. Sprawdź uprawnienia root i uruchom test ponownie.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.rootCollected) {
                            Text(
                                "Zapis zbiera uefi, xbl i xbl_config aktywnego slotu oraz czytelną konfigurację jądra.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilityRow(label: String, status: Pair<String, Tone>) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        StatusPill(status.first, status.second)
    }
}

@Preview(showBackground = true)
@Composable
private fun CompatibilityScreenPreview() {
    TunerTheme {
        CompatibilityScreen(
            report = CompatibilityReport(
                "MODEL=PJZ110\nKERNEL=6.6.89-android15\n",
                "CDT_DISK=stock\nCDT_BLOCKDEV_RO=0\nSCMI_BUS=present\nSELINUX_MODE=Enforcing\n",
            ),
            saving = false,
            missingFiles = null,
            error = null,
            onSave = {},
            onBack = {},
        )
    }
}
