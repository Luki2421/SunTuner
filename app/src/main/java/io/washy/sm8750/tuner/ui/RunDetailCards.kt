package io.washy.sm8750.tuner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.washy.sm8750.tuner.LoadRun
import io.washy.sm8750.tuner.PvcSample
import io.washy.sm8750.tuner.StressSummary
import io.washy.sm8750.tuner.VoltageSourceKind

@Composable
internal fun RunKpiGrid(
    summary: StressSummary,
    run: LoadRun,
) {
    val voltageTone = when (summary.overallSource) {
        VoltageSourceKind.PVC_MEASURED -> Tone.POSITIVE
        VoltageSourceKind.MIXED -> Tone.INFO
        VoltageSourceKind.SCMI_MODEL, VoltageSourceKind.UNAVAILABLE -> Tone.NEUTRAL
    }
    val rmsSummary = summary.clusters.toSortedMap().mapNotNull { (domain, cluster) ->
        cluster.rmsVoltageMv?.let { "P$domain ${decimal(it, 0)}mV" }
    }.joinToString(" · ")
    val avgFreqText = summary.clusters.toSortedMap().entries.joinToString(" · ") { (d, c) ->
        "P$d ${c.meanActiveMhz?.let { decimal(it, 0) } ?: "—"}"
    }
    val hasPmu = summary.clusters.values.any { it.meanActiveMhz != null }
    val meanBusy = summary.cores.map { it.busyPercent }.average()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
                label = "Wydajność INT",
                value = summary.totalIntGiops?.let { "${decimal(it, 2)} G" } ?: "—",
                subtitle = if (summary.totalIntGiops != null) "GIOPS" else "Tylko tryb FP",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Wydajność FP",
                value = summary.totalFpGflops?.let { "${decimal(it, 2)} G" } ?: "—",
                subtitle = if (summary.totalFpGflops != null) "GFLOPS" else "Tylko tryb INT",
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
                label = "Napięcie pracy",
                value = summary.overallSource.label,
                subtitle = rmsSummary.ifEmpty { run.stats.pvcStatus.label },
                deltaText = if (run.stats.pvcSamples.isNotEmpty()) "${run.stats.pvcSamples.size} poz. PVC" else null,
                deltaTone = voltageTone,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Zegar PMU",
                value = avgFreqText.ifEmpty { "—" } + " MHz",
                subtitle = "Średnie obciążenie ${decimal(meanBusy, 1)}%",
                deltaText = if (!hasPmu) null else if (summary.anyClockStretch) "Spadek o połowę" else "Zegar OK",
                deltaTone = if (summary.anyClockStretch) Tone.DANGER else Tone.POSITIVE,
                modifier = Modifier.weight(1f),
            )
        }

        if (summary.anyClockStretch) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = TunerThemeTokens.extended.dangerContainer) {
                Text(
                    "Anomalia: zegar zmierzony przez PMU poniżej 94% nominału (spadek o połowę)",
                    Modifier.padding(10.dp),
                    color = TunerThemeTokens.extended.danger,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

@Composable
internal fun RunTechnicalDetails(run: LoadRun) {
    val summary = run.summarizeStress()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Pomiary per rdzeń", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                for ((domain, policy) in run.stats.policies.toSortedMap()) {
                    val c = summary.clusters[domain]
                    val target = run.config.targets[domain]
                    val restricted = target != null && policy.minLimit < target
                    val held = target != null && policy.lowestFloor == target && policy.highestFloor == target &&
                        policy.minLimit == target && policy.maxLimit == target
                    val targetText = if (target == null) "" else {
                        val outcome = if (restricted) "limit był poniżej celu" else if (held) "zablokowane" else "zakres niezablokowany"
                        " · cel ${mhzLabel(target)} ($outcome)"
                    }
                    val range = "Dolny ${frequencyRangeLabel(policy.lowestFloor, policy.highestFloor)}" +
                        " · górny ${frequencyRangeLabel(policy.minLimit, policy.maxLimit)}"
                    Text(
                        "PDP$domain · śr. częstotliwość ${decimal(c?.nominalWeightedMhz ?: policy.weightedAvgMhz)} MHz$targetText",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        range,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(Modifier.fillMaxWidth()) {
                    Text("Rdzeń", Modifier.weight(0.55f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Zegar", Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    Text("Obciąż.", Modifier.weight(0.8f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    Text("INT", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    Text("FP", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                }
                summary.cores.forEach { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("C${c.core}", Modifier.weight(0.55f), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular())
                        Text(
                            (c.activeMhz?.let { "${decimal(it, 0)}" } ?: "—") + if (c.clockStretched) "!" else "",
                            Modifier.weight(0.95f),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = if (c.clockStretched) TunerThemeTokens.extended.danger else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                        )
                        Text("${decimal(c.busyPercent, 1)}%", Modifier.weight(0.8f), style = MaterialTheme.typography.bodySmall.tabular(), textAlign = TextAlign.End)
                        Text(c.intGiops?.let { "${decimal(it, 2)}G" } ?: "—", Modifier.weight(0.9f), style = MaterialTheme.typography.bodySmall.tabular(), textAlign = TextAlign.End)
                        Text(c.fpGflops?.let { "${decimal(it, 2)}G" } ?: "—", Modifier.weight(0.9f), style = MaterialTheme.typography.bodySmall.tabular(), textAlign = TextAlign.End)
                    }
                }
            }
        }

        if (run.stats.pvcSamples.isNotEmpty()) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Napięcie zmierzone PMIC PVC", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        StatusPill("${run.stats.pvcSamples.size} poz.", Tone.POSITIVE)
                    }
                    run.stats.pvcSamples.sortedWith(compareBy(PvcSample::domain, PvcSample::khz)).forEach { s ->
                        Text(
                            "PDP${s.domain} @ ${decimal(s.khz / 1000.0)} MHz → ${s.medianMv} mV (n=${s.count})",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                        )
                    }
                }
            }
        }
    }
}


internal fun mhzLabel(khz: Int): String = "${decimal(khz / 1000.0, 1)} MHz"

internal fun frequencyRangeLabel(lowKhz: Int, highKhz: Int): String =
    if (lowKhz == highKhz) mhzLabel(lowKhz)
    else "${decimal(lowKhz / 1000.0, 1)}–${mhzLabel(highKhz)}"
