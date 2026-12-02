package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.export.UserManualPdfGenerator
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AboutAndHelpDialog(
    lang: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isCs = lang != "EN"
    val coroutineScope = rememberCoroutineScope()
    var isGeneratingPdf by remember { mutableStateOf(false) }
    var pdfSavedStatus by remember { mutableStateOf<String?>(null) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    fun openOrSharePdf(file: java.io.File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(viewIntent)
            } catch (_: Exception) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, file.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(
                        shareIntent,
                        if (isCs) "Otevřít / Sdílet PDF" else "Open / Share PDF"
                    )
                )
            }
        } catch (e: Exception) {
            Toast.makeText(
                context,
                if (isCs) "Nepodařilo se otevřít PDF: ${e.message}" else "Could not open PDF: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.HelpOutline, contentDescription = null, tint = CyanTertiary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isCs) "Nápověda a Informace o autorovi" else "Help & Developer Credits",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Author Attribution Box
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate700.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.School, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCs) "Autor projektu" else "Project Author",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Ing. Jan Kufa, Ph.D.",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryDark
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(EmeraldSignal.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Release v1.11",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldSignal
                                )
                            }
                        }
                        Text(
                            text = if (isCs) {
                                "Ústav radioelektroniky (UREL)\nFakulta elektrotechniky a komunikačních technologií (FEKT)\nVysoké učení technické v Brně (VUT)"
                            } else {
                                "Department of Radio Electronics (UREL)\nFaculty of Electrical Engineering and Communication (FEKT)\nBrno University of Technology (VUT Brno)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.vut.cz/lide/jan-kufa-125512"))
                                context.startActivity(browserIntent)
                            }
                        ) {
                            Icon(imageVector = Icons.Default.OpenInBrowser, contentDescription = null, tint = CyanSecondary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Profil: https://www.vut.cz/lide/jan-kufa-125512",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = CyanSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .testTag("author_github_link")
                                .clickable {
                                    val ghIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/FreshSPK/GNSS-and-Net-Logger"))
                                    context.startActivity(ghIntent)
                                }
                        ) {
                            Icon(imageVector = Icons.Default.Code, contentDescription = "GitHub Repository", tint = CyanTertiary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "GitHub: https://github.com/FreshSPK/GNSS-and-Net-Logger",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = CyanTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Kontakt: kufa@vut.cz / kufa@vutbr.cz",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextSecondaryDark
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_vut_logo),
                                contentDescription = "VUT Logo",
                                modifier = Modifier.height(26.dp).width(85.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Illustrated PDF User & Technical Manual + 2-Page Quick Guide Download Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldSignal.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, EmeraldSignal.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = EmeraldSignal,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCs) "Uživatelský & technický manuál (PDF)" else "User & Technical Manual (PDF)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldSignal
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCs) {
                                "Ilustrovaná 27stránková příručka s kapesní kartou, obsahem, věcným rejstříkem A–Z, schématy a rovnicemi: všech 7 záložek, BTS ČR, principy 31 detektorů, 3 časy UTC, FSPL, Room v10 + SQLCipher, MBTiles i exporty."
                            } else {
                                "Illustrated 27-page handbook with pocket card, TOC, A–Z subject index, diagrams & equations: all 7 tabs, Czech BTS, physics of all 31 detectors, 3-clock UTC, FSPL, Room v10 + SQLCipher, MBTiles & exports."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextPrimaryDark
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isGeneratingPdf) return@Button
                                    isGeneratingPdf = true
                                    coroutineScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            UserManualPdfGenerator.saveManualToDownloads(context, lang)
                                        }
                                        isGeneratingPdf = false
                                        if (result.success) {
                                            pdfSavedStatus = result.displayPath
                                            Toast.makeText(
                                                context,
                                                if (isCs) "✓ PDF manuál uložen: ${result.displayPath}" else "✓ PDF manual saved: ${result.displayPath}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                if (isCs) "Chyba při ukládání PDF: ${result.errorMessage ?: ""}" else "PDF save failed: ${result.errorMessage ?: ""}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isGeneratingPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("download_pdf_manual_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                if (isGeneratingPdf) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = DarkSlate900
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        tint = DarkSlate900,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isCs) "Stáhnout PDF (27s)" else "Download PDF (27p)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkSlate900,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (isGeneratingPdf) return@OutlinedButton
                                    isGeneratingPdf = true
                                    coroutineScope.launch {
                                        val fileResult = withContext(Dispatchers.IO) {
                                            runCatching { UserManualPdfGenerator.createShareableOrViewableManualFile(context, lang) }
                                        }
                                        isGeneratingPdf = false
                                        fileResult.onSuccess { file ->
                                            openOrSharePdf(file)
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                if (isCs) "Chyba PDF: ${err.message}" else "PDF error: ${err.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isGeneratingPdf,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_pdf_manual_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CyanTertiary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = CyanTertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isCs) "Otevřít" else "Open",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanTertiary,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = EmeraldSignal.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = CyanTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCs) "Kapesní tahák do terénu (2stránkový PDF)" else "Field Pocket Quick Guide (2-Page PDF)",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isGeneratingPdf) return@OutlinedButton
                                    isGeneratingPdf = true
                                    coroutineScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            UserManualPdfGenerator.saveQuickGuideToDownloads(context, lang)
                                        }
                                        isGeneratingPdf = false
                                        if (result.success) {
                                            pdfSavedStatus = result.displayPath
                                            Toast.makeText(
                                                context,
                                                if (isCs) "✓ Rychlý tahák uložen: ${result.displayPath}" else "✓ Quick Guide saved: ${result.displayPath}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                if (isCs) "Chyba PDF: ${result.errorMessage ?: ""}" else "PDF error: ${result.errorMessage ?: ""}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isGeneratingPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("download_quick_guide_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, EmeraldSignal.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = EmeraldSignal,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isCs) "Stáhnout tahák (2s)" else "Quick Guide (2p)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldSignal,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (isGeneratingPdf) return@OutlinedButton
                                    isGeneratingPdf = true
                                    coroutineScope.launch {
                                        val fileResult = withContext(Dispatchers.IO) {
                                            runCatching { UserManualPdfGenerator.createShareableQuickGuideFile(context, lang) }
                                        }
                                        isGeneratingPdf = false
                                        fileResult.onSuccess { file ->
                                            openOrSharePdf(file)
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                if (isCs) "Chyba PDF: ${err.message}" else "PDF error: ${err.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isGeneratingPdf,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_quick_guide_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CyanTertiary.copy(alpha = 0.8f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isCs) "Otevřít" else "Open",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanTertiary,
                                    maxLines = 1
                                )
                            }
                        }

                        pdfSavedStatus?.let { path ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isCs) "✓ Uloženo do: $path" else "✓ Saved to: $path",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldSignal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Release v1.11 New Features Box
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = CyanTertiary.copy(alpha = 0.12f)),
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(CyanTertiary))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isCs) "✨ Novinky verze 1.11 (Release v1.11)" else "✨ What's New in Release v1.11",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyanTertiary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCs) {
                                "• Krypto & Room v10 bezpečnost (A1–A4, A14): Šifrovaný export ZIP v2 (PBKDF2 600k + 1 MB chunkované AES-256-GCM pro zálohy mezi telefony se zachováním kompatibility v1), bezpečné otevření/obnova SQLCipher s Keystore stráží, blokování obnovy během měření a zamykání biometrického trezoru na pozadí.\n" +
                                "• Forenzní zpřesnění (A5–A10, A13, A15–A19, A22): 5denní práh naučené mapy buněk (Geohash), přesné přehodnocení historie i u v1.10 snapshotů, vyčištění okna skoků 120s po 300s v klidu, modulo-day UTC u BT GNSS, GLONASS RINEX TOD + L1/E1/B1 signály, stáří BTS DB (< 12 m) pro IMSI skóre, vypínatelný Ping/SNTP bez time.google.com + kontrola > 500 ms NTP rozptylu, oprava pásma n38.\n" +
                                "• Offline MBTiles & Dokumentace (A11–A12, A20, M1–M18, G1–G10): Přímý import .mbtiles/.sqlite map + cache prohlížených dlaždic (soulad s OSM), 27stránkový manuál + 2stránkový terénní tahák PDF a dialog licencí GPL-3.0 / OSM ODbL."
                            } else {
                                "• Crypto & Room v10 Hardening (A1–A4, A14): Portable encrypted ZIP v2 (PBKDF2 600k + 1 MB chunked AES-256-GCM across devices, backwards-compatible with v1), safe SQLCipher Keystore fallback & recovery, restore lock during active logging, and background-timeout biometric re-lock.\n" +
                                "• Forensic Precision (A5–A10, A13, A15–A19, A22): 5-day Geohash learned-cell maturity, exact legacy snapshot re-evaluation, 120s jump window decay after 300s calm, modulo-day BT GNSS UTC alignment, GLONASS TOD RINEX + L1/E1/B1 tracking, 12-month BTS freshness guard for IMSI score, toggleable Ping/SNTP (drop time.google.com, flag > 500 ms NTP spread), and n38 upper bound fix.\n" +
                                "• Offline MBTiles & Documentation (A11–A12, A20, M1–M18, G1–G10): Local .mbtiles/.sqlite offline import + viewed-tile cache (OSM compliant), expanded 27-page Manual + 2-page Field Quick Guide PDFs, and GPL-3.0 / OSM ODbL notices."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextPrimaryDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (isCs) "Struktura aplikace a popis funkcí" else "Application Features & Architecture",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                HelpSection(
                    title = if (isCs) "1. Měření (Přehled HUD & Waypointy)" else "1. Measurement (Overview HUD & Waypoints)",
                    body = if (isCs) {
                        "Centrální přístrojový štít. Spouští, pozastavuje a zastavuje záznam na pozadí, zobrazuje stopky relace, ujetou vzdálenost, handovery SIM 1/SIM 2 a režim Jízda (6 velkých dlaždic). Během měření umožňuje vložit ruční značku nebo automatický waypoint."
                    } else {
                        "Main telemetry cockpit. Starts, pauses, and stops foreground recording with session chronometer, odometer, SIM 1/2 handovers, and 6-tile Driving Mode. Supports manual markers and automatic terrain waypoints."
                    }
                )

                HelpSection(
                    title = if (isCs) "2. Mobily (5G NSA/SA, CA & Databáze BTS ČR)" else "2. Cellular RF (5G NSA/SA, CA & CZ BTS Registry)",
                    body = if (isCs) {
                        "Detailní analýza SIM 1 / SIM 2 / Obě SIM. Páruje obslužnou buňku proti lokální databázi českých vysílačů (T-Mobile, O2, Vodafone), ukazuje lokalitu BTS, reálnou GPS vzdálenost, azimut, ΔTA + Auto-TA, FSPL, sdílená pásma na stožáru a nesoulad PCI/TAC."
                    } else {
                        "Dual-SIM analyzer matching serving cells against the local 3-operator Czech BTS registry (T-Mobile, O2, Vodafone), displaying site address, real GPS distance, azimuth, ΔTA + Auto-TA, FSPL, co-located mast bands, MOCN sharing, and PCI/TAC checks."
                    }
                )

                HelpSection(
                    title = if (isCs) "3. Satelity (SkyPlot, Dual-Band & AGC Monitor)" else "3. Satellites (SkyPlot, Dual-Band & AGC Monitor)",
                    body = if (isCs) {
                        "Multi-konstelační příjem (GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS, NavIC) s pásmy L1/E1 i L5/E5a/B2a. Klepnutím na satelit na radaru zobrazíte detail C/N0, azimutu a elevace. Měří TTFF, geoid N, DOP, NMEA, Raw GNSS/RINEX 3.03 a AGC rušení."
                    } else {
                        "Multi-constellation L1+L5/E5a/B2a monitor showing unique satellites and signals. Tap any radar dot for C/N0, elevation, and azimuth. Tracks TTFF, Geoid separation, DOP, NMEA, Raw GNSS/RINEX 3.03, external BT GNSS, and AGC jamming index."
                    }
                )

                HelpSection(
                    title = if (isCs) "4. Mapa (OSM, Offline MBTiles, BTS & Přesnost L1+L5)" else "4. Map (OSM, Offline MBTiles, BTS & L1+L5 Accuracy)",
                    body = if (isCs) {
                        "OpenStreetMap (tmavý/světlý filtr + automatická cache prohlížených dlaždic) a import lokálních offline souborů .mbtiles/.sqlite. Vykresluje vrstvu BTS, 50m heatmapu pokrytí, barevnou trasu (RSRP, rychlost, satelity, PDOP, přesnost L1+L5) a synchronní Replay."
                    } else {
                        "OpenStreetMap (dark/light filter + automatic viewed-tile cache) plus local offline .mbtiles/.sqlite file import. Displays known Czech BTS towers, 50m coverage grid, color-coded tracks (RSRP, speed, satellites, PDOP, L1+L5 accuracy), and synced replay."
                    }
                )

                HelpSection(
                    title = if (isCs) "5. Grafy (Živé, Historické & Porovnání)" else "5. Charts (Live, Historical & Compare)",
                    body = if (isCs) {
                        "Interaktivní grafy s dotykovým odečtem a porovnáním SIM 1 vs. SIM 2 i Relace A vs. B: RSRP, SINR, rychlost, satelity, PDOP, AGC rušení, Ping RTT (volitelný), IMU senzory a teplota baterie."
                    } else {
                        "Interactive touch-scrubbing charts with SIM 1 vs. SIM 2 and Session A vs. B comparison: dual-SIM RSRP & SINR, speed, satellites, PDOP, AGC interference, configurable Ping RTT, IMU motion, and battery temperature."
                    }
                )

                HelpSection(
                    title = if (isCs) "6. Podvody (Forenzní štít s 31 kontrolami)" else "6. Spoofing (31-Check Anti-Spoofing Shield)",
                    body = if (isCs) {
                        "31 forenzních kontrol GNSS, RF a času: 3-časový audit GNSS/NITZ/SNTP (CESNET/Cloudflare/cz.pool, kontrola rozptylu > 500 ms), naučená Geohash mapa (≥ 5 dní), TA/FSPL fyzika, širokopásmové rušení, inverze C/N0, Doppler/ADR, externí BT GNSS, IMU fúze a deník incidentů s verdikty."
                    } else {
                        "31 forensic GNSS, RF & clock checks: 3-clock GNSS/NITZ/SNTP audit (CESNET/Cloudflare/cz.pool + > 500 ms spread warning), 5-day Geohash cell map, TA/FSPL physics, wideband jamming, C/N0 inversion, Doppler/ADR, external BT GNSS, IMU fusion, and incident log."
                    }
                )

                HelpSection(
                    title = if (isCs) "7. Historie (Room v10, Zálohy ZIP v2 & Exporty)" else "7. History (Room v10, ZIP v2 Backups & Exports)",
                    body = if (isCs) {
                        "Lokální databáze Room v10 (volitelně SQLCipher) se souhrnnou statistikou, zpětným přehodnocením rizika, přenositelnou šifrovanou zálohou ZIP v2 (PBKDF2 + AES-256-GCM) i mezi různými zařízeními a exporty CSV, 3D KML, GPX 1.1, GeoJSON, Raw .txt a RINEX 3.03."
                    } else {
                        "Local Room v10 database (optional SQLCipher) with deep analytics, profile re-evaluation, cross-device portable AES-256-GCM ZIP v2 backup/restore, CSV import, and streaming CSV, 3D KML, GPX 1.1, GeoJSON, Raw .txt & RINEX 3.03 exports."
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Security & Privacy Note
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldSignal.copy(alpha = 0.12f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = EmeraldSignal, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCs) "Ochrana soukromí & Síťové spojení" else "Privacy & Network Transparency",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldSignal
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCs) {
                                "Veškerá telemetrie zůstává v lokální SQLite databázi (vyloučeno z cloudové zálohy, bez účtů či analytiky). Síť se používá jen pro dlaždice OpenStreetMap (ODbL), vypínatelné SNTP (CESNET / Cloudflare / cz.pool.ntp.org), konfigurovatelný TCP Ping a volitelné (opt-in) geokódování BTS (ČÚZK RÚIAN / Overpass / BeaconDB). READ_PHONE_STATE čte pouze název operátora."
                            } else {
                                "All telemetry stays in local SQLite (excluded from cloud backup, zero accounts or analytics). Network access is used solely for OpenStreetMap tiles (ODbL), toggleable SNTP (CESNET / Cloudflare / cz.pool.ntp.org), configurable TCP Ping, and opt-in BTS geocoding (ČÚZK RÚIAN / Overpass / BeaconDB). READ_PHONE_STATE resolves Dual-SIM carrier labels only."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextPrimaryDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { showLicensesDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_licenses_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyanTertiary.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Gavel,
                        contentDescription = null,
                        tint = CyanTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCs) "Licence & Atribuce třetích stran" else "Licenses & Third-Party Notices",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(if (isCs) "Zavřít" else "Close")
            }
        }
    )

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            modifier = Modifier.testTag("licenses_dialog"),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Gavel, contentDescription = null, tint = CyanTertiary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isCs) "Licence & Atribuce třetích stran" else "Licenses & Third-Party Notices",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HelpSection(
                        title = if (isCs) "GNSS & Net Logger — GNU GPL-3.0" else "GNSS & Net Logger — GNU GPL-3.0",
                        body = if (isCs) {
                            "Copyright © Ing. Jan Kufa, Ph.D., ÚREL FEKT VUT v Brně. Šířeno pod licencí GNU General Public License v3.0 (GPL-3.0). Diagnostický nástroj — výsledky detekce spoofingu/rušení mají heuristický charakter."
                        } else {
                            "Copyright © Ing. Jan Kufa, Ph.D., UREL FEKT VUT Brno. Licensed under the GNU General Public License v3.0 (GPL-3.0). Diagnostic & research tool; spoofing/jamming verdicts are heuristic indicators."
                        }
                    )
                    HelpSection(
                        title = "OpenStreetMap & Overpass API — ODbL",
                        body = if (isCs) {
                            "© Přispěvatelé OpenStreetMap (openstreetmap.org/copyright). Mapová data jsou licencována pod Open Database License (ODbL)."
                        } else {
                            "© OpenStreetMap contributors (openstreetmap.org/copyright). Map data licensed under the Open Database License (ODbL)."
                        }
                    )
                    HelpSection(
                        title = "osmdroid — Apache License 2.0",
                        body = "OpenStreetMap-Tools for Android (github.com/osmdroid/osmdroid), licensed under Apache-2.0."
                    )
                    HelpSection(
                        title = "SQLCipher for Android — Zetetic BSD-Style License",
                        body = "Full SQLite database encryption (net.zetetic:sqlcipher-android), © Zetetic LLC."
                    )
                    HelpSection(
                        title = "Android Jetpack, Room, Compose, Biometric & Kotlin — Apache 2.0",
                        body = "AndroidX Core, Lifecycle, Room, Compose Material 3, Biometric, DocumentFile & Kotlin Coroutines, licensed under Apache-2.0."
                    )
                    HelpSection(
                        title = if (isCs) "Externí BTS & geokódovací zdroje (opt-in / uživatelský import)" else "External BTS & Geocoding Sources (Opt-In / User Import)",
                        body = if (isCs) {
                            "• OpenCelliD — CC BY-SA 4.0 (opencellid.org)\n• ČÚZK RÚIAN — Otevřená data státní správy ČR (cuzk.gov.cz)\n• BeaconDB — Veřejná bezdrátová geolokační databáze (beacondb.net)\n• GSMweb.cz & CellMapper — Dle podmínek příslušných komunitních portálů"
                        } else {
                            "• OpenCelliD — CC BY-SA 4.0 (opencellid.org)\n• ČÚZK RÚIAN — Czech State Open Cadastre Data (cuzk.gov.cz)\n• BeaconDB — Community wireless geolocation (beacondb.net)\n• GSMweb.cz & CellMapper — Subject to each source's terms of use"
                        }
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showLicensesDialog = false }) {
                    Text(if (isCs) "Zavřít" else "Close")
                }
            }
        )
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextPrimaryDark)
        Text(text = body, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
